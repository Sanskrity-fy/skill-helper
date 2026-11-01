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
 * @fileName TConsultSession.java
 */
/**
 * 咨询会话。
 *
 * 【唯一键为什么是 (buyer_user_id, seller_user_id)，不含 skill_id】
 * 买家咨询同一个服务商的 3 个技能，如果唯一键带 skill_id，就会分裂成 3 个互不相干的对话，
 * 服务商侧看到的是三段断片，连上下文都拼不起来。
 * 真实 IM 都是「人与人一个会话」，所以 skill_id 记在会话上表示「首次从哪个技能发起」，
 * 只用于在消息上方展示技能卡片，不参与唯一性。
 *
 * 【未读数为什么冗余在会话表】
 * 导航栏红点要高频读。如果每次都 COUNT(*) FROM t_consult_message WHERE to_user_id=? AND is_read=0，
 * 一旦某个用户有几百条未读，这个查询就是热点。
 * 冗余成 buyer_unread / seller_unread 之后，总未读数变成「扫一遍会话表求和」，
 * idx_buyer_time / idx_seller_time 直接覆盖。消息表的 (to_user_id, is_read)
 * 索引只作为每日对账的兜底，不进主链路。
 *
 * 【会话列表页只查这一张表】
 * last_msg_preview / last_msg_time / last_msg_id 三个字段就是为了这个：
 * 微信式会话列表需要「最后一条消息摘要 + 时间 + 未读数」，
 * 每次都去消息表捞最后一条会变成 N+1。
 */
@Data
@TableName("t_consult_session")
public class TConsultSession {
    /*主键id*/
    @TableId(type = IdType.AUTO)
    private Long id;

    /*需求方用户id*/
    private Long buyerUserId;

    /*服务商用户id*/
    private Long sellerUserId;

    /*首次咨询来源技能（0 = 店铺级咨询）*/
    private Long skillId;

    /*最后一条消息id*/
    private Long lastMsgId;

    /*最后一条消息摘要（截断，列表直接展示）*/
    private String lastMsgPreview;

    /*最后一条消息时间（会话列表按它倒序）*/
    private LocalDateTime lastMsgTime;

    /*需求方未读数（冗余）*/
    private Integer buyerUnread;

    /*服务商未读数（冗余）*/
    private Integer sellerUnread;

    /*状态：1进行中 2已关闭*/
    private Integer status;

    /*创建时间*/
    private LocalDateTime createTime;

    /*更新时间*/
    private LocalDateTime updateTime;
}
