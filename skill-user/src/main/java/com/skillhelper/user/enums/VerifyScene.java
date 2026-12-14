package com.skillhelper.user.enums;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName VerifyScene.java
 */

/**
 * 验证码使用场景。
 *
 * 为什么要把「场景」放进 Redis key：
 *   同一个手机号可能既在注册时收过码，又在找回密码时收过码。
 *   如果共用一个 key，注册流程拿到的码能被用来通过找回密码的校验 ——
 *   等于把「注册一个账号」的凭证升级成了「改任意账号密码」的凭证。
 *   按场景隔离之后，两条链路的验证码互不通用。
 */
public enum VerifyScene {

    /** 注册 */
    REGISTER("register", "注册"),

    /** 找回密码 */
    RESET_PWD("reset", "找回密码"),

    /** 登录（手机号/邮箱 + 验证码）：账号是系统随机分配的，大多数用户记不住，验证码登录是主路径 */
    LOGIN("login", "登录");

    /** 写入 Redis key 的片段，用短小的英文避免 key 过长 */
    private final String key;
    private final String desc;

    VerifyScene(String key, String desc) {
        this.key = key;
        this.desc = desc;
    }

    public String getKey() {
        return key;
    }

    public String getDesc() {
        return desc;
    }
}
