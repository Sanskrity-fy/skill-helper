package com.skillhelper.user.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName SendVerifyCodeDto.java
 */

/**
 * 发送验证码入参。
 *
 * scene / channel 用字符串而不是枚举：
 *   Jackson 对未知枚举值会直接抛反序列化异常（400），前端拿到的是一句难懂的解析错误。
 *   用字符串 + 服务端手动 parse，可以回一句「不支持的场景」这种能看懂的提示。
 */
@Data
public class SendVerifyCodeDto {

    /** register（注册） / reset（找回密码） */
    @NotBlank(message = "请指定验证码用途")
    private String scene;

    /** phone（手机号） / email（邮箱） */
    @NotBlank(message = "请选择接收方式")
    private String channel;

    /** 接收验证码的手机号或邮箱 */
    @NotBlank(message = "请填写接收验证码的手机号或邮箱")
    private String target;

    /**
     * 账号。找回密码场景必填：
     *   要先确认「这个手机号/邮箱确实属于这个账号」，才允许往它发码，
     *   否则接口就成了「给任意邮箱发垃圾验证码」的发射器。
     * 注册场景不需要（此时账号还不存在）。
     */
    private String username;
}
