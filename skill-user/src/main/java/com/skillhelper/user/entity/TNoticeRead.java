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
 * @fileName TNoticeRead.java
 */

/**
 * 公告已读记录（t_notice_read）。
 *
 * 为什么需要这张表：
 *   只有「已读」这一份事实，才能支撑「新公告弹一次、弹过的别再打扰」。
 *   没有它就只能二选一：每次登录都弹（用户被同一条公告反复打断），
 *   或者干脆不弹（新公告只能等用户自己去点）。
 *
 * 刻意不加 is_deleted：读过就是读过，业务上没有「取消已读」的含义；
 * 加个逻辑删除字段反而会让唯一键失效（同一对 notice+user 可能出现多行）。
 */
@Data
@TableName("t_notice_read")
public class TNoticeRead {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 公告 id */
    private Long noticeId;

    /** 读者用户 id */
    private Long userId;

    /** 首次阅读时间 */
    private LocalDateTime readTime;
}
