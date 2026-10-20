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
 */
@Data
public class LoginVo {

    private Long userId;

    private String username;

    private String phone;

    private String avatar;

    /** 用户类型(1普通用户 2技能服务商)，仅作业务属性，不参与鉴权 */
    private Integer userType;

    /** 访问令牌，后续请求放在请求头 Authorization: Bearer xxx */
    private String token;

    /** 角色码，如 ["customer"] */
    private List<String> roles;

    /** 权限码，如 ["order:pay","order:cancel"] */
    private List<String> permissions;
}
