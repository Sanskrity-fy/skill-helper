package com.skillhelper.user.service;

import com.skillhelper.user.dto.TUserAddressAddDto;
import com.skillhelper.user.dto.TUserAddressUpdateDto;
import com.skillhelper.user.entity.TUserAddress;

import java.util.List;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName TUserAddressService.java
 */
/**
 * 收货地址（用户自助维护）。
 *
 * 所有方法的 userId 都取自登录身份（token -> 网关 X-User-Id -> UserContext），
 * 不接受调用方指定，因此天然不存在越权：别人的地址 id 传进来只会「查不到 / 影响 0 行」。
 *
 * 权限上只需要登录（不加 @RequiresPermission）：地址是用户自己的私有数据，
 * 用权限码去管反而管错了对象 —— 环境里 skill-user 的 AuthInterceptor 对
 * 未标注解的方法只做「有身份就写入 UserContext」，所以这里必须自己校验身份（1006）。
 */
public interface TUserAddressService {

    /** 我的地址列表：默认地址排第一 */
    List<TUserAddress> listMyAddresses();

    /** 查我的某条地址，不存在或不是我的抛 404 */
    TUserAddress getMyAddress(Long id);

    /** 新增地址：第一条强制默认；传 isDefault=1 会清掉其它默认 */
    void addAddress(TUserAddressAddDto dto);

    /** 修改地址（部分更新） */
    void updateAddress(TUserAddressUpdateDto dto);

    /** 逻辑删除地址；删的是默认地址时会自动把最新的一条设为默认 */
    void deleteAddress(Long id);

    /** 设为默认地址（其它地址的默认标记会被清掉） */
    void setDefaultAddress(Long id);
}
