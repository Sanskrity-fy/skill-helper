package com.skillhelper.user.service.impl;

import com.skillhelper.common.profile.UserBriefVo;
import com.skillhelper.common.utils.MaskUtil;
import com.skillhelper.user.entity.TUser;
import com.skillhelper.user.mapper.TUserMapper;
import com.skillhelper.user.service.TUserProfileService;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName TUserProfileServiceImpl.java
 */
@Service
public class TUserProfileServiceImpl implements TUserProfileService {

    @Resource
    private TUserMapper userMapper;

    @Override
    public List<UserBriefVo> listBriefs(List<Long> userIds) {
        if (userIds == null || userIds.isEmpty()) {
            return List.of();
        }
        // 去重 + 过滤 null：调用方经常把「一页里重复出现的同一个卖家」直接传进来，
        // 不先去重会让 IN 子句里塞一堆重复 id（虽然结果正确，但纯属浪费）
        List<Long> ids = new ArrayList<>(new LinkedHashSet<>(
                userIds.stream().filter(Objects::nonNull).toList()));
        if (ids.isEmpty()) {
            return List.of();
        }

        // MyBatis-Plus 的 selectBatchIds 自动带 is_deleted = 0
        List<TUser> users = userMapper.selectBatchIds(ids);
        if (users == null || users.isEmpty()) {
            return List.of();
        }

        List<UserBriefVo> result = new ArrayList<>(users.size());
        for (TUser user : users) {
            result.add(toBrief(user));
        }
        return result;
    }

    @Override
    public UserBriefVo getBrief(Long userId) {
        if (userId == null) {
            return null;
        }
        TUser user = userMapper.selectById(userId);
        return user == null ? null : toBrief(user);
    }

    /**
     * 实体 → 公开信息。
     *
     * 【两条硬规则】
     * 1. displayName 的兜底顺序（昵称 → 账号）在这里定，调用方不用管；
     * 2. 手机号**在这里就脱敏**，返回的 UserBriefVo 里根本不存在明文。
     *    绝不能做成「返回明文，让调用方自己打码」—— 只要有一个调用方忘了，
     *    就是一次信息泄露，而且这类遗漏在 code review 里极难发现。
     *
     * realName（实名）刻意不出现：它只该给后台管理用。
     */
    private UserBriefVo toBrief(TUser user) {
        UserBriefVo vo = new UserBriefVo();
        vo.setUserId(user.getId());
        vo.setUsername(user.getUsername());
        vo.setNickname(user.getNickname());
        vo.setAvatar(user.getAvatar());

        String display = user.getNickname();
        if (display == null || display.isBlank()) {
            display = user.getUsername();
        }
        vo.setDisplayName(display == null ? "用户" + user.getId() : display);

        vo.setMaskedPhone(MaskUtil.maskPhone(user.getPhone()));
        return vo;
    }
}
