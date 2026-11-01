package com.skillhelper.user.service;

import com.skillhelper.common.profile.UserBriefVo;

import java.util.List;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName TUserProfileService.java
 */
/**
 * 用户公开信息（内部接口用）。
 *
 * 【为什么不复用 TUserContactService】
 * 那个接口返回的是**明文手机号 + 完整地址**，是为「下单需要收货地址」设计的。
 * 而评价列表、咨询会话、服务商主页只需要「昵称 + 头像」——
 * 让它们拿到完整地址属于不必要的数据暴露：
 * 只要有一个调用方一时疏忽把 DTO 直接 return 给前端，就是一次隐私泄露。
 *
 * 所以这里单独给一个窄接口，连手机号都是**已经脱敏过**的掩码串。
 */
public interface TUserProfileService {

    /**
     * 批量取用户公开信息。
     *
     * 一次 IN 查询取回整页所需的昵称/头像，避免评价列表里逐条 RPC。
     * 查不到的用户直接不出现在结果里（调用方负责兜底展示）。
     */
    List<UserBriefVo> listBriefs(List<Long> userIds);

    /** 单个用户（内部用；查不到返回 null） */
    UserBriefVo getBrief(Long userId);
}
