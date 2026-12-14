package com.skillhelper.user.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @create 2026-10-12 09:38
 * @project skill-helper
 * @fileName RegisterDto.java
 */
/**
 * 注册入参。
 *
 * 自助注册不接受账号与角色：账号由系统随机分配（返回值带回给页面），
 * 角色统一写默认的 customer；管理端新增用户时才通过 username / roleId 指定。
 * 注册成功后由 Service 直接写 t_user_role。
 */
@Data
public class RegisterDto {

    /**
     * 账号。
     *
     * 自助注册不填也不用填：由系统随机分配一个纯数字账号并回传（类似 QQ 号）。
     * 管理端新增用户必须填，前端会照常做非空与重名校验。
     */
    private String username;

    @NotBlank(message = "密码不能为空")
    private String password;

    /**
     * 手机号。与 email 二选一至少填一个。
     */
    @Pattern(regexp = "^$|^1[3-9]\\d{9}$", message = "手机号格式不正确")
    private String phone;

    /**
     * 邮箱。与 phone 二选一至少填一个。
     */
    @Pattern(regexp = "^$|^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$",
            message = "邮箱格式不正确")
    @Size(max = 100, message = "邮箱长度不能超过 100 个字符")
    private String email;

    /* ==================================================================
     * 验证码（短信 / 邮箱）
     * ==================================================================
     * 【校验规则：手机号优先】
     *   填了手机号 → 必须提供 phoneCode，此时 emailCode 不校验（即使填了也忽略）；
     *   只有邮箱   → 必须提供 emailCode。
     * 也就是说「填了两个就只验手机号那一个」，因为手机号是更强的身份凭证
     * （SIM 卡在你手上），而邮箱在找回密码链路里本来就是次选。
     * 这条规则在 TUserServiceImpl#checkVerifyCodes 里实现，注解表达不了。
     */
    private String phoneCode;

    private String emailCode;

    /**
     * 角色id（t_role.id）。
     *
     * 自助注册（POST /user/register）不再使用该字段：用户不能自选身份，
     * 后端统一按默认的 customer 角色落库，卖家身份由管理端分配。
     * 管理端新增用户（POST /user，需要 user:manage）必须传，且允许任意已存在角色。
     */
    private Long roleId;
}
