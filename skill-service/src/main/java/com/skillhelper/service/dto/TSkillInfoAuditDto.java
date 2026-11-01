package com.skillhelper.service.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName TSkillInfoAuditDto.java
 */
/**
 * 技能审核入参（管理端，需要 skill:audit）。
 *
 * 为什么单独开一个审核接口，而不是让卖家在 update 里传 status：
 * update 的归属校验是「只能改自己」，卖家一旦能传 status 就能把待审核的技能
 * 直接置为上架，审核形同虚设。审核是管理端的动作，必须走另一个权限码。
 *
 * status 允许三种取值（对应 SkillStatusEnum）：
 *   1 审核通过（上架）   —— 市场可见
 *   3 审核驳回           —— 必须填 rejectReason，卖家能看到理由并改完重提
 *   2 强制下架           —— 审核通过后才发现违规时使用，也要填理由
 *
 * 刻意不允许 0(待审核)：那是「还没审」的状态，由发布流程和卖家重提写入，
 * 审核接口不应该能把技能退回未审（否则审核记录就断了）。
 */
@Data
public class TSkillInfoAuditDto {

    /*技能id*/
    @NotNull(message = "技能id不能为空")
    private Long id;

    /*审核结果：1 通过(上架) / 2 强制下架 / 3 驳回*/
    @NotNull(message = "审核结果不能为空")
    private Integer status;

    /**
     * 驳回/下架理由。
     * status=3 或 status=2 时必填（Service 里校验，不放注解：
     * 因为 status=1 时这个字段应该允许为空，注解做不到"条件必填"）。
     */
    @Size(max = 500, message = "驳回理由不能超过500个字符")
    private String rejectReason;
}
