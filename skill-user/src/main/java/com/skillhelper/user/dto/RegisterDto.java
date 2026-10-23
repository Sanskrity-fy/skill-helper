package com.skillhelper.user.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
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
 * 角色通过 roleId 指定（前端注册页的角色卡片就是它的来源，
 * 由 GET /user/roles/options 查库下发），注册成功后由 Service 直接写 t_user_role。
 *
 * 不再有 userType：身份只由角色表达，避免 t_user.user_type 与 t_user_role 两套事实源脱节。
 */
@Data
public class RegisterDto {

    @NotBlank(message = "账号不能为空")
    private String username;

    @NotBlank(message = "密码不能为空")
    private String password;

    @NotBlank(message = "手机号不能为空")
    @Pattern(regexp = "^1[3-9]\\d{9}$", message = "手机号格式不正确")
    private String phone;

    /**
     * 角色id（t_role.id）。
     *
     * 自助注册（POST /user/register）只允许 customer(客户) / provider(卖家)，
     * 传其它角色会被拒绝，防止有人把管理员注册出来；
     * 管理端新增用户（POST /user，需要 user:manage）允许任意已存在角色。
     */
    @NotNull(message = "请选择角色")
    private Long roleId;
}
