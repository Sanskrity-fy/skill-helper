package com.skillhelper.user.controller;

import com.skillhelper.common.result.Result;
import com.skillhelper.user.service.TMessageService;
import com.skillhelper.user.vo.PageVo;
import com.skillhelper.user.vo.TMessageVo;
import jakarta.annotation.Resource;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName TMessageController.java
 */
/**
 * 站内消息接口（用户侧）。
 *
 * 路径走 /user 前缀 —— 网关已经把 /user/** 路由到 skill-user，
 * 所以这套接口**不需要改网关配置**。这也是把 t_message 放在 user_db 的收益之一：
 * 如果消息表跟着生产者分库，前端就得为每个服务的消息各写一套接口调用。
 *
 * 不加权限码（所有登录用户都要看自己的消息），登录校验在 Service 里做。
 */
@RestController
@RequestMapping("/user/message")
public class TMessageController {

    @Resource
    private TMessageService messageService;

    /**
     * 我的消息分页。
     *
     * Postman: GET /user/message/page?pageNum=1&pageSize=10
     *          GET /user/message/page?onlyUnread=true   只看未读
     *          GET /user/message/page?msgType=ORDER_STATUS  只看订单类
     */
    @GetMapping("/page")
    public Result<PageVo<TMessageVo>> page(
            @RequestParam(value = "msgType", required = false) String msgType,
            @RequestParam(value = "onlyUnread", required = false, defaultValue = "false") boolean onlyUnread,
            @RequestParam(value = "pageNum", required = false) Long pageNum,
            @RequestParam(value = "pageSize", required = false) Long pageSize) {
        return Result.success(messageService.myPage(msgType, onlyUnread, pageNum, pageSize));
    }

    /**
     * 未读总数（导航栏红点）。
     *
     * Postman: GET /user/message/unread/count
     *
     * 前端红点总数 = 这个值 + /service/consult/unread/total。
     * 两者分开是因为跳转目标不同：消息跳到订单/技能，咨询跳到会话。
     */
    @GetMapping("/unread/count")
    public Result<Long> unreadCount() {
        return Result.success(messageService.unreadCount());
    }

    /**
     * 单条标记已读（幂等）。
     *
     * Postman: PATCH /user/message/3/read
     * 用 PATCH 而不是 PUT：只改 is_read 这一个字段，属于局部更新。
     * 已经是已读的再标一次会静默成功，前端连点不会看到报错。
     */
    @PatchMapping("/{id}/read")
    public Result<Void> markRead(@PathVariable("id") Long id) {
        messageService.markRead(id);
        return Result.success();
    }

    /**
     * 全部标记已读。
     *
     * Postman: PUT /user/message/read-all
     */
    @PutMapping("/read-all")
    public Result<Void> markAllRead() {
        messageService.markAllRead();
        return Result.success();
    }

    /**
     * 删除单条消息（逻辑删除）。
     *
     * Postman: DELETE /user/message/3
     */
    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable("id") Long id) {
        messageService.delete(id);
        return Result.success();
    }
}
