package com.skillhelper.user.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName ChangePasswordDto.java
 */
/**
 * 修改密码入参。
 *
 * 【为什么要传原密码】
 *   只凭登录态就允许改密码是不安全的：token 泄漏、或用户忘了退出公共电脑上的登录，
 *   拿着一个还有效的 token 就能把账号密码换掉，把真正的机主锁在外面。
 *   要求原密码等于加了一道「你知道当前密码」的证明。
 *
 * 【为什么不在这里接收 userId】
 *   身份一律取自 token（AuthInterceptor 写入 UserContext）。
 *   让客户端传 userId 只会多一个越权入口：猜到别人的 id 就能改别人的密码。
 */
@Data
public class ChangePasswordDto {

    @NotBlank(message = "原密码不能为空")
    private String oldPassword;

    /**
     * 新密码。
     *
     * 长度下限取 6 而不是更严格的值：本项目已有账号的初始密码就是 6 位，
     * 收紧下限会让老用户改密码时被拒，反而逼着他们去用「找回密码」。
     * 上限 32 是给 BCrypt 的输入留余量（BCrypt 本身只取前 72 字节）。
     */
    @NotBlank(message = "新密码不能为空")
    @Size(min = 6, max = 32, message = "新密码长度需在 6~32 位之间")
    private String newPassword;
}
