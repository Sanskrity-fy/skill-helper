package com.skillhelper.user.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName ResetPasswordVerifyDto.java
 */
/**
 * 密码找回第一步：身份校验，换取一次性的重置凭证。
 *
 * 【为什么是两步而不是一步改密码】
 *   一步式接口意味着「知道账号 + 知道绑定的手机号/邮箱」就能直接改密码。
 *   两步式把「证明身份」和「设置新密码」拆开：
 *   第一步通过后下发一个短时效 token，第二步只认这个 token ——
 *   这样即便攻击者在第二步的链路里拿到请求，也拿不到用户输入的联系方式。
 *
 * 【为什么校验图形验证码】
 *   没有它，这个接口就成了「用户名探测 + 联系方式枚举」工具：
 *   攻击者可以批量试「账号 + 手机号」组合，从返回文案里判断哪一对是匹配的。
 *   加上验证码后，每次探测都必须先过一张图片，成本高到不值得。
 *
 * 【关于真实短信/邮件验证码】
 *   真正的生产做法是往绑定的手机号/邮箱发一次性验证码。
 *   本项目没有短信通道资质（需要企业实名），所以这里退化成
 *   「用户输入自己绑定的手机号/邮箱」+ 图形验证码。
 *   这一点在论文里必须如实说明，不能写成「已实现短信验证找回」。
 */
@Data
public class ResetPasswordVerifyDto {

    @NotBlank(message = "账号不能为空")
    private String username;

    /**
     * 账号绑定的手机号或邮箱。
     *
     * 不做格式校验：它可能是手机号也可能是邮箱，硬套正则只会把另一种合法输入挡掉；
     * 真正的判断是「和库里这个账号的 phone/email 是否一致」，在 Service 里做。
     */
    @NotBlank(message = "请输入账号绑定的手机号或邮箱")
    private String contact;

    @NotBlank(message = "请先获取图形验证码")
    private String captchaId;

    @NotBlank(message = "请输入图形验证码")
    private String captchaCode;
}
