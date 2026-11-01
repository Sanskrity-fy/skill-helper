package com.skillhelper.common.profile;

import lombok.Data;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName UserBriefVo.java
 */
/**
 * 用户公开信息（昵称 / 头像 / 脱敏手机号）。
 *
 * 【为什么不能直接复用 UserContactVo】
 * UserContactVo 是为「下单需要买家收货地址、卖家服务地址」设计的，
 * 里面带着**明文手机号**和完整地址。而评价列表、咨询会话、服务商主页
 * 这些场景只需要「昵称 + 头像」，根本不需要、也绝不应该拿到别人的地址。
 *
 * 把两类需求塞进同一个 DTO 的后果是：任何拿到 DTO 的地方都握着
 * 一份不该有的隐私数据，只要有人一时疏忽把它直接 return 给前端，
 * 就是一次信息泄露。所以这里单独拆一个窄接口。
 *
 * displayName 的取值顺序由 skill-user 决定（nickname → username 兜底），
 * 调用方不需要自己判断「昵称为空时显示什么」。
 */
@Data
public class UserBriefVo {

    /*用户id*/
    private Long userId;

    /*登录账号（仅用于内部识别，不保证可对外展示）*/
    private String username;

    /*昵称*/
    private String nickname;

    /**
     * 展示名：昵称优先，为空时退回账号。
     * 服务端算好，避免前端在十几个页面各写一遍 `nickname || username`。
     */
    private String displayName;

    /*头像 url，未设置时为 null（前端显示默认头像）*/
    private String avatar;

    /**
     * 已脱敏的手机号（如 138****1234）。
     *
     * 注意这个字段**本身就是掩码串**，不存在明文版本
     * —— skill-user 在内部接口里就直接脱敏了，不做「返回明文、调用方自己打码」。
     * 那样只要有一个调用方忘了打码就是事故。
     */
    private String maskedPhone;
}
