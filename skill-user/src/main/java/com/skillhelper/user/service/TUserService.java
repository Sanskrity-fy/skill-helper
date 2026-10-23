package com.skillhelper.user.service;

import com.baomidou.mybatisplus.spring.service.IService;
import com.skillhelper.user.dto.LoginDto;
import com.skillhelper.user.dto.RegisterDto;
import com.skillhelper.user.entity.TUser;
import com.skillhelper.user.vo.LoginVo;
import com.skillhelper.user.vo.PageVo;
import com.skillhelper.user.vo.TRoleVo;
import com.skillhelper.user.vo.TUserAdminVo;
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

    /**
     * 自助注册（公开接口）：校验账号/手机号唯一，并按 dto.roleId 绑定角色。
     * 只允许选择 customer / provider，管理员角色必须走管理端分配。
     */
    void register(RegisterDto dto);

    /**
     * 管理端新增用户：与 register 的区别只有一点 —— 允许绑定任意已存在角色
     * （包括 admin），因为调用方已经通过 user:manage 鉴权。
     */
    void createUserByAdmin(RegisterDto dto);

    /** 注册页可选角色（查库，只返回 customer / provider） */
    List<TRoleVo> listRegisterableRoles();

    /**
     * 管理端用户分页：带角色码/角色id，支持手机号与角色过滤。
     *
     * @param pageNum  页码，null 或 &lt;1 按 1 处理
     * @param pageSize 每页条数，null 或 &lt;1 按 10 处理，上限 100
     * @param phone    手机号模糊，可空
     * @param roleId   只看某角色的用户，可空
     */
    PageVo<TUserAdminVo> getUserPage(Long pageNum, Long pageSize, String phone, Long roleId);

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
