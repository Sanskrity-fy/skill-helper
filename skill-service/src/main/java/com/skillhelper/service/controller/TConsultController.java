package com.skillhelper.service.controller;

import com.skillhelper.common.result.Result;
import com.skillhelper.service.dto.TConsultOpenDto;
import com.skillhelper.service.dto.TConsultSendDto;
import com.skillhelper.service.service.TConsultService;
import com.skillhelper.service.vo.PageVo;
import com.skillhelper.service.vo.TConsultMessageVo;
import com.skillhelper.service.vo.TConsultSessionVo;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName TConsultController.java
 */
/**
 * 咨询接口（HTTP 部分）。
 *
 * 【这一层是「必做」的那一层，实时推送只是它的加速通道】
 * 所有功能的完整性都由这几个接口保证：
 *   - 会话能建、消息能发、消息能查、未读能清；
 *   - 即使 SSE（{@link TConsultSseController}）整条链路坏掉，
 *     前端把轮询间隔调成 3~5 秒，用户体验只是「稍慢一点」，功能不缺。
 *
 * 这就是为什么先做 HTTP + 轮询、再叠 SSE，而不是一上来就写 WebSocket：
 * 后者的连接态管理（心跳、重连、断线补拉）成本高，坏了还没有降级路径。
 *
 * 鉴权：不加权限码（客户和服务商都要用），登录校验在 Service 里做 ——
 * UserContext 拿不到身份即抛 1006。会话参与者校验在 Service 里比对 buyer/seller。
 *
 * 路径带 /service 前缀：网关 Path=/service/** 原样转发。
 */
@RestController
@RequestMapping("/service/consult")
public class TConsultController {

    @Resource
    private TConsultService consultService;

    /**
     * 打开（或创建）会话。
     *
     * Postman: POST /service/consult/open
     * body: { "sellerUserId": 2, "skillId": 12, "firstMessage": "你好，这个技能能下周交付吗？" }
     *
     * 幂等：同一对用户只会有一个会话，重复调用返回同一个 id。
     * firstMessage 可以不传；传了就等于「建会话 + 发第一句」一次完成。
     */
    @PostMapping("/open")
    public Result<TConsultSessionVo> open(@RequestBody @Valid TConsultOpenDto dto) {
        return Result.success(consultService.open(dto));
    }

    /**
     * 发送消息。
     *
     * Postman: POST /service/consult/send
     * body: { "sessionId": 1, "content": "你好", "clientMsgId": "c-1729-001" }
     *
     * 【clientMsgId 强烈建议传】网络超时后前端重发时，同一个 id 不会产生两条消息，
     * 服务端会把第一次落库的那条原样返回。
     *
     * 内容会在落库前做站外联系方式脱敏（手机号/邮箱/微信 QQ），
     * 命中时消息的 riskFlag = 1，内容本身已打码。
     */
    @PostMapping("/send")
    public Result<TConsultMessageVo> send(@RequestBody @Valid TConsultSendDto dto) {
        return Result.success(consultService.send(dto));
    }

    /**
     * 我的会话列表。
     *
     * Postman: GET /service/consult/session/page?pageNum=1&pageSize=20
     * 每行带对方昵称/头像、最后一条消息摘要、我的未读数、我的角色（BUYER/SELLER）。
     */
    @GetMapping("/session/page")
    public Result<PageVo<TConsultSessionVo>> mySessions(
            @RequestParam(value = "pageNum", required = false) Long pageNum,
            @RequestParam(value = "pageSize", required = false) Long pageSize) {
        return Result.success(consultService.mySessions(pageNum, pageSize));
    }

    /**
     * 拉增量消息（时间正序）。
     *
     * Postman: GET /service/consult/pull?sessionId=1&afterId=0&size=20
     *
     * 两个场景共用：
     *   1. 首次进入会话：afterId 传 0；
     *   2. SSE 断线重连后补拉断线期间的消息：afterId 传本地最后一条的 id。
     *
     * 有这个接口，推送通道才敢"不可靠"—— 丢了的消息一定能补回来。
     */
    @GetMapping("/pull")
    public Result<List<TConsultMessageVo>> pull(
            @RequestParam("sessionId") Long sessionId,
            @RequestParam(value = "afterId", required = false) Long afterId,
            @RequestParam(value = "size", required = false) Long size) {
        return Result.success(consultService.pull(sessionId, afterId, size));
    }

    /**
     * 往上翻历史消息（时间正序）。
     *
     * Postman: GET /service/consult/history?sessionId=1&beforeId=100&size=20
     * beforeId 不传等价于「最新的 20 条」。
     *
     * 用游标而不是 offset：新消息插入会让 offset 翻页出现重复。
     */
    @GetMapping("/history")
    public Result<List<TConsultMessageVo>> history(
            @RequestParam("sessionId") Long sessionId,
            @RequestParam(value = "beforeId", required = false) Long beforeId,
            @RequestParam(value = "size", required = false) Long size) {
        return Result.success(consultService.history(sessionId, beforeId, size));
    }

    /**
     * 标记会话已读（进入会话页时调）。
     *
     * Postman: POST /service/consult/read/1
     *
     * 同时清掉消息表的未读标记和会话表的未读计数 —— 只做其一会导致
     * 「消息已读但红点还在」或「红点没了但消息还是未读」。
     */
    @PostMapping("/read/{sessionId}")
    public Result<Void> markRead(@PathVariable("sessionId") Long sessionId) {
        consultService.markRead(sessionId);
        return Result.success();
    }

    /**
     * 我的咨询未读总数（导航红点的一部分）。
     *
     * Postman: GET /service/consult/unread/total
     *
     * 前端红点总数 = 这个值 + skill-user 的 /user/message/unread/count。
     * 故意不合并成一张表：咨询未读要跳到会话，站内消息未读要跳到订单/技能，
     * 两者生命周期和跳转目标都不一样。
     */
    @GetMapping("/unread/total")
    public Result<Long> unreadTotal() {
        return Result.success(consultService.unreadTotal());
    }
}
