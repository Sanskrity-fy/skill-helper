package com.skillhelper.service.vo;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName TConsultSessionVo.java
 */
/**
 * 咨询会话出参（会话列表项）。
 *
 * 一次 SQL 就把「对方昵称、对方头像、最后一条消息、未读数」全部带出来：
 * 这几个字段决定会话列表的渲染，任何一项要额外 RPC 就会变成 N+1。
 *
 * peerUserId / peerNickname 是从「我」的视角算出来的对方：
 *   - 我是买家 → peer 是服务商
 *   - 我是卖家 → peer 是买家
 * 这样前端不需要判断自己是哪一方，直接渲染即可。
 */
@Data
public class TConsultSessionVo {

    /*会话id*/
    private Long id;

    /*对方的用户id*/
    private Long peerUserId;

    /*对方昵称*/
    private String peerNickname;

    /*对方头像*/
    private String peerAvatar;

    /*首次咨询来源技能id（0=店铺级）*/
    private Long skillId;

    /*来源技能标题（技能卡片展示）*/
    private String skillTitle;

    /*最后一条消息id（前端拿它做增量拉取的游标起点）*/
    private Long lastMsgId;

    /*最后一条消息摘要*/
    private String lastMsgPreview;

    /*最后一条消息时间（列表按它倒序）*/
    private LocalDateTime lastMsgTime;

    /*我的未读数（红点）*/
    private Integer myUnread;

    /*1进行中 2已关闭*/
    private Integer status;

    /*我在这个会话里的角色：BUYER / SELLER，前端据此决定已读回执发给谁*/
    private String myRole;
}
