package com.skillhelper.user.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName NoticeSaveDto.java
 */

/**
 * 新增 / 编辑公告入参。
 *
 * 注意 status 与 publishTime 的关系：
 *   发布动作（status 改成 1）由 Service 负责写 publishTime，
 *   不接受前端直接传时间 —— 否则会出现「公告发布了但发布时间是昨天」
 *   或者「发布时间在未来却被当成已发布」这类需要额外规则去兜的脏数据。
 */
@Data
public class NoticeSaveDto {

    /** 为空表示新增；有值表示编辑 */
    private Long id;

    @NotBlank(message = "标题不能为空")
    @Size(max = 200, message = "标题最多 200 个字符")
    private String title;

    @NotBlank(message = "正文不能为空")
    @Size(max = 20000, message = "正文最多 20000 个字符")
    private String content;

    /** 1 系统公告 / 2 活动通知 / 3 维护通知，留空默认 1 */
    private Integer noticeType;

    /** ALL 或 customer,provider；留空默认 ALL */
    private String targetRole;

    /** 是否登录后弹窗：1 是 / 0 否，留空默认 1 */
    private Integer isPopup;

    /**
     * 保存时的状态：0 存草稿 / 1 直接发布。
     * 传其它值（比如 2 已下线）会被拒绝 —— 下线要走单独的接口，
     * 因为下线需要同时写 offline_time，不能靠一次普通保存蒙混过去。
     */
    private Integer status;
}
