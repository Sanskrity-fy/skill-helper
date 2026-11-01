package com.skillhelper.service.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @create 2026-09-30 15:13
 * @project skill-helper
 * @fileName TSkillInfo.java
 */
/**
 * 技能实体。
 *
 * 【optimize_v2 改造】三处变化，都对应需求里明确要求的字段：
 *
 * 1. status 从 3 态扩到 4 态，新增 3=审核驳回。
 *    驳回必须带 reject_reason，否则卖家不知道该改什么；
 *    audit_time / audit_user_id 让「审核过程可追溯」能落到字段上。
 *    取值见 {@link com.skillhelper.service.enums.SkillStatusEnum}。
 *
 * 2. 交付三要素 deliver_content / deliver_standard / deliver_cycle 独立成列。
 *    原来这些内容全塞在 skill_desc 一个 text 里，既没法在列表页展示
 *    「交付周期 3 天」，也没法做筛选。
 *
 * 3. 冗余计数 sales_count / rating_avg / rating_count / favorite_count / comment_count。
 *    为什么不在查询时 JOIN t_skill_comment 现算：市场列表要「按销量/评分排序 + 分页 +
 *    每行展示评分」，聚合值一旦参与排序就必须先全量算完再 LIMIT，索引彻底失效。
 *    冗余成列后 idx_market_sales / idx_market_rate 一个索引就吃掉「过滤+排序+分页」。
 *    一致性靠「同事务增量更新 + 每日定时重算」双保险。
 */
@Data
@TableName("t_skill_info")
public class TSkillInfo {
    /*主键id*/
    @TableId(type = IdType.AUTO)
    private Long id;

    /*服务商用户id*/
    private Long userId;

    /*类目id*/
    private Long categoryId;

    /*技能标题*/
    private String skillTitle;

    /*技能详情描述*/
    private String skillDesc;

    /*单价*/
    private BigDecimal price;

    /*封面图*/
    private String coverImg;

    /*交付内容（可多条，换行分隔）*/
    private String deliverContent;

    /*交付标准*/
    private String deliverStandard;

    /*交付周期(天)*/
    private Integer deliverCycle;

    /*成交笔数（冗余，按已完成明细的 num 累加）*/
    private Integer salesCount;

    /*综合评分（冗余，= 展示中评价的平均分）*/
    private BigDecimal ratingAvg;

    /*评价条数（冗余，= 展示中评价的条数）*/
    private Integer ratingCount;

    /*收藏数（冗余）*/
    private Integer favoriteCount;

    /*展示中评价数（冗余，与 ratingCount 同源，分开存是为了将来支持"只打分不写内容"）*/
    private Integer commentCount;

    /*状态：见 SkillStatusEnum（0待审核 1审核通过(上架) 2已下架 3审核驳回）*/
    private Integer status;

    /*驳回理由（status=3 时必填）*/
    private String rejectReason;

    /*最近一次审核时间*/
    private LocalDateTime auditTime;

    /*审核人（管理员用户id）*/
    private Long auditUserId;

    /*逻辑删除(0 未删除 1 已删除)*/
    private Integer isDeleted;

    /*创建时间*/
    private LocalDateTime createTime;

    /*更新时间*/
    private LocalDateTime updateTime;
}
