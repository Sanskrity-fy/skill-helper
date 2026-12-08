package com.skillhelper.service.vo;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName TConsultMessageVo.java
 */
/**
 * 咨询消息出参。
 *
 * 这个对象同时是「HTTP 拉取」「SSE 推送」「WebSocket 推送」的载荷，
 * 三处共用一个结构，前端不需要为不同通道写两套解析逻辑。
 *
 * fromMe 由服务端按当前登录用户算好：
 * 前端如果用 fromUserId 和自己的 id 比较，一旦前端缓存的身份过期
 * 就会出现「自己发的消息显示在左边」这种低级错乱。
 */
@Data
public class TConsultMessageVo {

    /*消息id（游标分页就靠它）*/
    private Long id;

    /*会话id*/
    private Long sessionId;

    /*发送人id*/
    private Long fromUserId;

    /**
     * 发送人昵称。
     *
     * 为什么由服务端补在这里，而不是让前端拿 fromUserId 去查：
     *   一屏可能同时出现两个人的消息，前端逐条查就是 N+1；
     *   而且 skill-service 本来就要为用户信息跨服务调 skill-user，多带一个字段是顺手的。
     * 取值口径与其它模块一致（UserBriefVo.displayName：昵称 → 账号兜底），
     * 所以补完默认昵称之后，这里天然就是「靠谱的鲸鱼527」而不是一串邮箱。
     */
    private String fromNickname;

    /*发送人头像，前端画头像用；没有则显示昵称首字*/
    private String fromAvatar;

    /*接收人id*/
    private Long toUserId;

    /*是否我发的（服务端算好）*/
    private Boolean fromMe;

    /*1文本 2图片*/
    private Integer contentType;

    /*内容（已脱敏）*/
    private String content;

    /*引用的技能id，可为空*/
    private Long skillId;

    /*0未读 1已读*/
    private Integer isRead;

    /*已读时间*/
    private LocalDateTime readTime;

    /*1 = 本条消息曾命中站外联系方式风控（内容已打码）*/
    private Integer riskFlag;

    /*发送时间*/
    private LocalDateTime createTime;
}
