package com.skillhelper.user.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.Data;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @create 2026-12-14
 * @project skill-helper
 * @fileName LoginByCodeDto.java
 */

/**
 * 验证码登录入参。
 *
 * 账号由系统随机分配，用户大多记不住，所以主登录方式是「手机号/邮箱 + 验证码」。
 * 这里不再要求图形验证码：短信/邮箱验证码本身已经证明了号码归属，
 * 再加一层图形码只会让登录变慢。
 */
@Data
public class LoginByCodeDto {

    /** 手机号或邮箱（已注册的那一个） */
    @NotBlank(message = "请填写手机号或邮箱")
    @Pattern(regexp = "^1[3-9]\\d{9}$|^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$",
            message = "手机号或邮箱格式不正确")
    private String account;

    /** 收到的验证码 */
    @NotBlank(message = "请填写验证码")
    private String code;
}
