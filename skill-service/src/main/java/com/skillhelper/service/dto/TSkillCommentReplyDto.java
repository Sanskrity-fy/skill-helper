package com.skillhelper.service.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName TSkillCommentReplyDto.java
 */
/**
 * 服务商回复评价入参。
 *
 * 只有「被评价的那个服务商本人」能回复 —— 这条校验在 Service 里做：
 * 拿 comment.sellerUserId 和当前登录用户比对。
 * 写在这里是因为不能靠权限码解决：任意两个服务商都有 skill:publish 之类的相同权限码，
 * 权限码只能表达「你是服务商」，表达不了「你是这条评价的当事人」。
 *
 * 一条评价只允许回复一次（不做楼中楼）：
 * 需求只要求「服务商回复」，多层嵌套会让展示与通知都复杂化，
 * 而且真正需要多轮沟通时应该走咨询会话。
 */
@Data
public class TSkillCommentReplyDto {

    /*评价id*/
    @NotNull(message = "评价id不能为空")
    private Long commentId;

    /*回复内容*/
    @NotBlank(message = "回复内容不能为空")
    @Size(max = 1000, message = "回复内容不能超过1000个字符")
    private String replyContent;
}
