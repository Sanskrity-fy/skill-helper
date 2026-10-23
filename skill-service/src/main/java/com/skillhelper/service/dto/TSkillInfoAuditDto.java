package com.skillhelper.service.dto;

import jakarta.validation.constraints.NotNull;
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
 * update 的归属校验是「只能改自己的」，卖家一旦能传 status 就能把待审核的技能
 * 直接置为上架，审核形同虚设。审核是管理端的动作，必须走另一个权限码。
 *
 * status 只允许 1(通过/上架) 或 2(驳回/下架)：
 * 0(待审核) 是「还没审」的状态，由发布流程写入，审核接口不应该能把技能退回未审。
 */
@Data
public class TSkillInfoAuditDto {

    /*技能id*/
    @NotNull(message = "技能id不能为空")
    private Long id;

    /*审核结果：1 通过(上架) 2 驳回(下架)*/
    @NotNull(message = "审核结果不能为空")
    private Integer status;
}
