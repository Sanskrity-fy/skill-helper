package com.skillhelper.user.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.skillhelper.user.entity.TNotice;
import com.skillhelper.user.vo.NoticeVo;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName TNoticeMapper.java
 */

/**
 * 公告数据访问。
 *
 * 「用户能看到哪些公告」这个条件在用户端和管理端是两个完全不同的 SQL，
 * 而且都带子查询 / 多角色 OR 条件，用 QueryWrapper 拼会很难读，
 * 所以全部放在 XML 里（与本项目其它带复杂条件的查询保持同一风格）。
 *
 * roleFilter 为什么是一个 List 而不是单个角色：
 *   一个人可以同时是客户和服务商（t_user_role 多行）。
 *   只取「第一个角色」会把另一类公告漏掉，用户会觉得「我明明是服务商却收不到服务商通知」。
 */
public interface TNoticeMapper extends BaseMapper<TNotice> {

    /** 当前用户未读的、可弹窗的已发布公告（登录后弹窗用），按发布时间倒序 */
    List<NoticeVo> selectUnread(@Param("userId") Long userId,
                                @Param("roles") List<String> roles,
                                @Param("limit") int limit);

    /** 当前用户未读公告总数（顶部按钮红点用） */
    long countUnread(@Param("userId") Long userId,
                     @Param("roles") List<String> roles);

    /** 当前用户可见的历史公告（含已读状态与阅读时间），按发布时间倒序 */
    List<NoticeVo> selectPageForUser(@Param("userId") Long userId,
                                     @Param("roles") List<String> roles,
                                     @Param("offset") long offset,
                                     @Param("size") long size);

    /** 用户可见历史公告总数 */
    long countForUser(@Param("userId") Long userId,
                      @Param("roles") List<String> roles);

    /** 管理端列表：不限角色，可按标题关键词与状态过滤 */
    List<NoticeVo> selectPageForAdmin(@Param("keyword") String keyword,
                                      @Param("status") Integer status,
                                      @Param("offset") long offset,
                                      @Param("size") long size);

    /** 管理端列表总数 */
    long countForAdmin(@Param("keyword") String keyword,
                       @Param("status") Integer status);
}
