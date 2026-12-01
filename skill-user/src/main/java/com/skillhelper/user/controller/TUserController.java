package com.skillhelper.user.controller;

import com.skillhelper.common.auth.RequiresPermission;
import com.skillhelper.common.auth.UserContext;
import com.skillhelper.common.exception.BizException;
import com.skillhelper.common.result.Result;
import com.skillhelper.common.result.ResultCode;
import com.skillhelper.common.utils.ResultUtil;
import com.skillhelper.user.dto.ChangePasswordDto;
import com.skillhelper.user.dto.LoginDto;
import com.skillhelper.user.dto.RegisterDto;
import com.skillhelper.user.dto.ResetPasswordDto;
import com.skillhelper.user.dto.ResetPasswordVerifyDto;
import com.skillhelper.user.dto.SendVerifyCodeDto;
import com.skillhelper.user.dto.UpdateProfileDto;
import com.skillhelper.user.entity.TUser;
import com.skillhelper.user.service.CaptchaService;
import com.skillhelper.user.service.TUserService;
import com.skillhelper.user.vo.CaptchaVo;
import com.skillhelper.user.vo.LoginVo;
import com.skillhelper.user.vo.PageVo;
import com.skillhelper.user.vo.SendVerifyCodeVo;
import com.skillhelper.user.vo.TRoleVo;
import com.skillhelper.user.vo.TUserAdminVo;
import jakarta.servlet.http.HttpServletRequest;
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

    @Autowired
    private CaptchaService captchaService;

    /**
     * 图形验证码（公开，网关白名单放行）。
     *
     * Postman: GET /user/captcha
     * 返回 { captchaId, image(data:image/png;base64,...), expireSeconds }
     *
     * 登录页拿到后把 image 塞进 &lt;img :src&gt;，把 captchaId 和用户输入一起提交。
     * 一次验证码只能用一次（校验即删），前端在校验失败后必须重新拉一张。
     */
    @GetMapping("/captcha")
    public Result<CaptchaVo> captcha() {
        return ResultUtil.success(captchaService.generate());
    }

    /** 注册（公开） */
    @PostMapping("/register")
    public Result<Void> register(@RequestBody @Valid RegisterDto dto) {
        userService.register(dto);
        return ResultUtil.success();
    }

    /**
     * 发送验证码（公开，网关白名单放行）。
     *
     * Postman: POST /user/verify-code
     * 请求体：{ scene: "register"|"reset", channel: "phone"|"email",
     *          target: "手机号或邮箱", username: "找回密码时必填" }
     * 返回：{ channel, targetMasked, cooldownSeconds, expireSeconds, notice, debugCode? }
     *
     * 三个防刷手段（都由 VerifyCodeService 统一实现，调用方不用关心）：
     *   1. 同一目标 60 秒冷却；
     *   2. 同一目标每天最多 10 条；
     *   3. 同一 IP 每天最多 30 条 —— 这是防止「换着目标批量发」的主要手段。
     */
    @PostMapping("/verify-code")
    public Result<SendVerifyCodeVo> sendVerifyCode(@RequestBody @Valid SendVerifyCodeDto dto,
                                                   HttpServletRequest request) {
        return ResultUtil.success(userService.sendVerifyCode(dto, clientIp(request)));
    }

    /** 登录（公开）：返回 token + 用户信息 + 角色/权限码 */
    @PostMapping("/login")
    public Result<LoginVo> login(@RequestBody @Valid LoginDto dto) {
        return ResultUtil.success(userService.login(dto));
    }

    /**
     * 注册页的角色选项（公开，网关注册了 /user/roles/options 白名单）。
     *
     * 只返回 customer(客户) / provider(卖家)：注册是未登录场景，
     * 把 admin 也列出来等于告诉所有人"注册成管理员只要改个 roleId"。
     * 服务端在 register 里还会再按同一份白名单校验一次，前端改参数也没用。
     */
    @GetMapping("/roles/options")
    public Result<List<TRoleVo>> registerRoleOptions() {
        return ResultUtil.success(userService.listRegisterableRoles());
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

    /**
     * 修改当前登录用户的密码（需登录，不需要额外权限）。
     *
     * Postman: PUT /user/me/password
     *          Headers: Authorization: Bearer xxx
     *          Body: { "oldPassword": "旧密码", "newPassword": "新密码" }
     *
     * 路径写成 /me/password 而不是 /{id}/password：
     * 身份一律取自 token，客户端连「改谁」都表达不出来，从结构上就没有越权入口。
     *
     * 【为什么必须校验原密码】
     *   token 泄漏、或者用户忘了在公共电脑上退出登录时，
     *   只要 token 还有效就能凭它改掉密码，把真正的机主锁在门外。
     *   要求原密码等于多加一道「你知道当前密码」的证明。
     */
    @PutMapping("/me/password")
    public Result<Void> changePassword(@RequestBody @Valid ChangePasswordDto dto) {
        userService.changePassword(dto);
        return ResultUtil.success();
    }

    /**
     * 个人资料维护（需登录，不需要额外权限）。
     *
     * Postman: PUT /user/me
     *          Headers: Authorization: Bearer xxx
     *          Body: { "nickname": "小明", "realName": "张三", "phone": "", "email": "a@b.com" }
     *
     * 字段语义：不传（null）= 不修改；传 ""（空串）= 清空。
     * 手机号/邮箱会做全局唯一校验；两个都清空会被拒绝（否则账号再也无法找回密码）。
     */
    @PutMapping("/me")
    public Result<Void> updateProfile(@RequestBody @Valid UpdateProfileDto dto) {
        userService.updateProfile(dto);
        return ResultUtil.success();
    }

    /* ==================== 密码找回（公开接口） ==================== */

    /**
     * 密码找回第一步：校验「账号 + 绑定的手机号/邮箱」+ 图形验证码。
     *
     * Postman: POST /user/password/forget/verify
     *          Body: { username, contact, captchaId, captchaCode }
     * 成功返回一次性重置凭证（Redis 存 10 分钟）。
     *
     * 注意：本项目没有短信通道资质（需企业实名），所以这里用
     * 「用户自己输入绑定的手机号/邮箱」代替真实短信验证码。
     * 生产环境应改为「向绑定手机号发送一次性验证码」。
     */
    @PostMapping("/password/forget/verify")
    public Result<String> verifyForget(@RequestBody @Valid ResetPasswordVerifyDto dto) {
        return ResultUtil.success(userService.verifyForget(dto));
    }

    /**
     * 密码找回第二步：凭一次性凭证设置新密码。
     *
     * Postman: POST /user/password/forget/reset
     *          Body: { resetToken, newPassword }
     *
     * 这里不接收 username —— 改谁的密码完全由 resetToken 决定，
     * 少一个可以被写错、被绕过的字段。
     */
    @PostMapping("/password/forget/reset")
    public Result<Void> resetPassword(@RequestBody @Valid ResetPasswordDto dto) {
        userService.resetPassword(dto);
        return ResultUtil.success();
    }

    /** 新增用户（管理端）：与自助注册共用一套校验，但允许绑任意角色（含管理员） */
    @PostMapping
    @RequiresPermission("user:manage")
    public Result<Void> add(@RequestBody @Valid RegisterDto dto) {
        userService.createUserByAdmin(dto);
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
     * 分页查询用户（管理端）。
     * 未加权限前这个接口会泄露全部用户手机号，务必保持 user:manage。
     *
     * 返回 PageVo<TUserAdminVo>：去掉 userType 之后，列表必须带上角色，
     * 否则管理员看不出谁是客户、谁是卖家；角色由 SQL 的 GROUP_CONCAT 一次带出，不会 N+1。
     *
     * 原来是 GET /user/list 直接返回整个 List，用户一多就变成全表拉取，现已改为分页
     * （/user/page），与 /role/page、/service/skill/page 的命名和参数保持一致。
     *
     * @param pageNum  页码
     * @param pageSize 每页条数（服务端上限 100）
     * @param phone    手机号模糊匹配，可空
     * @param roleId   只看绑定了某个角色的用户（角色下拉来自 /role/page），可空
     */
    @GetMapping("/page")
    @RequiresPermission("user:manage")
    public Result<PageVo<TUserAdminVo>> page(@RequestParam("pageNum") Long pageNum,
                                             @RequestParam("pageSize") Long pageSize,
                                             @RequestParam(value="phone",required = false) String phone,
                                             @RequestParam(value="roleId",required = false) Long roleId) {
        return ResultUtil.success(userService.getUserPage(pageNum, pageSize, phone, roleId));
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

    /**
     * 取真实客户端 IP（用于验证码的单 IP 每日上限）。
     *
     * 为什么不直接用 request.getRemoteAddr()：
     *   本服务只监听 127.0.0.1，所有请求都来自同机的 skill-gateway，
     *   直接取 remoteAddr 会得到 127.0.0.1 —— 于是「单 IP 每天 30 条」
     *   就变成了「全站每天 30 条」，第 31 个人再点获取验证码就报上限。
     *   网关默认会带上 X-Forwarded-For，这里优先用它。
     *
     * 为什么不改 server.forward-headers-strategy 让容器自动处理：
     *   那会全局改变本服务的转发头行为（影响重定向、scheme 判断等），
     *   为一个小小的限流引入全局副作用不值得。这里只读自己需要的那一个头。
     *
     * 注意 X-Forwarded-For 可以被客户端伪造，所以这个值只用来做「宽松的配额限制」，
     * 不能用于任何安全判定。真正的防刷靠「单目标冷却 + 单目标日上限」，
     * 那一层与 IP 无关，伪造不了。
     */
    private static String clientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            // 形如 "真实客户端, 代理1, 代理2"，第一段才是最初发起请求的一方
            int comma = forwarded.indexOf(',');
            String first = comma > 0 ? forwarded.substring(0, comma) : forwarded;
            if (!first.isBlank()) {
                return first.trim();
            }
        }
        String realIp = request.getHeader("X-Real-IP");
        if (realIp != null && !realIp.isBlank()) {
            return realIp.trim();
        }
        return request.getRemoteAddr();
    }
}
