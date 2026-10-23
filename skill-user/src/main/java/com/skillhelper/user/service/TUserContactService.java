package com.skillhelper.user.service;

import com.skillhelper.common.contact.UserContactVo;

import java.util.List;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName TUserContactService.java
 */
/**
 * 用户联系方式查询（内部接口专用）。
 *
 * 为什么单开一个 Service 而不是塞进 TUserService：
 * 这里的方法【不做身份校验】—— 调用方是同机其它微服务（skill-service 的技能市场），
 * 请求里没有用户身份。所以它只允许从 /internal/** 暴露，那个前缀网关没有路由。
 */
public interface TUserContactService {

    /** 单个用户：手机号 + 默认地址文本 */
    UserContactVo getContact(Long userId);

    /**
     * 批量：一次查出多个用户的联系方式（技能市场一页可能有多个卖家）。
     * 查不到的用户不会出现在返回里，调用方按 id 做兜底即可。
     */
    List<UserContactVo> listContacts(List<Long> userIds);
}
