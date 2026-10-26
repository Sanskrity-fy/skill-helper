package com.skillhelper.user.controller;

import com.skillhelper.common.contact.UserContactVo;
import com.skillhelper.common.result.Result;
import com.skillhelper.user.service.TUserContactService;
import jakarta.annotation.Resource;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName TInternalContactController.java
 */
/**
 * 内部接口：给其它微服务查用户的手机号与默认地址。
 *
 * 场景：skill-service 的技能市场要展示「发货人地址 + 手机号」，
 * 而这两项数据在 user_db。跟 /internal/auth 一样，走 HTTP 内部接口而不是跨库直连。
 *
 * 安全边界：
 * - 路径前缀是 /internal，网关只路由 /user /role /permission /service /order /pay /rag，
 *   所以外部根本到不了这里；服务又只监听 127.0.0.1，只有同机服务能调；
 * - 不加 @RequiresPermission：调用方是服务，请求里没有用户身份，加了会被判成 1006；
 * - 无论如何都不要把这个类挪到 /user 下面 —— 那等于把「任意用户手机号+地址」暴露给公网。
 */
@RestController
@RequestMapping("/internal/contact")
public class TInternalContactController {

    @Resource
    private TUserContactService contactService;

    /** 单个用户 */
    @GetMapping("/{userId}")
    public Result<UserContactVo> getContact(@PathVariable("userId") Long userId) {
        return Result.success(contactService.getContact(userId));
    }

    /** 批量：?ids=1,2,3（卖家数量多时避免逐个 RPC） */
    @GetMapping("/batch")
    public Result<List<UserContactVo>> listContacts(@RequestParam("ids") List<Long> ids) {
        return Result.success(contactService.listContacts(ids));
    }

    /**
     * 指定用户的指定地址：?userId=2&addressId=12
     *
     * 消费方是 skill-order 下单流程——买家在页面上选了哪条收货地址，
     * order 就按 (userId, addressId) 来取一份权威数据做快照，
     * 而不是相信前端提交上来的地址文本（那等于让客户端自己写订单证据）。
     *
     * 查不到时返回 data=null，由调用方翻译成「地址不存在或不属于你」。
     */
    @GetMapping("/address")
    public Result<UserContactVo> getUserAddress(@RequestParam("userId") Long userId,
                                                @RequestParam("addressId") Long addressId) {
        return Result.success(contactService.getUserAddress(userId, addressId));
    }
}
