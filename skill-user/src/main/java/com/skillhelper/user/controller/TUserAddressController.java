package com.skillhelper.user.controller;

import com.skillhelper.common.result.Result;
import com.skillhelper.user.dto.TUserAddressAddDto;
import com.skillhelper.user.dto.TUserAddressUpdateDto;
import com.skillhelper.user.entity.TUserAddress;
import com.skillhelper.user.service.TUserAddressService;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName TUserAddressController.java
 */
/**
 * 收货地址接口（用户自助，登录即可，不需要权限码）。
 *
 * 鉴权约定：
 * - 全部接口都不加 @RequiresPermission：地址是用户私有数据，用权限码去管反而管错了对象；
 * - 但每条 SQL 都带 user_id（取自 token），别人的地址 id 传进来只会「查不到 / 影响 0 行」；
 * - 路径统一挂 /user/address，网关 /user/** 已经能转发，不需要改网关。
 *
 * 路径规划与 /service/category 对齐（add / update / {id} / list）：
 *   GET    /user/address/list        我的地址列表（默认地址排第一）
 *   GET    /user/address/{id}        我的某条地址
 *   POST   /user/address/add         新增
 *   PUT    /user/address/update      修改（部分更新）
 *   DELETE /user/address/{id}        逻辑删除
 *   PUT    /user/address/{id}/default 设为默认
 *
 * 注意 /user/address/list 与 /user/address/{id} 不会冲突：
 * Spring 的 AntPathMatcher 里字面量段比 {id} 更具体，list 优先命中字面量。
 */
@RestController
@RequestMapping("/user/address")
public class TUserAddressController {

    @Resource
    private TUserAddressService addressService;

    /** 我的地址列表：默认地址排第一，其余按更新时间倒序 */
    @GetMapping("/list")
    public Result<List<TUserAddress>> list() {
        return Result.success(addressService.listMyAddresses());
    }

    /** 我的某条地址 */
    @GetMapping("/{id}")
    public Result<TUserAddress> getById(@PathVariable("id") Long id) {
        return Result.success(addressService.getMyAddress(id));
    }

    /** 新增地址：body = { contactName, contactPhone, province, city, district, detailAddress, isDefault? } */
    @PostMapping("/add")
    public Result<Void> add(@RequestBody @Valid TUserAddressAddDto dto) {
        addressService.addAddress(dto);
        return Result.success();
    }

    /** 修改地址（部分更新，只传要改的字段）：body = { id, ... } */
    @PutMapping("/update")
    public Result<Void> update(@RequestBody @Valid TUserAddressUpdateDto dto) {
        addressService.updateAddress(dto);
        return Result.success();
    }

    /**
     * 逻辑删除地址。
     * 用 DELETE 而不是 GET：会改数据的接口不该能被浏览器预取触发。
     */
    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable("id") Long id) {
        addressService.deleteAddress(id);
        return Result.success();
    }

    /** 设为默认地址（同一用户的其它地址会被清掉默认标记） */
    @PutMapping("/{id}/default")
    public Result<Void> setDefault(@PathVariable("id") Long id) {
        addressService.setDefaultAddress(id);
        return Result.success();
    }
}
