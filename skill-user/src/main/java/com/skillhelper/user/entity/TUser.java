package com.skillhelper.user.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @create 2026-09-30 14:38
 * @project skill-helper
 * @fileName TUser.java
 */
/**
 * 用户实体。
 *
 * 注意：这里【没有】userType 字段。
 * 早期版本用 t_user.user_type(1普通用户/2技能服务商) 区分身份，但那份数据和
 * t_user_role 是两套事实来源，很容易脱节（注册只写 user_type、不写 t_user_role，
 * 结果"服务商"调不通 skill-service，因为它只认 provider 角色码）。
 * 现在身份统一由「用户 ↔ 角色」这张关联表表达，注册时就把选中的角色写进 t_user_role。
 * 对应的 DDL 见 sql/drop_user_type.sql。
 */
@Data
@TableName("t_user")
public class TUser {
    /**主键id*/
    @TableId(type = IdType.AUTO)
    private Long id;

    /**用户账号*/
    private String username;

    /**
     * 用户密码（BCrypt 哈希）。
     * 加 @JsonIgnore：从序列化层杜绝泄露，避免每个接口都要手动 setPassword(null)，
     * 以后新增接口忘了置空也不会把哈希吐给前端。
     */
    @JsonIgnore
    private String password;

    /**手机号*/
    private String phone;

    /**
     * 邮箱（optimize_v2 新增）。
     *
     * 需求①「支持手机号或邮箱注册」。uk_phone / uk_email 都允许 NULL 多行 ——
     * MySQL 的唯一索引对 NULL 不生效，所以「只填手机号」和「只填邮箱」的用户
     * 可以天然共存，不需要额外的分支处理。
     */
    private String email;

    /**头像*/
    private String avatar;

    /**真实姓名*/
    private String realName;

    /**
     * 昵称（optimize_v2 新增）。
     *
     * 评价列表、咨询会话、服务商主页都只需要「昵称 + 头像」，
     * 不应该为此把 realName 暴露出去 —— 那是实名信息，只该给后台看。
     */
    private String nickname;

    /**最后登录时间*/
    private LocalDateTime lastLoginTime;

    /**账户状态(0禁用 1正常)*/
    private Integer status;

    /**逻辑删除(0正常 1删除)*/
    @TableLogic(value = "0", delval = "1")
    private Integer isDeleted;

    /**创建时间*/
    private LocalDateTime createTime;

    /**更新时间*/
    private LocalDateTime updateTime;
}
