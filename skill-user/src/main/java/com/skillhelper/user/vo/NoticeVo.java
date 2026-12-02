package com.skillhelper.user.vo;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName NoticeVo.java
 */

/**
 * 公告出参（用户端与管理端共用）。
 *
 * 把 typeLabel / statusLabel 一起下发，而不是让前端各自维护一份字典：
 *   两端（用户端「查看公告」和管理端「公告管理」）都要显示同样的文案，
 *   写在 Java 里只有一处事实源，改文案不会漏掉某个页面。
 */
@Data
public class NoticeVo {

    private Long id;

    private String title;

    private String content;

    /** 1 系统公告 / 2 活动通知 / 3 维护通知 */
    private Integer noticeType;

    /** 类型中文名 */
    private String noticeTypeLabel;

    /** ALL 或 customer,provider 组合 */
    private String targetRole;

    /** 是否登录后弹窗 */
    private Integer isPopup;

    /** 0 草稿 / 1 已发布 / 2 已下线 */
    private Integer status;

    private String statusLabel;

    /** 发布时间（用户端展示的「日期」就是它，不是 createTime） */
    private LocalDateTime publishTime;

    private LocalDateTime offlineTime;

    private LocalDateTime updateTime;

    /** 当前用户是否已读（管理端恒为 null：管理员看的是全量列表，不关心自己的已读状态） */
    private Boolean readFlag;

    private LocalDateTime readTime;
}
