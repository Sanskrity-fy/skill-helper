package com.skillhelper.rag.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.skillhelper.common.auth.UserContext;
import com.skillhelper.common.exception.BizException;
import com.skillhelper.common.result.Result;
import com.skillhelper.common.result.ResultCode;
import com.skillhelper.rag.dto.ChatAskDto;
import com.skillhelper.rag.service.AiChatService;
import com.skillhelper.rag.vo.ChatGreetingVo;
import com.skillhelper.rag.vo.ChatMessageVo;
import com.skillhelper.rag.vo.ChatSessionVo;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName AiChatController.java
 */

/**
 * AI 智能问答接口（前端右下角悬浮机器人用的就是这一组）。
 *
 * 路径前缀 /rag/chat 已经在网关里配了 lb://skill-rag 路由，
 * 且没有放进 auth.whitelist —— 也就是说必须登录才能用。
 * 这是刻意的：问答要按角色给不同提示词，还得把对话落到「谁的会话」上，
 * 匿名用户这两件事都做不了。
 *
 * 用户身份一律用 {@link UserContext#getUserId()}，不从请求参数取：
 * 参数里的 userId 是客户端自己声明的，等于让人自己指定身份。
 * UserContext 由网关注入的 X-User-Id 头在 AuthInterceptor 里写入。
 */
@Slf4j
@RestController
@RequestMapping("/rag/chat")
public class AiChatController {

    /** SSE 连接最长存活时间，与 spring.mvc.async.request-timeout（180s）保持一致 */
    private static final long SSE_TIMEOUT_MS = 180_000L;

    @Resource
    private AiChatService chatService;

    @Resource
    private ObjectMapper objectMapper;

    /**
     * 面板欢迎信息（欢迎语 + 推荐问题 + 模型是否就绪）。
     *
     * @param roleCode 前端当前视角，可不传；服务端会与用户真实角色取交集
     */
    @GetMapping("/greeting")
    public Result<ChatGreetingVo> greeting(@RequestParam(value = "roleCode", required = false) String roleCode) {
        return Result.success(chatService.greeting(currentUserId(), roleCode));
    }

    /**
     * 发起提问（SSE 流式返回）。
     *
     * 为什么返回 SseEmitter 而不是 Result 信封：
     * 流式响应是一串增量事件，没法塞进「一个 JSON 响应体」。
     * 因此这个接口是唯一一个不返回 Result 的业务接口，
     * 前端也相应地不走统一的 request 封装，而是用 fetch + 流式读取。
     * 前置校验失败（未登录 / 模型未配置 / 知识库为空）仍然会以标准 Result 信封返回，
     * 因为那些情况发生在建立流之前。
     *
     * 【为什么这里刻意不写 produces = MediaType.TEXT_EVENT_STREAM_VALUE】
     * 这个注解会把请求的内容协商收窄成「只接受 text/event-stream」这一种响应类型。
     * 流式成功时当然没问题（SseEmitter 自己就会设置这个类型），
     * 但一旦方法体在返回 emitter 之前抛异常，全局异常处理器要写一个 JSON 结果，
     * 此时协商出来的类型仍是 text/event-stream —— 没有任何 HttpMessageConverter
     * 能写，于是抛出 HttpMessageNotWritableException：
     * 浏览器收到的是 **HTTP 500 + 空响应体**，而不是本该看到的
     * {"code":1503,"msg":"知识库为空…"}。前端只能显示「非预期响应」，
     * 真实原因（知识库为空 / 未配置模型）反而被吞掉了。
     *
     * 去掉 produces 之后：正常路径由 SseEmitter 自己声明 text/event-stream，
     * 异常路径正常协商成 application/json。两种路径都能走通（已实测）。
     *
     * 【为什么还要在这里手工 try/catch】
     * 实测发现：浏览器/前端如果只发 `Accept: text/event-stream`（SSE 客户端通常这么写），
     * 那么抛出的 BizException 交给 @RestControllerAdvice 时，要写一个 application/json
     * 的结果，可请求头不接受 json —— 异常处理器自身失败：
     *   HttpMediaTypeNotAcceptableException: No acceptable representation
     * 然后 Spring 把【原始异常】重新抛给容器，最终变成
     *   HTTP 500 + 空响应体
     * 前端只能显示「非预期响应」，真实原因（知识库为空 / 模型未配置）被完全吞掉。
     *
     * 所以这里把「建流之前的失败」也转成一条 SSE 事件返回：
     * 无论客户端 Accept 写的是什么，拿到的都是 text/event-stream + 一个可解析的 error 事件。
     * 这是 SSE 接口的常规做法——既然承诺了「这个端点回事件流」，失败也应该是事件。
     *
     * 前端侧同时也把 Accept 改成 `text/event-stream, application/json`
     * （见 frontend/src/api/ai.js），这样连 @Valid 参数校验失败这类
     * 发生在方法体之前的错误也能正常拿到 JSON 信封。
     */
    @PostMapping("/stream")
    public SseEmitter stream(@RequestBody @Valid ChatAskDto dto) {
        try {
            Long userId = currentUserId();
            if (userId == null) {
                throw new BizException(ResultCode.IDENTITY_MISSING);
            }
            return chatService.stream(userId, dto);
        } catch (RuntimeException e) {
            return failedEmitter(e);
        }
    }

    /**
     * 把「建流前就失败」的情况也包装成一个 SSE 流：先发一条 error 事件，再正常结束。
     *
     * 为什么错误码也一并带上：
     * 前端可以据此区分「知识库为空(1503，让管理员去重建)」和
     * 「模型没配(1501，让管理员去填密钥)」，而不是统一弹一句「出错了」。
     */
    private SseEmitter failedEmitter(RuntimeException e) {
        Integer code = e instanceof BizException biz ? biz.getCode() : null;
        String message = e.getMessage() == null || e.getMessage().isBlank()
                ? "智能助手暂时不可用，请稍后再试"
                : e.getMessage();
        if (code == null) {
            log.error("AI 问答前置处理失败", e);
        } else {
            log.warn("AI 问答前置校验未通过: code={}, msg={}", code, message);
        }

        SseEmitter emitter = new SseEmitter(SSE_TIMEOUT_MS);
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("type", "error");
        payload.put("data", message);
        payload.put("code", code);
        try {
            emitter.send(SseEmitter.event().data(
                    objectMapper.writeValueAsString(payload), MediaType.TEXT_PLAIN));
            emitter.complete();
        } catch (Exception sendError) {
            emitter.completeWithError(sendError);
        }
        return emitter;
    }

    /** 我的会话列表（最近 30 个） */
    @GetMapping("/sessions")
    public Result<List<ChatSessionVo>> sessions() {
        return Result.success(chatService.sessions(currentUserId()));
    }

    /** 某会话的历史消息 */
    @GetMapping("/sessions/{sessionId}/messages")
    public Result<List<ChatMessageVo>> messages(@PathVariable("sessionId") String sessionId) {
        return Result.success(chatService.messages(currentUserId(), sessionId));
    }

    /** 删除会话（逻辑删除，历史记录不会真的消失，便于事后追溯） */
    @DeleteMapping("/sessions/{sessionId}")
    public Result<Void> deleteSession(@PathVariable("sessionId") String sessionId) {
        chatService.deleteSession(currentUserId(), sessionId);
        return Result.success(null);
    }

    private Long currentUserId() {
        Long userId = UserContext.getUserId();
        if (userId == null) {
            throw new BizException(ResultCode.IDENTITY_MISSING);
        }
        return userId;
    }
}
