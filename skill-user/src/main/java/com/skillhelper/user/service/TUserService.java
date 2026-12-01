package com.skillhelper.user.service;

import com.baomidou.mybatisplus.spring.service.IService;
import com.skillhelper.user.dto.ChangePasswordDto;
import com.skillhelper.user.dto.LoginDto;
import com.skillhelper.user.dto.RegisterDto;
import com.skillhelper.user.dto.ResetPasswordDto;
import com.skillhelper.user.dto.ResetPasswordVerifyDto;
import com.skillhelper.user.dto.SendVerifyCodeDto;
import com.skillhelper.user.dto.UpdateProfileDto;
import com.skillhelper.user.entity.TUser;
import com.skillhelper.user.vo.LoginVo;
import com.skillhelper.user.vo.PageVo;
import com.skillhelper.user.vo.SendVerifyCodeVo;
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

    /**
     * 修改当前登录用户的密码。
     *
     * 身份取自 token，必须校验原密码 —— 见 ChangePasswordDto 的类注释。
     * 新密码同样用 BCrypt 加盐哈希后落库，数据库里永远不出现明文。
     *
     * @param dto 原密码 + 新密码
     */
    void changePassword(ChangePasswordDto dto);

    /**
     * 个人资料维护（个人中心）：真实姓名 / 昵称 / 手机号 / 邮箱。
     *
     * 字段语义：null = 不修改，"" = 清空。详见 UpdateProfileDto。
     */
    void updateProfile(UpdateProfileDto dto);

    /**
     * 密码找回第一步：校验「账号 + 绑定的手机号/邮箱」+ 发往该联系方式的验证码，
     * 通过后下发一次性重置凭证（Redis，10 分钟有效）。
     *
     * @return 重置凭证，第二步用它来设置新密码
     */
    String verifyForget(ResetPasswordVerifyDto dto);

    /** 密码找回第二步：凭一次性重置凭证设置新密码 */
    void resetPassword(ResetPasswordDto dto);

    /**
     * 发送验证码（注册 / 找回密码共用）。
     *
     * 放在 TUserService 而不是让 Controller 直接调 VerifyCodeService，是因为
     * 「找回密码」场景必须先确认该联系方式确实属于这个账号 —— 那要查 t_user，
     * 属于本服务的职责。放在这里，Controller 只负责取参数和客户端 IP。
     *
     * @param ip 调用方 IP，用于单 IP 日发送量防刷
     */
    SendVerifyCodeVo sendVerifyCode(SendVerifyCodeDto dto, String ip);

    /** 查用户已绑定的角色id列表 */
    List<Long> getRoleIdsByUserId(Long userId);

    /** 覆盖式绑定用户角色（传空列表即清空该用户全部角色） */
    void bindRoles(Long userId, List<Long> roleIds);
}
