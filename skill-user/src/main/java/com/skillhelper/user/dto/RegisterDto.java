package com.skillhelper.user.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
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
 * 角色通过 roleId 指定（前端注册页的角色卡片就是它的来源，
 * 由 GET /user/roles/options 查库下发），注册成功后由 Service 直接写 t_user_role。
 *
 * 不再有 userType：身份只由角色表达，避免 t_user.user_type 与 t_user_role 两套事实源脱节。
 *
 * 【手机号 / 邮箱二选一】
 *   任务书要求「支持手机号或邮箱注册」，所以两个字段都允许为空，
 *   但至少要有一个 —— 这条跨字段规则单靠注解表达不了，放在 Service 里校验。
 *
 *   两个字段的正则都写成 ^$|... 的形式：允许空串，但非空时必须合法。
 *   （null 本来就通过 @Pattern，这里额外放行空串，是为了让前端把
 *     「用户没填」统一提交成空串时不会被格式校验误伤。）
 */
@Data
public class RegisterDto {

    @NotBlank(message = "账号不能为空")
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
     * 这两个字段只对「自助注册」生效；管理端新增用户（POST /user）不校验 ——
     * 管理员本来就有 user:manage 权限，让他去收一条验证码没有意义，
     * 而且他填的很可能是别人（新员工）的手机号，根本收不到。
     *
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
     * 自助注册（POST /user/register）只允许 customer(客户) / provider(卖家)，
     * 传其它角色会被拒绝，防止有人把管理员注册出来；
     * 管理端新增用户（POST /user，需要 user:manage）允许任意已存在角色。
     */
    @NotNull(message = "请选择角色")
    private Long roleId;
}
