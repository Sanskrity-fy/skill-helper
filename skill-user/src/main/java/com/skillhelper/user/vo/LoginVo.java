package com.skillhelper.user.vo;

import lombok.Data;

import java.util.List;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName LoginVo.java
 */
/**
 * 登录返回体。
 *
 * token 里只含 userId/username；roles/permissions 是当场查库返回给前端做
 * 按钮级显隐用的，服务端鉴权不依赖前端 —— 前端藏了按钮不代表接口就安全。
 *
 * 身份只剩 roles 一个来源（原来的 userType 已删除，见 sql/drop_user_type.sql）。
 */
@Data
public class LoginVo {

    private Long userId;

    private String username;

    /**
     * 昵称（展示名）。
     *
     * 登录时就下发，是为了让右上角头像旁、聊天气泡上方这些地方能直接显示昵称，
     * 不必再额外调一次 /user/me 拿。注册时会自动分配默认昵称，
     * 用户也可以在「编辑资料」里改。
     *
     * 与 username 的分工：username 是登录凭据（不可变、全局唯一），
     * nickname 是展示名（可改、允许重名）。前端展示优先用 nickname，
     * 拿不到才退回 username。
     */
    private String nickname;

    private String phone;

    private String avatar;

    /** 访问令牌，后续请求放在请求头 Authorization: Bearer xxx */
    private String token;

    /** 角色码，如 ["customer"] */
    private List<String> roles;

    /** 角色id，前端做管理端表单回显时可直接用 */
    private List<Long> roleIds;

    /** 权限码，如 ["order:pay","order:cancel"] */
    private List<String> permissions;
}
