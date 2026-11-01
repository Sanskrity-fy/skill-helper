package com.skillhelper.user.controller;

import com.skillhelper.common.message.MessageSendDto;
import com.skillhelper.common.result.Result;
import com.skillhelper.user.service.TMessageService;
import jakarta.annotation.Resource;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName TInternalMessageController.java
 */
/**
 * 内部接口：其它服务向用户投递站内消息。
 *
 * 安全边界（与 /internal/contact 完全一致）：
 * - 路径前缀 /internal 网关没有路由（只转发 /user /role /permission /service
 *   /order /pay /rag），所以外部根本到不了这里；服务又只监听 127.0.0.1，只有同机服务能调；
 * - 不加 @RequiresPermission：调用方是服务，请求里没有用户身份，加了会被判成 1006；
 * - **无论如何都不要把这个类挪到 /user 下面** —— 那等于给公网开放
 *   「向任意用户推送任意内容」的能力，是典型的钓鱼/骚扰通道。
 *
 * 设计取舍：同步落库而不是走 MQ。
 * 消息量不大，且调用方（评价、审核）都希望"接口返回时消息已经能查到"，
 * 走 MQ 会引入一段"审核通过了但卖家还没收到通知"的窗口。
 * 如果将来消息量真的上来，把这个实现改成投递 MQ、由消费者落库即可，
 * 对调用方零影响。
 */
@RestController
@RequestMapping("/internal/message")
public class TInternalMessageController {

    @Resource
    private TMessageService messageService;

    /**
     * 投递一条站内消息。
     *
     * Postman: POST /internal/message/send
     * body: { "userId": 2, "msgType": "SKILL_AUDIT", "title": "技能审核通过",
     *         "content": "...", "bizType": "SKILL", "bizId": "12" }
     *
     * 调用方（skill-service）**必须** try/catch 吞掉失败：
     * 通知是锦上添花，不能因为用户服务抖动就把已经成功的评价/审核事务回滚掉。
     */
    @PostMapping("/send")
    public Result<Void> send(@RequestBody MessageSendDto dto) {
        messageService.send(dto);
        return Result.success();
    }
}
