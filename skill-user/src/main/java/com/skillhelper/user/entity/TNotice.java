package com.skillhelper.user.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName TNotice.java
 */

/**
 * 系统公告（t_notice）。
 *
 * 状态机很简单，但三个状态各有用途，不能合并成一个「是否可见」的布尔：
 *   0 草稿   —— 管理员写好了但还没想好什么时候发，不能给用户看到；
 *   1 已发布 —— 用户可见，若 is_popup=1 则登录后弹窗；
 *   2 已下线 —— 曾经发过、现在撤回。保留记录是因为「发过什么」本身要可追溯，
 *               直接删掉的话，用户反馈「我之前看到过一条公告」就查不到了。
 *
 * targetRole 存 'ALL' 或 'customer,provider' 这种逗号串，
 * 与 t_rag_doc_info.role_scope 保持同一套写法，读代码时不用记两套规则。
 */
@Data
@TableName("t_notice")
public class TNotice {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 标题 */
    private String title;

    /** 正文，支持换行（前端按 pre-wrap 渲染） */
    private String content;

    /** 1 系统公告 / 2 活动通知 / 3 维护通知 */
    private Integer noticeType;

    /** 可见角色：ALL 或 customer,provider,admin 的逗号组合 */
    private String targetRole;

    /** 是否登录后主动弹窗：1 是 / 0 否 */
    private Integer isPopup;

    /** 0 草稿 / 1 已发布 / 2 已下线 */
    private Integer status;

    /** 发布时间：只在状态变为「已发布」时写入 */
    private LocalDateTime publishTime;

    /** 下线时间 */
    private LocalDateTime offlineTime;

    /** 发布人（管理员 user id） */
    private Long operatorId;

    /** 逻辑删除：0 未删除 / 1 已删除 */
    private Integer isDeleted;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
