package com.skillhelper.user.service;

import com.skillhelper.user.enums.ContactChannel;
import com.skillhelper.user.enums.VerifyScene;
import com.skillhelper.user.vo.SendVerifyCodeVo;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName VerifyCodeService.java
 */

/**
 * 手机号 / 邮箱验证码服务。
 *
 * 生命周期与被图形验证码一致：生成 → 存 Redis（带 TTL）→ 校验时一次性消费。
 * 但这里多了三件图形验证码不需要考虑的事：
 *   1. 真实投递（可能失败，失败必须把码作废，不能让用户对着一个不存在的码干等）；
 *   2. 发送限流（同一目标 60 秒冷却 + 单目标/单 IP 每日上限）；
 *   3. 输错次数上限（6 位数字只有 100 万种组合，不限次数就等于没有验证码）。
 */
public interface VerifyCodeService {

    /**
     * 生成并发送验证码。
     *
     * @param scene  用途（注册 / 找回密码），不同场景的码互不通用
     * @param channel 通道（手机号 / 邮箱）
     * @param target  接收方
     * @param ip      调用方 IP，用于「单 IP 每日上限」的防刷；取不到可传 null
     */
    SendVerifyCodeVo send(VerifyScene scene, ContactChannel channel, String target, String ip);

    /**
     * 校验验证码，成功后立即作废（一次性消费）。
     * 校验失败抛 {@code BizException(VERIFY_CODE_ERROR)}。
     */
    void verifyAndConsume(VerifyScene scene, ContactChannel channel, String target, String code);
}
