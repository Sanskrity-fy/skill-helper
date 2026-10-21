package com.skillhelper.user.service.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.skillhelper.common.auth.JwtUtil;
import com.skillhelper.common.auth.UserContext;
import com.skillhelper.common.exception.BizException;
import com.skillhelper.common.oss.OssUtil;
import com.skillhelper.common.result.ResultCode;
import com.skillhelper.user.auth.DbPermissionProvider;
import com.skillhelper.user.dto.LoginDto;
import com.skillhelper.user.dto.RegisterDto;
import com.skillhelper.user.entity.TUser;
import com.skillhelper.user.entity.TUserRole;
import com.skillhelper.user.mapper.TUserMapper;
import com.skillhelper.user.mapper.TUserRoleMapper;
import com.skillhelper.user.service.TUserService;
import com.skillhelper.user.vo.LoginVo;
import jakarta.annotation.Resource;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @create 2026-10-12 11:17
 * @project skill-helper
 * @fileName TUserServiceImpl.java
 */
@Service
public class TUserServiceImpl extends ServiceImpl<TUserMapper, TUser> implements TUserService {

    /** BCrypt 加密器，线程安全，可复用 */
    private static final BCryptPasswordEncoder PASSWORD_ENCODER = new BCryptPasswordEncoder();

    @Resource
    private TUserMapper userMapper;
    @Resource
    private OssUtil ossUtil;
    @Resource
    private TUserRoleMapper userRoleMapper;
    @Resource
    private JwtUtil jwtUtil;
    @Resource
    private DbPermissionProvider permissionProvider;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void register(RegisterDto dto) {

        // 1. Lambda 校验手机号是否已注册
        long phoneCount = this.lambdaQuery()
                .eq(TUser::getPhone, dto.getPhone())
                .count();
        if (phoneCount > 0) {
            throw new BizException(ResultCode.PHONE_REGISTERED);
        }

        // 2. Lambda 校验账号是否已存在
        boolean usernameExists = this.lambdaQuery()
                .eq(TUser::getUsername, dto.getUsername())
                .exists();
        if (usernameExists) {
            throw new BizException(ResultCode.USERNAME_EXISTS);
        }

        // 3. 组装实体
        TUser user = new TUser();
        user.setUsername(dto.getUsername());
        // BCrypt 加密后入库
        user.setPassword(PASSWORD_ENCODER.encode(dto.getPassword()));
        user.setPhone(dto.getPhone());
        user.setUserType(dto.getUserType() == null ? 1 : dto.getUserType());
        user.setStatus(1);
        user.setIsDeleted(0);
        user.setCreateTime(LocalDateTime.now());
        user.setUpdateTime(LocalDateTime.now());

        // 4. 保存
        this.save(user);
    }

    @Override
    public LoginVo login(LoginDto dto) {

        // 1. Lambda 按账号查询
        TUser user = this.lambdaQuery()
                .eq(TUser::getUsername, dto.getUsername())
                .one();

        if (user == null) {
            throw new BizException(ResultCode.LOGIN_ERROR);
        }

        // 2. BCrypt 密码校验
        if (!PASSWORD_ENCODER.matches(dto.getPassword(), user.getPassword())) {
            throw new BizException(ResultCode.LOGIN_ERROR);
        }

        // 3. 账户状态校验
        if (user.getStatus() == null || user.getStatus() != 1) {
            throw new BizException(ResultCode.ACCOUNT_DISABLED);
        }

        // 4. 签发 token，并附带角色/权限码供前端做按钮显隐
        //    （服务端鉴权不依赖前端返回值，前端藏按钮 ≠ 接口安全）
        LoginVo vo = new LoginVo();
        vo.setUserId(user.getId());
        vo.setUsername(user.getUsername());
        vo.setPhone(user.getPhone());
        vo.setAvatar(user.getAvatar());
        vo.setUserType(user.getUserType());
        vo.setToken(jwtUtil.createToken(user.getId(), user.getUsername()));
        vo.setRoles(new ArrayList<>(permissionProvider.getRoleCodes(user.getId())));
        vo.setPermissions(new ArrayList<>(permissionProvider.getPermissionCodes(user.getId())));
        return vo;
    }

    @Override
    public String uploadAvatar(MultipartFile file) {
        // 身份只能来自 token（网关注入 X-User-Id，AuthInterceptor 写入 UserContext）。
        // 不再接收 userId 参数：否则任何人猜到 id 就能覆盖他人头像。
        Long userId = UserContext.getUserId();
        if (userId == null) {
            // 用 IDENTITY_MISSING 而非 UNAUTHORIZED：这样排查时能一眼区分
            // 「绕过网关没带身份」和「token 过期」，两者处理动作完全不同。
            throw new BizException(ResultCode.IDENTITY_MISSING);
        }

        //1. 查询用户
        TUser user = userMapper.selectById(userId);
        if(user == null){
            throw new BizException(ResultCode.USER_NOT_FOUND);
        }
        //2. 如果用户之前有头像，删除OSS旧文件
        String oldAvatar = user.getAvatar();
        if(oldAvatar != null && !oldAvatar.isEmpty()){
            ossUtil.deleteFile(oldAvatar);
        }
        //3. 上传新头像到OSS拿到url（OssUtil 已上提到 skill-common，目录用 avatar）
        String avatarUrl = ossUtil.upload(file, "avatar");
        //4. 更新数据库avatar字段
        user.setAvatar(avatarUrl);
        // 必须显式写 now()：updateById 是「全字段覆盖」，会把上面 selectById 查出来的
        // 旧 updateTime 原样拼进 SET，显式赋值优先于建表时的 ON UPDATE CURRENT_TIMESTAMP，
        // 结果就是换头像后 update_time 一直停在旧值（排查时很容易误判成「没更新成功」）。
        user.setUpdateTime(LocalDateTime.now());
        userMapper.updateById(user);
        return avatarUrl;
    }

    @Override
    public List<Long> getRoleIdsByUserId(Long userId) {
        return userRoleMapper.selectList(
                        Wrappers.<TUserRole>lambdaQuery()
                                .eq(TUserRole::getUserId, userId)
                                // TUserRole 没有 @TableLogic，逻辑删除必须手动过滤
                                .eq(TUserRole::getIsDeleted, 0))
                .stream()
                .map(TUserRole::getRoleId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void bindRoles(Long userId, List<Long> roleIds) {
        // 覆盖式绑定：先物理删除该用户的角色关联再重建。
        // 关联表用物理删除，避免与软删状态、唯一约束相互纠缠。
        userRoleMapper.delete(
                Wrappers.<TUserRole>lambdaQuery().eq(TUserRole::getUserId, userId));

        if (roleIds != null) {
            for (Long roleId : roleIds.stream().filter(Objects::nonNull).distinct().toList()) {
                TUserRole userRole = new TUserRole();
                userRole.setUserId(userId);
                userRole.setRoleId(roleId);
                userRole.setIsDeleted(0);
                userRole.setCreateTime(LocalDateTime.now());
                userRoleMapper.insert(userRole);
            }
        }

        // 角色变了必须清权限缓存，否则最长 10 分钟内仍按旧角色放行
        permissionProvider.evictUser(userId);
    }
}
