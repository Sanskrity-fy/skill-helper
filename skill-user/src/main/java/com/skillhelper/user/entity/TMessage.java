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
 * @fileName TMessage.java
 */
/**
 * 站内消息。
 *
 * 【为什么这张表在 user_db、由 skill-user 统一落库】
 * 消息的生产者横跨多个服务（订单状态变更、技能审核结果、评价与回复、超时提醒），
 * 但消费者永远是「某个用户」。集中在用户域写有三个好处：
 *
 *   1. 只有一处写库，不会出现「4 个库各存一份、前端要聚合查 4 次」；
 *   2. 未读数只有一个来源，导航红点不会出现"两边对不上"；
 *   3. /user/** 在网关上已经配好路由，消息接口不需要再动网关配置
 *      （如果分库，前端就得为每个服务的消息各写一套）。
 *
 * 其它服务一律通过 /internal/message/send 投递，不要直连 user_db。
 *
 * 【bizType + bizId 是"点开跳哪"的关键】
 *   ORDER   + orderNo    → 订单详情
 *   SKILL   + skillId    → 技能详情
 *   CONSULT + sessionId  → 咨询会话
 *   COMMENT + orderNo    → 评价所在订单
 *   NOTICE  + noticeId   → 公告详情
 * 没有这两个字段，消息就只是一段死文本，用户点进去还得自己找。
 */
@Data
@TableName("t_message")
public class TMessage {

    /*主键id*/
    @TableId(type = IdType.AUTO)
    private Long id;

    /*接收人用户id*/
    private Long userId;

    /**
     * 消息类型（约定取值）：
     * ORDER_NEW / ORDER_STATUS / ORDER_TIMEOUT / SKILL_AUDIT / SKILL_STATUS
     * / CONSULT / COMMENT / SYSTEM
     */
    private String msgType;

    /*标题（列表直接展示）*/
    private String title;

    /*正文摘要*/
    private String content;

    /*业务类型：ORDER/SKILL/CONSULT/COMMENT/NOTICE*/
    private String bizType;

    /*业务主键（订单号 / skillId / 会话id）*/
    private String bizId;

    /*0未读 1已读*/
    private Integer isRead;

    /*已读时间*/
    private LocalDateTime readTime;

    /*逻辑删除(0 未删除 1 已删除)*/
    private Integer isDeleted;

    /*创建时间*/
    private LocalDateTime createTime;
}
