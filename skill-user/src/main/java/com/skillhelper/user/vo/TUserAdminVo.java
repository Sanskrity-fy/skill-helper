package com.skillhelper.user.vo;

import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName TUserAdminVo.java
 */
/**
 * 管理端用户列表出参：用户资料 + 已绑定角色。
 *
 * 为什么要单独做 VO 而不是直接返回 TUser：
 * 1. 去掉 userType 之后，列表页如果不带角色，管理员根本看不出谁是客户谁是卖家；
 * 2. 逐个用户再查一次角色就是典型的 N+1，这里在 SQL 里用 GROUP_CONCAT 一次带出来。
 *
 * roleCodesRaw / roleIdsRaw 是 GROUP_CONCAT 的原始结果（如 "customer,provider"），
 * 只是给 Service 拆分用，加了 @JsonIgnore 不会出现在响应里。
 */
@Data
public class TUserAdminVo {

    private Long id;

    private String username;

    private String phone;

    private String avatar;

    private String realName;

    /*账户状态(0禁用 1正常)*/
    private Integer status;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;

    @JsonIgnore
    private String roleCodesRaw;

    @JsonIgnore
    private String roleIdsRaw;

    /** 角色码列表，如 ["customer"] */
    private List<String> roles;

    /** 角色id列表，可直接喂给「分配角色」的勾选框 */
    private List<Long> roleIds;
}
