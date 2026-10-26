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
            fillAddress(vo, firstAddress.get(user.getId()));
            result.add(vo);
        }
        return result;
    }

    @Override
    public UserContactVo getUserAddress(Long userId, Long addressId) {
        if (userId == null || addressId == null) {
            return null;
        }
        // WHERE 同时带 id + user_id：越权只会查不到，不会把别人的地址内容带出来
        TUserAddress address = addressMapper.selectByIdAndUserId(addressId, userId);
        if (address == null) {
            return null;
        }
        TUser user = userMapper.selectById(userId);
        UserContactVo vo = new UserContactVo();
        vo.setUserId(userId);
        if (user != null) {
            vo.setUsername(user.getUsername());
            vo.setPhone(user.getPhone());
        }
        fillAddress(vo, address);
        return vo;
    }

    /**
     * 把地址实体摊平到 VO：既有 addressText 供「只需展示」的调用方直接用，
     * 也有逐字段 + 经纬度供 skill-order 下单时做快照（拼串是拆不开的）。
     */
    private void fillAddress(UserContactVo vo, TUserAddress address) {
        if (vo == null) {
            return;
        }
        if (address == null) {
            // 用户没有地址：全部留 null，前端要能区分「没设置」和「空串」
            vo.setAddressText(null);
            return;
        }
        vo.setAddressId(address.getId());
        vo.setContactName(address.getContactName());
        vo.setContactPhone(address.getContactPhone());
        vo.setProvince(address.getProvince());
        vo.setCity(address.getCity());
        vo.setDistrict(address.getDistrict());
        vo.setDetailAddress(address.getDetailAddress());
        vo.setLng(address.getLng());
        vo.setLat(address.getLat());
        vo.setGeoStatus(address.getGeoStatus());
        vo.setAddressText(formatAddress(address));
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
