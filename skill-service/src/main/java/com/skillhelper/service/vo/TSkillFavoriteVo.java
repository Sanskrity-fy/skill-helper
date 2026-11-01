package com.skillhelper.service.vo;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName TSkillFavoriteVo.java
 */
/**
 * 「我的收藏」列表项。
 *
 * 【关键设计：失效收藏也要返回，只是带 invalid 标记】
 * 用 INNER JOIN 技能表的话，技能被下架/删掉后收藏会凭空消失，
 * 用户会疑惑「我收藏的东西哪去了」，而且 total 会和实际看不到的条数对不上。
 * 所以这里必须 LEFT JOIN，并把技能当前状态一起带出来给前端做灰显。
 *
 * 同理，marketWhere 里那个 LEFT JOIN 类目也是同一个道理 ——
 * 分页列表上的 JOIN 一律用 LEFT，具体是否展示由字段决定，不由 JOIN 决定。
 */
@Data
public class TSkillFavoriteVo {

    /*技能id*/
    private Long skillId;

    /*收藏时间*/
    private LocalDateTime favoriteTime;

    /*技能标题（技能已删除时仍返回快照名，避免卡片完全空白）*/
    private String skillTitle;

    /*封面图*/
    private String coverImg;

    /*单价*/
    private BigDecimal price;

    /*技能当前状态：0待审核 1上架 2已下架 3驳回；技能已被删除时为 null*/
    private Integer skillStatus;

    /*服务商id*/
    private Long sellerUserId;

    /*是否失效：技能已删除 或 不是上架状态*/
    private Boolean invalid;

    /*失效原因，前端直接展示（如"该技能已下架"）*/
    private String invalidReason;
}
