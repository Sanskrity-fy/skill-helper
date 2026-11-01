package com.skillhelper.common.message;

import lombok.Data;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName MessageSendDto.java
 */
/**
 * 站内消息投递入参（跨服务 DTO）。
 *
 * 为什么消息表统一放在 user_db、由 skill-user 落库：
 *   - 消息的生产者横跨订单、技能审核、咨询、超时提醒等多个服务，
 *     但消费者永远是「某个用户」；
 *   - 集中在用户域写，就不会出现 4 个库各存一份、前端聚合查 4 次；
 *   - /user/** 在网关上已经配好路由，消息接口不需要再改网关。
 *
 * 其它服务一律通过 skill-user 的 /internal/message/send 投递，不要直连 user_db。
 *
 * bizType + bizId 是「点开消息跳哪」的关键：
 *   ORDER + orderNo    → 订单详情
 *   SKILL + skillId    → 技能详情
 *   CONSULT + sessionId → 咨询会话
 *   COMMENT + commentId → 评价详情
 *   NOTICE  + noticeId  → 公告详情
 */
@Data
public class MessageSendDto {

    /** 接收人用户id */
    private Long userId;

    /**
     * 消息类型（约定取值，前端据此选图标/颜色）：
     * ORDER_NEW / ORDER_STATUS / ORDER_TIMEOUT / SKILL_AUDIT / SKILL_STATUS
     * / CONSULT / COMMENT / SYSTEM
     */
    private String msgType;

    /** 消息标题（列表直接展示，不要为空） */
    private String title;

    /** 正文摘要，可为空 */
    private String content;

    /** 业务类型：ORDER / SKILL / CONSULT / COMMENT / NOTICE */
    private String bizType;

    /** 业务主键（订单号 / skillId / 会话id），跳转用 */
    private String bizId;
}
