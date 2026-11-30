package com.skillhelper.rag.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName SensitiveWordSaveDto.java
 */

/** 违规词新增 / 修改请求体。 */
@Data
public class SensitiveWordSaveDto {

    /** 为空表示新增；有值表示修改 */
    private Long id;

    @NotBlank(message = "违规词不能为空")
    private String wordText;

    @NotBlank(message = "分类不能为空")
    private String category;

    /** 1 拦截 / 2 仅记录 */
    @NotNull(message = "处置动作不能为空")
    private Integer action;

    /** 拦截时回给用户的提示语，可为空（走统一兜底文案） */
    private String hitTip;

    private Integer status;
}
