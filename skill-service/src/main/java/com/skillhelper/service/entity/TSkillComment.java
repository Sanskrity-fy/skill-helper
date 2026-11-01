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
 * @create 2026-09-30 15:14
 * @project skill-helper
 * @fileName TSkillComment.java
 */
/**
 * 技能评价实体。
 *
 * 【optimize_v2 改造】四个关键点，每个都对应一个真实缺陷：
 *
 * 1. 新增 seller_user_id，唯一键改成 (order_id, seller_user_id)。
 *    原表只有 order_id，但订单已经改成一单多卖家（卖家下沉到 t_order_item）。
 *    如果唯一键只有 order_id，一个订单里 A、B 两个服务商只有一个人能评价，
 *    第二个人插入直接撞键 —— 这是本次改造最重要的一处修正。
 *    「同一订单仅可评价一次」的正确语义是「每个子单评一次」。
 *
 * 2. 用 status 表达屏蔽，而不是 is_deleted。
 *    需求要求「删除须填写理由并保留原始记录」，所以：
 *      status=2（已屏蔽）→ 不进列表、不计入评分，但管理员仍能看到原文；
 *      is_deleted=1       → 用户/系统真删除，正常视图彻底消失。
 *    两者分工明确，屏蔽操作永远不动 is_deleted。
 *
 * 3. 新增 reply_content / reply_time：服务商可以回复评价，
 *    回复通过站内消息通知评价人（需求「服务商回复等消息」）。
 *
 * 4. 冗余 order_no / sub_order_no / skill_title 快照：
 *    评价列表要展示「哪个订单、哪个技能」，跨库回查订单表代价高，
 *    而且订单号是业务主键，冗余它是安全且必要的。
 *
 * 幂等的实现：**不靠「先查再插」，靠 uk_order_seller 唯一索引**。
 * 查-插之间有窗口，并发下必然双写；唯一索引是唯一能兜住并发的手段，
 * Service 层捕获 DuplicateKeyException 转成友好提示。
 */
@Data
@TableName("t_skill_comment")
public class TSkillComment {
    /*主键id*/
    @TableId(type = IdType.AUTO)
    private Long id;

    /*技能id*/
    private Long skillId;

    /*被评价服务商id（一单多卖家时唯一键必须带上它）*/
    private Long sellerUserId;

    /*所属子单号*/
    private String subOrderNo;

    /*订单号（冗余，列表直接展示）*/
    private String orderNo;

    /*关联订单id*/
    private Long orderId;

    /*评价人（= 订单买家）*/
    private Long fromUserId;

    /*评分1-5*/
    private Integer score;

    /*状态：见 CommentStatusEnum（0待审核 1正常展示 2已屏蔽）*/
    private Integer status;

    /*评价内容*/
    private String commentContent;

    /*屏蔽理由（status=2 时必填）*/
    private String hideReason;

    /*屏蔽操作人*/
    private Long hideBy;

    /*屏蔽时间*/
    private LocalDateTime hideTime;

    /*服务商回复内容*/
    private String replyContent;

    /*回复时间*/
    private LocalDateTime replyTime;

    /*0实名 1匿名（匿名只对普通用户隐藏昵称，管理员仍可追溯）*/
    private Integer isAnonymous;

    /*逻辑删除(0 未删除 1 已删除)*/
    private Integer isDeleted;

    /*创建时间*/
    private LocalDateTime createTime;

    /*更新时间*/
    private LocalDateTime updateTime;
}
