package com.skillhelper.user.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @create 2026-10-12 09:42
 * @project skill-helper
 * @fileName LoginDto.java
 */
/**
 * 登录入参。
 *
 * 任务书要求「登录附图形验证码校验」，所以 captchaId / captchaCode 都是必填：
 * 不填会在参数校验阶段就被拒，不会走到密码比对那一步。
 *
 * 【为什么校验放在 Service 而不是 Controller】
 *   验证码是一次性的（校验即删除）。如果放在 Controller，将来新增别的登录入口
 *   （比如手机号登录）很容易忘了再调一次，安全约束就漏了 ——
 *   放在 login() 的第一行，任何登录入口都绕不过去。
 */
@Data
public class LoginDto {

    /** 账号（系统分配的纯数字号，个人中心可查看）；手机号/邮箱请走验证码登录 */
    @NotBlank(message = "账号不能为空")
    private String username;

    @NotBlank(message = "密码不能为空")
    private String password;

    /** 图形验证码标识（GET /user/captcha 下发） */
    @NotBlank(message = "请先获取图形验证码")
    private String captchaId;

    /** 用户输入的验证码，大小写不敏感 */
    @NotBlank(message = "请输入图形验证码")
    private String captchaCode;
}
