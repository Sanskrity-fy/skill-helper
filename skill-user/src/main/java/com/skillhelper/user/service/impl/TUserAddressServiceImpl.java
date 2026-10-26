package com.skillhelper.user.service.impl;

import com.skillhelper.common.auth.UserContext;
import com.skillhelper.common.exception.BizException;
import com.skillhelper.common.result.ResultCode;
import com.skillhelper.user.dto.TUserAddressAddDto;
import com.skillhelper.user.dto.TUserAddressUpdateDto;
import com.skillhelper.user.entity.TUserAddress;
import com.skillhelper.user.mapper.TUserAddressMapper;
import com.skillhelper.user.service.TUserAddressService;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.regex.Pattern;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName TUserAddressServiceImpl.java
 */
@Service
public class TUserAddressServiceImpl implements TUserAddressService {

    /** 与 RegisterDto 上的手机号规则保持一致 */
    private static final Pattern PHONE_PATTERN = Pattern.compile("^1[3-9]\\d{9}$");

    private static final int DEFAULT_YES = 1;
    private static final int DEFAULT_NO = 0;

    /** 坐标解析状态：0 待解析（用户没在地图上选点） / 1 已解析 */
    private static final int GEO_PENDING = 0;
    private static final int GEO_OK = 1;

    @Resource
    private TUserAddressMapper addressMapper;

    @Override
    public List<TUserAddress> listMyAddresses() {
        List<TUserAddress> list = addressMapper.selectByUserId(currentUserId());
        return list == null ? List.of() : list;
    }

    @Override
    public TUserAddress getMyAddress(Long id) {
        Long userId = currentUserId();
        TUserAddress address = addressMapper.selectByIdAndUserId(id, userId);
        if (address == null) {
            throw new BizException(ResultCode.NOT_FOUND.getCode(), "地址不存在或不属于你");
        }
        return address;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void addAddress(TUserAddressAddDto dto) {
        Long userId = currentUserId();

        String phone = requireText(dto.getContactPhone(), "收件人电话不能为空");
        if (!PHONE_PATTERN.matcher(phone).matches()) {
            throw new BizException(ResultCode.PARAM_ERROR.getCode(), "手机号格式不正确");
        }

        Long count = addressMapper.countByUserId(userId);
        boolean first = count == null || count == 0;
        // 第一条地址强制默认：否则用户新增完地址，「默认地址」还空着，下单时又要多一步
        boolean makeDefault = first || Integer.valueOf(DEFAULT_YES).equals(dto.getIsDefault());
        if (makeDefault) {
            addressMapper.clearDefault(userId);
        }

        TUserAddress address = new TUserAddress();
        address.setUserId(userId);
        address.setContactName(requireText(dto.getContactName(), "收件人姓名不能为空"));
        address.setContactPhone(phone);
        address.setProvince(requireText(dto.getProvince(), "省份不能为空"));
        address.setCity(requireText(dto.getCity(), "城市不能为空"));
        address.setDistrict(requireText(dto.getDistrict(), "区/县不能为空"));
        address.setDetailAddress(requireText(dto.getDetailAddress(), "详细地址不能为空"));
        // 坐标来自前端地图选点（高德 JS API），没传就留空并标记待解析：
        // 这里绝不臆造坐标——假坐标会让订单里的距离变成错数据，比没有更糟。
        address.setLng(dto.getLng());
        address.setLat(dto.getLat());
        address.setGeoStatus(resolveGeoStatus(dto.getLng(), dto.getLat()));
        address.setIsDefault(makeDefault ? DEFAULT_YES : DEFAULT_NO);
        address.setIsDeleted(0);
        LocalDateTime now = LocalDateTime.now();
        address.setCreateTime(now);
        address.setUpdateTime(now);

        addressMapper.insert(address);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateAddress(TUserAddressUpdateDto dto) {
        Long userId = currentUserId();

        // 先查一次：既校验归属，也拿到"当前是不是默认地址"，后面决定要不要补默认
        TUserAddress exist = addressMapper.selectByIdAndUserId(dto.getId(), userId);
        if (exist == null) {
            throw new BizException(ResultCode.NOT_FOUND.getCode(), "地址不存在或不属于你");
        }

        if (dto.getContactPhone() != null && !PHONE_PATTERN.matcher(dto.getContactPhone().trim()).matches()) {
            throw new BizException(ResultCode.PARAM_ERROR.getCode(), "手机号格式不正确");
        }
        if (Integer.valueOf(DEFAULT_YES).equals(dto.getIsDefault())) {
            // 换成它当默认，先清掉其它
            addressMapper.clearDefault(userId);
        }

        TUserAddress update = new TUserAddress();
        update.setId(dto.getId());
        update.setUserId(userId);
        update.setContactName(optionalText(dto.getContactName(), "收件人姓名不能为空"));
        update.setContactPhone(optionalText(dto.getContactPhone(), "收件人电话不能为空"));
        update.setProvince(optionalText(dto.getProvince(), "省份不能为空"));
        update.setCity(optionalText(dto.getCity(), "城市不能为空"));
        update.setDistrict(optionalText(dto.getDistrict(), "区/县不能为空"));
        update.setDetailAddress(optionalText(dto.getDetailAddress(), "详细地址不能为空"));
        // 坐标：null 表示"不改"，两个都传了才把状态改成已解析
        update.setLng(dto.getLng());
        update.setLat(dto.getLat());
        if (dto.getLng() != null && dto.getLat() != null) {
            update.setGeoStatus(GEO_OK);
        }
        update.setIsDefault(dto.getIsDefault());
        update.setUpdateTime(LocalDateTime.now());

        // 影响 0 行说明 id 不存在 / 已删除 / 不属于你
        if (addressMapper.update(update) == 0) {
            throw new BizException(ResultCode.NOT_FOUND.getCode(), "地址不存在或不属于你");
        }

        // 用户点了「清除坐标」：update 表达不了写 NULL，走单独一条语句
        if (Boolean.TRUE.equals(dto.getClearGeo())) {
            addressMapper.clearGeo(dto.getId(), userId);
        }

        // 把唯一的默认地址改成了普通地址时，补一条默认，保持「有地址就有默认」
        ensureDefaultExists(userId, dto.getId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteAddress(Long id) {
        Long userId = currentUserId();

        TUserAddress exist = addressMapper.selectByIdAndUserId(id, userId);
        if (exist == null) {
            throw new BizException(ResultCode.NOT_FOUND.getCode(), "地址不存在或不属于你");
        }
        if (addressMapper.logicDelete(id, userId) == 0) {
            throw new BizException(ResultCode.NOT_FOUND.getCode(), "地址不存在或已删除");
        }
        // 删掉的是默认地址：把剩下最新的一条顶上来，避免"没有默认地址"
        if (Integer.valueOf(DEFAULT_YES).equals(exist.getIsDefault())) {
            ensureDefaultExists(userId, null);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void setDefaultAddress(Long id) {
        Long userId = currentUserId();

        if (addressMapper.selectByIdAndUserId(id, userId) == null) {
            throw new BizException(ResultCode.NOT_FOUND.getCode(), "地址不存在或不属于你");
        }
        // 先清后设，两步在同一事务里，中途失败会一起回滚，不会出现「没有默认地址」的窗口
        addressMapper.clearDefault(userId);
        addressMapper.setDefaultById(id, userId);
    }

    // ------------------------------------------------------------------
    // 内部工具
    // ------------------------------------------------------------------

    /** 登录身份：来自网关透传的 X-User-Id（AuthInterceptor 写入 UserContext） */
    private Long currentUserId() {
        Long userId = UserContext.getUserId();
        if (userId == null) {
            // 与 skill-user 其它接口保持一致：1006 = 服务端没收到身份（多半绕过了网关）
            throw new BizException(ResultCode.IDENTITY_MISSING);
        }
        return userId;
    }

    /**
     * 该用户当前没有默认地址时，挑一条顶上来。
     *
     * @param justChangedId 刚刚被改成「非默认」的那条地址 id（删除场景传 null）。
     *                      补位时把它排除掉：否则它 update_time 最新，会被自己又选回去，
     *                      用户点了「取消默认」看起来毫无反应。
     *                      若排除后没有别的地址了（只有这一条），说明这份数据必须保留默认，
     *                      此时再把它设回默认 —— 保持「有地址就有且只有一条默认」。
     */
    private void ensureDefaultExists(Long userId, Long justChangedId) {
        Long defaults = addressMapper.countDefault(userId);
        if (defaults != null && defaults > 0) {
            return;
        }
        TUserAddress candidate = addressMapper.selectLatestByUserId(userId, justChangedId);
        if (candidate == null) {
            // 只剩被排除的那一条有效地址
            candidate = addressMapper.selectLatestByUserId(userId, null);
        }
        if (candidate != null) {
            addressMapper.setDefaultById(candidate.getId(), userId);
        }
    }

    /** 两个坐标都在才算解析成功；只传一个视为无效，按待解析处理 */
    private Integer resolveGeoStatus(BigDecimal lng, BigDecimal lat) {
        return (lng != null && lat != null) ? GEO_OK : GEO_PENDING;
    }

    /** 必填字段：null 或空白都拒绝（@NotBlank 只挡住新增接口，Service 也可能被内部调用） */
    private String requireText(String value, String message) {
        if (value == null || value.isBlank()) {
            throw new BizException(ResultCode.PARAM_ERROR.getCode(), message);
        }
        return value.trim();
    }

    /** 部分更新字段：null 表示"不改"，空串则表示"改成空"，这里统一拒绝空串 */
    private String optionalText(String value, String message) {
        if (value == null) {
            return null;
        }
        if (value.isBlank()) {
            throw new BizException(ResultCode.PARAM_ERROR.getCode(), message);
        }
        return value.trim();
    }
}
