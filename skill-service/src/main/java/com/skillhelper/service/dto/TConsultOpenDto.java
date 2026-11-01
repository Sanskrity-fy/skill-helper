package com.skillhelper.service.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName TConsultOpenDto.java
 */
/**
 * 打开（或创建）咨询会话入参。
 *
 * 【只需要 sellerUserId，不需要 buyerUserId】
 * 买家 = 当前登录用户。让前端传 buyerUserId 等于允许冒充别人发起咨询。
 *
 * 【为什么要传 skillId】
 * 从技能详情页点「咨询」进来时，会话上方要显示一张技能卡片，
 * 让服务商知道对方在问哪个技能。这个 id 只作为会话的「首次来源」记录，
 * 不参与会话唯一键（见 TConsultSession 的注释）。
 *
 * 【方向校验】
 * 如果当前登录用户本身就是服务商，且 sellerUserId 等于自己，直接拒绝 ——
 * 自己和自己聊天没有任何业务含义，还会把未读数搞乱。
 */
@Data
public class TConsultOpenDto {

    /*要咨询的服务商id*/
    @NotNull(message = "服务商id不能为空")
    private Long sellerUserId;

    /*来源技能id，可为空（0 或 null 表示店铺级咨询）*/
    private Long skillId;

    /**
     * 首条消息内容（可选）。
     * 从技能详情页点「咨询」时通常带一句「你好，这个技能…」，
     * 允许在创建会话的同时把第一条消息一起发出去，省掉一次请求。
     */
    @Size(max = 2000, message = "消息内容不能超过2000个字符")
    private String firstMessage;
}
