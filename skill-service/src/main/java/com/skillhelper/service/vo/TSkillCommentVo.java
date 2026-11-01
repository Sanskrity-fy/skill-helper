package com.skillhelper.service.vo;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName TSkillCommentVo.java
 */
/**
 * 评价出参（技能详情页 / 服务商主页 / 管理端评价列表共用）。
 *
 * 字段分三块：
 *   - 评价本身：score / commentContent / createTime / status
 *   - 展示用的快照：skillTitle / orderNo（列表直接展示，不回查订单表）
 *   - 评价人信息：fromUserNickname / fromUserAvatar（由 skill-service 批量调
 *     skill-user 的 /internal/contact 补齐，绝不逐个 RPC，也绝不返回手机号）
 *
 * 匿名评价的处理：isAnonymous=1 时，**服务端**把 nickname 换成「匿名用户」、
 * avatar 置空，而不是把真实昵称下发给前端再让前端藏起来 —— 后者打开 F12 就穿了。
 * 管理员视图（adminList）走另一条查询，仍然拿到真实昵称用于核查。
 */
@Data
public class TSkillCommentVo {

    /*评价id*/
    private Long id;

    /*技能id*/
    private Long skillId;

    /*技能标题快照*/
    private String skillTitle;

    /*服务商id*/
    private Long sellerUserId;

    /*订单号（便于用户核对是哪一单）*/
    private String orderNo;

    /*子单号*/
    private String subOrderNo;

    /*评价人id*/
    private Long fromUserId;

    /*评价人昵称（匿名时为"匿名用户"，服务端替换）*/
    private String fromUserNickname;

    /*评价人头像（匿名时为 null）*/
    private String fromUserAvatar;

    /*评分1-5*/
    private Integer score;

    /*评价内容*/
    private String commentContent;

    /*0实名 1匿名*/
    private Integer isAnonymous;

    /*状态：0待审核 1正常 2已屏蔽（仅管理端视图有意义，用户视图恒为 1）*/
    private Integer status;

    /*状态描述，便于前端直接展示*/
    private String statusDesc;

    /*屏蔽理由（仅管理端视图返回，用户视图为 null）*/
    private String hideReason;

    /*服务商回复内容*/
    private String replyContent;

    /*回复时间*/
    private LocalDateTime replyTime;

    /*评价时间*/
    private LocalDateTime createTime;

    /*余额：当前登录用户是否可以回复这条评价（服务商本人且尚未回复）*/
    private Boolean canReply;
}
