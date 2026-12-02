package com.skillhelper.user.service;

import com.skillhelper.user.dto.NoticeSaveDto;
import com.skillhelper.user.vo.NoticeVo;
import com.skillhelper.user.vo.PageVo;

import java.util.List;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName TNoticeService.java
 */

/**
 * 系统公告服务。
 *
 * 分两类方法，语义完全不同，命名上刻意区分：
 *   ForCurrentUser —— 走 UserContext 取当前登录用户，按他的角色过滤可见范围，带已读状态；
 *   ForAdmin       —— 全量列表，不按角色过滤，用于管理端。
 * 混在一起会很容易写出「管理员查看时按自己的角色过滤，导致漏掉其它角色的公告」这种 bug。
 */
public interface TNoticeService {

    /** 当前用户未读、且允许弹窗的已发布公告（登录后弹窗用） */
    List<NoticeVo> listUnreadForCurrentUser(int limit);

    /** 当前用户未读公告数（顶部按钮红点用） */
    long countUnreadForCurrentUser();

    /**
     * 标记已读。
     *
     * @param noticeIds 为空表示「全部标为已读」—— 用户点了弹窗的「我知道了，
     *                  别再提醒」时，前端不传 id 即可，不必先查一遍有哪些未读。
     */
    void markRead(List<Long> noticeIds);

    /** 当前用户可见的历史公告（带日期与已读状态） */
    PageVo<NoticeVo> pageForCurrentUser(Long pageNum, Long pageSize);

    /* ==================== 管理端 ==================== */

    PageVo<NoticeVo> pageForAdmin(Long pageNum, Long pageSize, String keyword, Integer status);

    /** 新增或编辑；返回公告 id */
    Long save(NoticeSaveDto dto);

    /** 发布（草稿 → 已发布），写发布时间 */
    void publish(Long id);

    /** 下线（已发布 → 已下线），写下线时间 */
    void offline(Long id);

    /** 逻辑删除 */
    void remove(Long id);
}
