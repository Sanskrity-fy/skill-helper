package com.skillhelper.user.service.impl;

import com.skillhelper.common.contact.UserContactVo;
import com.skillhelper.user.entity.TUser;
import com.skillhelper.user.entity.TUserAddress;
import com.skillhelper.user.mapper.TUserAddressMapper;
import com.skillhelper.user.mapper.TUserMapper;
import com.skillhelper.user.service.TUserContactService;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName TUserContactServiceImpl.java
 */
@Service
public class TUserContactServiceImpl implements TUserContactService {

    @Resource
    private TUserMapper userMapper;
    @Resource
    private TUserAddressMapper addressMapper;

    @Override
    public UserContactVo getContact(Long userId) {
        if (userId == null) {
            return null;
        }
        List<UserContactVo> list = listContacts(List.of(userId));
        return list.isEmpty() ? null : list.get(0);
    }

    @Override
    public List<UserContactVo> listContacts(List<Long> userIds) {
        if (userIds == null || userIds.isEmpty()) {
            return List.of();
        }
        List<Long> ids = new ArrayList<>(new LinkedHashSet<>(userIds))
                .stream().filter(Objects::nonNull).toList();
        if (ids.isEmpty()) {
            return List.of();
        }

        // 1. 手机号：MyBatis-Plus 的 selectBatchIds 自动带 is_deleted = 0
        List<TUser> users = userMapper.selectBatchIds(ids);
        if (users == null || users.isEmpty()) {
            return List.of();
        }

        // 2. 地址：一次批量查出所有用户的地址（默认地址排最前），再按 userId 取首条
        Map<Long, TUserAddress> firstAddress = new HashMap<>();
        List<TUserAddress> addresses = addressMapper.selectByUserIds(ids);
        if (addresses != null) {
            for (TUserAddress address : addresses) {
                // 排序已保证「每人第一条是默认地址」，putIfAbsent 只留第一条
                firstAddress.putIfAbsent(address.getUserId(), address);
            }
        }

        // 3. 组装
        List<UserContactVo> result = new ArrayList<>(users.size());
        for (TUser user : users) {
            UserContactVo vo = new UserContactVo();
            vo.setUserId(user.getId());
            vo.setUsername(user.getUsername());
            vo.setPhone(user.getPhone());
            vo.setAddressText(formatAddress(firstAddress.get(user.getId())));
            result.add(vo);
        }
        return result;
    }

    /** 省 市 区 详细地址；全空返回 null（前端要能区分「没设置地址」和「空串」） */
    private String formatAddress(TUserAddress address) {
        if (address == null) {
            return null;
        }
        StringBuilder sb = new StringBuilder();
        for (String part : new String[]{address.getProvince(), address.getCity(),
                address.getDistrict(), address.getDetailAddress()}) {
            if (part != null && !part.isBlank()) {
                if (sb.length() > 0) {
                    sb.append(' ');
                }
                sb.append(part.trim());
            }
        }
        return sb.length() == 0 ? null : sb.toString();
    }
}
