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
 * @fileName TConsultSendDto.java
 */
/**
 * 发送咨询消息入参。
 *
 * 【clientMsgId 是幂等的关键】
 * 前端每发一条消息生成一个唯一 id（时间戳+随机数或 uuid）并保存在本地。
 * 网络超时重发时带着同一个 id 再来一次，
 * uk_client(session_id, client_msg_id) 会挡住重复落库，
 * Service 捕获 DuplicateKeyException 后把原消息返回 —— 用户只看到一条。
 *
 * 不传也允许（服务端按 null 处理），代价是失去重发幂等。
 * 所以前端应该总是传。
 *
 * 【没有 fromUserId】发送人 = 当前登录用户，且必须是会话双方之一。
 */
@Data
public class TConsultSendDto {

    /*会话id*/
    @NotNull(message = "会话id不能为空")
    private Long sessionId;

    /*消息内容（已脱敏前的原文，服务端负责打码）*/
    @NotBlank(message = "消息内容不能为空")
    @Size(max = 2000, message = "消息内容不能超过2000个字符")
    private String content;

    /*内容类型：1文本 2图片（图片时 content 是 OSS url）*/
    private Integer contentType;

    /*引用的技能id，可为空*/
    private Long skillId;

    /*前端生成的幂等id，强烈建议传*/
    @Size(max = 64, message = "clientMsgId 过长")
    private String clientMsgId;
}
