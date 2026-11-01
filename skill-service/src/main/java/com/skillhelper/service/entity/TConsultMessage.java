package com.skillhelper.service.entity;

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
 * @fileName TConsultMessage.java
 */
/**
 * 咨询消息。
 *
 * 【分页必须用游标(id)，不能用 offset】
 * 聊天记录是持续增长的列表。用 LIMIT 0,20 读第二页时，如果期间进来了 3 条新消息，
 * 第二页会把第一页的尾部又给你一遍（数据整体后移了 3 位）。
 * 用 id 游标（WHERE id < beforeId ORDER BY id DESC）就没有这个问题，
 * 而且 idx_session_cursor (session_id, id) 是完全顺序扫描，永远不用回表排序。
 *
 * 【client_msg_id 幂等】
 * 前端每次发消息带一个自己生成的 clientMsgId。网络抖动重发时，
 * uk_client (session_id, client_msg_id) 会挡住重复落库，Service 捕获
 * DuplicateKeyException 后直接把原消息返回 —— 用户只看到一条，不会看到两条。
 *
 * 【先落库，再推送】
 * 推送（SSE/WebSocket）是可选的加速通道，绝不承担送达保证。
 * 顺序必须是「落库 → 事务提交 → 推送」，反过来会出现对方点进会话却查不到这条消息。
 * 离线消息靠「连上后按 lastMsgId 拉增量」兜底。
 *
 * 【risk_flag 内容风控】
 * 需求要求「联系方式脱敏展示，避免站外交易」。仅靠展示层脱敏是挡不住的，
 * 所以发送时就用正则把手机号/微信号/QQ 号替换成掩码，命中时 risk_flag=1 留痕，
 * 方便运营事后核查是谁在往站外引流。
 */
@Data
@TableName("t_consult_message")
public class TConsultMessage {
    /*主键id*/
    @TableId(type = IdType.AUTO)
    private Long id;

    /*所属会话id*/
    private Long sessionId;

    /*发送人*/
    private Long fromUserId;

    /*接收人（冗余：未读统计与对账直接按它查，不必回会话表取另一方）*/
    private Long toUserId;

    /*内容类型：1文本 2图片*/
    private Integer contentType;

    /*消息内容（已脱敏）*/
    private String content;

    /*本条消息引用的技能id（技能卡片上下文），可为空*/
    private Long skillId;

    /*0未读 1已读*/
    private Integer isRead;

    /*已读时间*/
    private LocalDateTime readTime;

    /*1 = 命中站外联系方式风控（内容已脱敏，仅留痕）*/
    private Integer riskFlag;

    /*前端生成的幂等id*/
    private String clientMsgId;

    /*逻辑删除(0 未删除 1 已删除)*/
    private Integer isDeleted;

    /*发送时间*/
    private LocalDateTime createTime;
}
