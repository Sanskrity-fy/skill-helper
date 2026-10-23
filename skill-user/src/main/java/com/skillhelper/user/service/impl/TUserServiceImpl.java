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
import com.skillhelper.user.entity.TRole;
import com.skillhelper.user.entity.TUser;
import com.skillhelper.user.entity.TUserRole;
import com.skillhelper.user.mapper.TRoleMapper;
import com.skillhelper.user.mapper.TUserMapper;
import com.skillhelper.user.mapper.TUserRoleMapper;
import com.skillhelper.user.service.TUserService;
import com.skillhelper.user.vo.LoginVo;
import com.skillhelper.user.vo.PageVo;
import com.skillhelper.user.vo.TRoleVo;
import com.skillhelper.user.vo.TUserAdminVo;
import jakarta.annotation.Resource;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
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

    /**
     * 自助注册允许的角色码白名单。
     *
     * 为什么不直接「查 t_role 全表让前端挑」：那样等于把 admin 也摆到注册页上，
     * 只要请求体能自己编 roleId 就能注册出管理员。白名单写在服务端，前端拿不到也不能越权。
     */
    private static final List<String> SELF_REGISTER_ROLE_CODES = List.of("customer", "provider");

    /** 管理端列表单页上限：防止一次 pageSize=100000 把全表拖出来 */
    private static final long MAX_PAGE_SIZE = 100L;

    @Resource
    private TUserMapper userMapper;
    @Resource
    private OssUtil ossUtil;
    @Resource
    private TUserRoleMapper userRoleMapper;
    @Resource
    private TRoleMapper roleMapper;
    @Resource
    private JwtUtil jwtUtil;
    @Resource
    private DbPermissionProvider permissionProvider;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void register(RegisterDto dto) {
        // 自助注册：角色限定在 customer / provider
        doRegister(dto, true);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void createUserByAdmin(RegisterDto dto) {
        // 管理端新增：调用方已过 user:manage，不再限制角色码
        doRegister(dto, false);
    }

    /**
     * 注册/新增用户的公共流程。
     *
     * 关键变化：不再写 t_user.user_type，而是把选中的角色写进 t_user_role，
     * 这样登录返回的 roles 立刻就有值，seller 相关的 skill-service 接口也才调得通
     * （TSkillInfoServiceImpl#requireProvider 认的就是 provider 角色码）。
     */
    private void doRegister(RegisterDto dto, boolean restrictToSelfRegisterRoles) {
        if (dto == null || dto.getRoleId() == null) {
            throw new BizException(ResultCode.PARAM_ERROR.getCode(), "请选择角色");
        }

        // 1. 角色必须存在且未被逻辑删除
        TRole role = roleMapper.selectById(dto.getRoleId());
        if (role == null) {
            throw new BizException(ResultCode.PARAM_ERROR.getCode(), "所选角色不存在或已删除");
        }
        if (restrictToSelfRegisterRoles && !SELF_REGISTER_ROLE_CODES.contains(role.getRoleCode())) {
            throw new BizException(ResultCode.PARAM_ERROR.getCode(),
                    "自助注册只能选择客户或卖家角色，管理员请由管理端分配");
        }

        // 2. Lambda 校验手机号是否已注册
        long phoneCount = this.lambdaQuery()
                .eq(TUser::getPhone, dto.getPhone())
                .count();
        if (phoneCount > 0) {
            throw new BizException(ResultCode.PHONE_REGISTERED);
        }

        // 3. Lambda 校验账号是否已存在
        boolean usernameExists = this.lambdaQuery()
                .eq(TUser::getUsername, dto.getUsername())
                .exists();
        if (usernameExists) {
            throw new BizException(ResultCode.USERNAME_EXISTS);
        }

        // 4. 组装实体
        TUser user = new TUser();
        user.setUsername(dto.getUsername());
        // BCrypt 加密后入库
        user.setPassword(PASSWORD_ENCODER.encode(dto.getPassword()));
        user.setPhone(dto.getPhone());
        user.setStatus(1);
        user.setIsDeleted(0);
        user.setCreateTime(LocalDateTime.now());
        user.setUpdateTime(LocalDateTime.now());

        // 保存用户
        this.save(user);

        //  绑定角色：主键回填后才能拿到
        TUserRole userRole = new TUserRole();
        userRole.setUserId(user.getId());
        userRole.setRoleId(role.getId());
        userRole.setIsDeleted(0);
        userRole.setCreateTime(LocalDateTime.now());
        userRoleMapper.insert(userRole);

        // 新用户理论上没有缓存，这里显式清一次
        permissionProvider.evictUser(user.getId());
    }

    @Override
    public List<TRoleVo> listRegisterableRoles() {
        // 查库而不是前端写死：角色名称/描述改了不用发版。
        // 只查白名单里的两个角色码，admin 不可能出现在返回里。
        return roleMapper.selectByRoleCodes(SELF_REGISTER_ROLE_CODES);
    }

    @Override
    public PageVo<TUserAdminVo> getUserPage(Long pageNum, Long pageSize, String phone, Long roleId) {
        long num = (pageNum == null || pageNum < 1) ? 1L : pageNum;
        long size = (pageSize == null || pageSize < 1) ? 10L : Math.min(pageSize, MAX_PAGE_SIZE);
        long offset = (num - 1) * size;
        String phoneKw = (phone == null || phone.isBlank()) ? null : phone.trim();

        PageVo<TUserAdminVo> pageVo = new PageVo<>();
        List<TUserAdminVo> records = userMapper.selectUserPage(phoneKw, roleId, offset, size);
        if (records == null) {
            records = List.of();
        }
        // GROUP_CONCAT 出来的是 "customer,provider" 这种串，这里拆成列表给前端直接用
        records.forEach(vo -> {
            vo.setRoles(splitToStrings(vo.getRoleCodesRaw()));
            vo.setRoleIds(splitToLongs(vo.getRoleIdsRaw()));
        });

        pageVo.setRecords(records);
        pageVo.setTotal(userMapper.selectUserTotal(phoneKw, roleId));
        pageVo.setPageNum(num);
        pageVo.setPageSize(size);
        return pageVo;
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
        //（服务端鉴权不依赖前端返回值，前端藏按钮 ≠ 接口安全）
        LoginVo vo = new LoginVo();
        vo.setUserId(user.getId());
        vo.setUsername(user.getUsername());
        vo.setPhone(user.getPhone());
        vo.setAvatar(user.getAvatar());
        vo.setToken(jwtUtil.createToken(user.getId(), user.getUsername()));
        vo.setRoles(new ArrayList<>(permissionProvider.getRoleCodes(user.getId())));
        vo.setRoleIds(getRoleIdsByUserId(user.getId()));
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

    // ------------------------------------------------------------------
    // GROUP_CONCAT 结果拆分
    // ------------------------------------------------------------------

    private static List<String> splitToStrings(String raw) {
        if (raw == null || raw.isBlank()) {
            return List.of();
        }
        return Arrays.stream(raw.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .distinct()
                .toList();
    }

    private static List<Long> splitToLongs(String raw) {
        if (raw == null || raw.isBlank()) {
            return List.of();
        }
        List<Long> ids = new ArrayList<>();
        for (String part : raw.split(",")) {
            String trimmed = part.trim();
            if (trimmed.isEmpty()) {
                continue;
            }
            try {
                ids.add(Long.valueOf(trimmed));
            } catch (NumberFormatException ignored) {
                // GROUP_CONCAT 理论上不会出现非数字，真出现了也不能让整个列表接口 500
            }
        }
        return ids.stream().distinct().toList();
    }
}
