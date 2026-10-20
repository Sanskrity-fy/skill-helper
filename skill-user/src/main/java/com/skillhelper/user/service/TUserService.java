package com.skillhelper.user.service;

import com.baomidou.mybatisplus.spring.service.IService;
import com.skillhelper.user.dto.LoginDto;
import com.skillhelper.user.dto.RegisterDto;
import com.skillhelper.user.entity.TUser;
import com.skillhelper.user.vo.LoginVo;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @create 2026-10-12 11:15
 * @project skill-helper
 * @fileName TUserService.java
 */
public interface TUserService extends IService<TUser> {

    /** 注册 */
    void register(RegisterDto dto);

    /**
     * 登录，成功返回 token + 用户信息 + 角色/权限码。
     * 注意：不再返回 TUser（无 token 无法完成后续鉴权）。
     */
    LoginVo login(LoginDto dto);

    /**
     * 上传当前登录用户的头像。
     * 注意：不再接收 userId 参数 —— 身份取自 token，避免越权覆盖他人头像。
     * @param file 头像文件
     * @return 头像url
     */
    String uploadAvatar(MultipartFile file);

    /** 查用户已绑定的角色id列表 */
    List<Long> getRoleIdsByUserId(Long userId);

    /** 覆盖式绑定用户角色（传空列表即清空该用户全部角色） */
    void bindRoles(Long userId, List<Long> roleIds);
}
