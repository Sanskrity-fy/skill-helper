package com.skillhelper.user.service;

import com.skillhelper.user.vo.CaptchaVo;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName CaptchaService.java
 */
/**
 * 图形验证码服务。
 *
 * 生命周期：生成 → 存 Redis（带 TTL）→ 校验时「一次性消费」（不管对错都删）。
 *
 * 【为什么校验失败也要删除】
 *   如果失败后验证码仍然有效，攻击者可以拿同一张图片无限次撞库
 *   （4 位字符 105 万种组合，跑一会儿就能撞对）。
 *   一次性消费把「一次验证码只能试一次」变成硬约束，爆破成本立刻回到「每次都要重新识别图片」。
 *
 * 【为什么不是用完才删、失败保留】
 *   那样会得到一个很别扭的体验：用户手滑打错一个字，必须刷新图片才能重试 ——
 *   实际上现在也是这个体验，但区别在于失败保留的版本会让人误以为验证码还「有效」，
 *   前端不刷新就永远错。所以前端在校验失败时会自动刷新验证码。
 */
public interface CaptchaService {

    /** 生成一张新验证码并写入 Redis */
    CaptchaVo generate();

    /**
     * 校验并消费验证码。不通过时抛 BizException(CAPTCHA_ERROR)。
     *
     * @param captchaId   生成时下发的 id
     * @param captchaCode 用户输入的文本（大小写不敏感）
     */
    void verifyAndConsume(String captchaId, String captchaCode);
}
