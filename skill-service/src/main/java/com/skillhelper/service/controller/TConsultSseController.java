package com.skillhelper.service.controller;

import com.skillhelper.common.auth.UserContext;
import com.skillhelper.common.exception.BizException;
import com.skillhelper.common.result.ResultCode;
import com.skillhelper.service.consult.ConsultPusher;
import com.skillhelper.service.service.TConsultService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName TConsultSseController.java
 */
/**
 * 咨询消息的实时推送（Server-Sent Events）。
 *
 * 【为什么是 SSE 而不是 WebSocket —— 决定性的三个理由】
 *
 * 1. **网关零改动**。SSE 就是普通 HTTP GET，`/service/**` 的路由早就配好了。
 *    WebSocket 要在网关上新增 `lb:ws://` 路由，还要把浏览器的
 *    `Upgrade` 握手在 WebFlux 过滤器里放行，一旦配错就是 404/400，
 *    而错误信息完全不指向真正的原因。
 *
 * 2. **前端零依赖**。`new EventSource(url)` 是浏览器内置的，
 *    断线自动重连、自动带 Last-Event-ID 都是免费的。
 *    WebSocket 的心跳、指数退避重连、重连后补拉增量，三件事都得自己写，
 *    少写一件就是「用着用着就不推消息了」的线上问题。
 *
 * 3. **需求只要单向**。咨询是「对方发消息 → 推给我」，
 *    我发消息仍然走 POST。WebSocket 的双向能力在这里一点都用不上。
 *
 * 【token 为什么走 query】
 * 浏览器 EventSource 构造函数**不支持自定义请求头**，没法带 Authorization。
 * 所以只能用 `?token=xxx`。这需要在网关的 AuthGlobalFilter 里
 * 对这条路径开启「query 取 token」的兜底（见 skill-gateway 的改动）。
 *
 * 安全上注意两点：
 *   - 只对这条长连接路径开启 query token，不要全局放开
 *     （URL 会进访问日志、浏览器历史、Referer）；
 *   - 这个接口只做「订阅」，不改任何数据，token 泄露的危害面有限。
 *
 * 【这条连接随时可能断，业务不能依赖它】
 * 消息的可靠性完全由「落库 + /pull 增量拉取」保证。
 * 这里连接不上、发不出去、浏览器不支持 —— 前端降级成 3 秒轮询 /pull 即可，
 * 功能一点不少，只是慢几秒。
 */
@Slf4j
@RestController
@RequestMapping("/service/consult")
public class TConsultSseController {

    @Resource
    private ConsultPusher pusher;
    @Resource
    private TConsultService consultService;

    /**
     * 订阅实时事件。
     *
     * 前端用法：
     * <pre>
     * const es = new EventSource(`/service/consult/sse?token=${token}`);
     * es.addEventListener('message', e => appendMessage(JSON.parse(e.data)));
     * es.addEventListener('unread',  e => updateBadge(JSON.parse(e.data)));
     * </pre>
     *
     * 服务端推送两种事件：
     *   - event: message   → 一条新的咨询消息（结构和 /pull 返回的元素完全一样，
     *                        前端不需要为两种通道写两套解析）
     *   - event: unread    → 我的未读总数（前端直接更新红点，不必再轮询）
     *
     * 连接建立后会立刻推一次 unread，这样前端一挂上连接红点就是准的，
     * 不用等"下一条消息到来"才刷新。
     */
    @GetMapping(value = "/sse", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter subscribe() {
        Long userId = UserContext.getUserId();
        if (userId == null) {
            // 走到这里说明网关没注入身份：要么绕过了网关，要么 query token 没被识别。
            // 直接抛 1006，与其它接口保持一致的错误语义。
            throw new BizException(ResultCode.IDENTITY_MISSING);
        }

        SseEmitter emitter = pusher.register(userId);
        log.info("SSE 订阅建立: userId={}, 当前连接数={}", userId, pusher.connectionCount());

        // 连上立刻推一次未读总数：前端红点无需再单独轮询一次
        try {
            emitter.send(SseEmitter.event()
                    .name("unread")
                    .data(consultService.unreadTotal()));
        } catch (Exception e) {
            // 刚建立就写失败极少见（对端立刻断开），此时连接已经被 register 的
            // onError 回调摘掉了，不需要额外处理
            log.debug("SSE 首帧推送失败: userId={}, err={}", userId, e.getMessage());
        }
        return emitter;
    }
}
