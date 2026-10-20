package com.skillhelper.user.controller;

import com.skillhelper.common.auth.RequiresPermission;
import com.skillhelper.common.auth.UserContext;
import com.skillhelper.common.exception.BizException;
import com.skillhelper.common.result.Result;
import com.skillhelper.common.result.ResultCode;
import com.skillhelper.common.utils.ResultUtil;
import com.skillhelper.user.dto.LoginDto;
import com.skillhelper.user.dto.RegisterDto;
import com.skillhelper.user.entity.TUser;
import com.skillhelper.user.service.TUserService;
import com.skillhelper.user.vo.LoginVo;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @create 2026-10-12 11:19
 * @project skill-helper
 * @fileName TUserController.java
 */
/**
 * 用户接口。
 *
 * 鉴权约定（配合 AuthInterceptor + @RequiresPermission）：
 * - /register、/login：公开，网关白名单放行，不校验身份。
 * - /uploadAvatar、/me：需要登录（身份取自 token），但不需要额外权限。
 * - 其余全部为管理端接口，需要 user:manage 权限。
 *
 * 注意：查不到身份时抛 IDENTITY_MISSING(1006) 而不是 UNAUTHORIZED(401)，
 * 便于区分「绕过了网关」和「token 过期」。
 */
@RestController
@RequestMapping("/user")
public class TUserController {

    @Autowired
    private TUserService userService;

    /** 注册（公开） */
    @PostMapping("/register")
    public Result<Void> register(@RequestBody @Valid RegisterDto dto) {
        userService.register(dto);
        return ResultUtil.success();
    }

    /** 登录（公开）：返回 token + 用户信息 + 角色/权限码 */
    @PostMapping("/login")
    public Result<LoginVo> login(@RequestBody @Valid LoginDto dto) {
        return ResultUtil.success(userService.login(dto));
    }

    /**
     * 查看当前登录用户自己的信息。
     *
     * 之所以要单独开这个接口：下面 GET /user/{id} 已收紧为 user:manage，
     * 普通用户查自己资料若走那个接口就会被拦。本接口身份取自 token，
     * 客户端无法指定查谁，因此不存在越权。
     */
    @GetMapping("/me")
    public Result<TUser> me() {
        Long userId = UserContext.getUserId();
        if (userId == null) {
            throw new BizException(ResultCode.IDENTITY_MISSING);
        }
        TUser user = userService.getById(userId);
        if (user != null) {
            user.setPassword(null);
        }
        return ResultUtil.success(user);
    }

    /** 新增用户（管理端） */
    @PostMapping
    @RequiresPermission("user:manage")
    public Result<Void> add(@RequestBody RegisterDto dto) {
        userService.register(dto);
        return ResultUtil.success();
    }

    /** 逻辑删除用户（管理端） */
    @DeleteMapping("/{id}")
    @RequiresPermission("user:manage")
    public Result<Void> delete(@PathVariable("id") Long id) {
        userService.removeById(id);
        return ResultUtil.success();
    }

    /** 修改用户（管理端） */
    @PutMapping
    @RequiresPermission("user:manage")
    public Result<Void> update(@RequestBody TUser user) {
        // 不通过这个接口改密码，避免明文覆盖
        user.setPassword(null);
        userService.updateById(user);
        return ResultUtil.success();
    }

    /** 根据 id 查询用户（管理端；普通用户查自己请用 /user/me） */
    @GetMapping("/{id}")
    @RequiresPermission("user:manage")
    public Result<TUser> getById(@PathVariable("id") Long id) {
        TUser user = userService.getById(id);
        if (user != null) {
            user.setPassword(null);
        }
        return ResultUtil.success(user);
    }

    /**
     * 条件查询用户列表（管理端）。
     * 未加权限前这个接口会泄露全部用户手机号，务必保持 user:manage。
     */
    @GetMapping("/list")
    @RequiresPermission("user:manage")
    public Result<List<TUser>> list(@RequestParam(value="phone",required = false) String phone,
                                    @RequestParam(value="userType",required = false) Integer userType) {
        List<TUser> list = userService.lambdaQuery()
                .like(phone != null, TUser::getPhone, phone)
                .eq(userType != null, TUser::getUserType, userType)
                .orderByDesc(TUser::getCreateTime)
                .list();
        list.forEach(u -> u.setPassword(null));
        return ResultUtil.success(list);
    }

    /**
     * 头像上传接口（需登录）
     *
     * 身份从 token 解析，不接受 userId 参数，防止越权覆盖他人头像。
     * Postman: POST /user/uploadAvatar
     *          Headers: Authorization: Bearer xxx
     *          Body: form-data, key=file, 选择图片
     * 请通过网关访问：http://localhost:8080/user/uploadAvatar
     */
    @PostMapping("/uploadAvatar")
    public Result<String> uploadAvatar(@RequestParam("file") MultipartFile file){
        return Result.success(userService.uploadAvatar(file));
    }

    /** 查用户已绑定的角色id（管理端，角色勾选框回显用） */
    @GetMapping("/{userId}/roles")
    @RequiresPermission("user:manage")
    public Result<List<Long>> getUserRoles(@PathVariable("userId") Long userId) {
        return Result.success(userService.getRoleIdsByUserId(userId));
    }

    /**
     * 覆盖式绑定用户角色（管理端）：body 传角色id数组，传 [] 即清空全部角色。
     *
     * 这个接口能把任意用户绑成管理员，是最需要守住的一个，
     * 必须保持 user:manage，绝不能放开。
     */
    @PutMapping("/{userId}/roles")
    @RequiresPermission("user:manage")
    public Result<Void> bindUserRoles(@PathVariable("userId") Long userId,
                                      @RequestBody List<Long> roleIds) {
        userService.bindRoles(userId, roleIds);
        return Result.success();
    }
}
