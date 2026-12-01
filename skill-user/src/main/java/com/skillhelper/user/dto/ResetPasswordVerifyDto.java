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
 * 【为什么从「图形验证码」改成了「手机/邮箱验证码」】
 *   早期版本没有短信/邮件通道，只能退化成「用户自己输入绑定的手机号」+ 图形验证码，
 *   那本质上只是「填对了一串数字」，谁都能从别处拿到别人的手机号。
 *   现在改成了真正的验证码：必须能收到发往该手机号/邮箱的一次性码才能通过，
 *   这是「持有凭证」级别的证明，比图形验证码强得多，因此图形验证码在这里被替换掉了
 *   ——两个都要填会让用户解一次图再收一次信，体验收益却为零。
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

    /** 发往 contact 的验证码（先调 /user/verify-code 获取） */
    @NotBlank(message = "请输入验证码")
    private String verifyCode;
}
