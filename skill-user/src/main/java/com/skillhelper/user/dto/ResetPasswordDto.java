package com.skillhelper.user.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName ResetPasswordDto.java
 */
/**
 * 密码找回第二步：凭一次性凭证设置新密码。
 *
 * 注意这里【没有】username：
 *   改谁的密码完全由 resetToken 决定（Redis 里 token -> userId）。
 *   如果同时接受 username，就必须再校验「token 与 username 是否匹配」，
 *   多一个可以写错、可以绕过的地方 —— 干脆不让传。
 */
@Data
public class ResetPasswordDto {

    /** 第一步下发的重置凭证（UUID，Redis 里 TTL 10 分钟，用一次即删） */
    @NotBlank(message = "重置凭证不能为空")
    private String resetToken;

    @NotBlank(message = "新密码不能为空")
    @Size(min = 6, max = 32, message = "新密码长度需在 6~32 位之间")
    private String newPassword;
}
