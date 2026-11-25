package com.skillhelper.user.vo;

import lombok.Data;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName CaptchaVo.java
 */
/**
 * 图形验证码。
 *
 * 【为什么把图片直接 base64 塞进 JSON】
 *   省掉一次额外的图片请求、省掉静态资源目录映射、也省掉「临时图片文件谁清理」的问题。
 *   图片本身只有几 KB，对响应体积影响可以忽略。
 *
 * 【captchaId 的作用】
 *   验证码文本存在 Redis 里，key 是 captchaId。前端提交登录时带上 captchaId + captchaCode，
 *   服务端据此取出答案比对 —— 这样同一个用户开两个标签页也不会互相覆盖。
 */
@Data
public class CaptchaVo {

    /** 本次验证码的标识（UUID），登录/找回密码时原样带回 */
    private String captchaId;

    /** data:image/png;base64,... 可直接作为 img 的 src */
    private String image;

    /** 有效秒数，前端可据此显示倒计时或自动刷新 */
    private Long expireSeconds;
}
