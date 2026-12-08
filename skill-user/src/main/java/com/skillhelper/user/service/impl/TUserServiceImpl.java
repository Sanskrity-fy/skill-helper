package com.skillhelper.user.service.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.skillhelper.common.auth.JwtUtil;
import com.skillhelper.common.auth.UserContext;
import com.skillhelper.common.exception.BizException;
import com.skillhelper.common.oss.OssUtil;
import com.skillhelper.common.result.ResultCode;
import com.skillhelper.user.auth.DbPermissionProvider;
import com.skillhelper.user.dto.ChangePasswordDto;
import com.skillhelper.user.dto.LoginDto;
import com.skillhelper.user.dto.RegisterDto;
import com.skillhelper.user.dto.ResetPasswordDto;
import com.skillhelper.user.dto.ResetPasswordVerifyDto;
import com.skillhelper.user.dto.SendVerifyCodeDto;
import com.skillhelper.user.dto.UpdateProfileDto;
import com.skillhelper.user.enums.ContactChannel;
import com.skillhelper.user.enums.VerifyScene;
import com.skillhelper.user.service.CaptchaService;
import com.skillhelper.user.service.VerifyCodeService;
import com.skillhelper.user.utils.NicknameGenerator;
import com.skillhelper.user.entity.TRole;
import com.skillhelper.user.entity.TUser;
import com.skillhelper.user.entity.TUserRole;
import com.skillhelper.user.mapper.TRoleMapper;
import com.skillhelper.user.mapper.TUserMapper;
import com.skillhelper.user.mapper.TUserRoleMapper;
import com.skillhelper.user.service.TUserService;
import com.skillhelper.user.vo.LoginVo;
import com.skillhelper.user.vo.PageVo;
import com.skillhelper.user.vo.SendVerifyCodeVo;
import com.skillhelper.user.vo.TRoleVo;
import com.skillhelper.user.vo.TUserAdminVo;
import jakarta.annotation.Resource;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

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
    @Resource
    private CaptchaService captchaService;
    /**
     * 手机号 / 邮箱验证码。
     *
     * 用 @Resource 直接注入而不是 ObjectProvider：它是本服务内的普通 Bean，
     * 不依赖任何外部资源，不存在「拿不到 bean」的情况。
     * （真正的外部依赖 Redis 在 VerifyCodeServiceImpl 内部用同样的思路自己判断。）
     */
    @Resource
    private VerifyCodeService verifyCodeService;

    /**
     * Redis 用 ObjectProvider 注入，与 DbPermissionProvider / CaptchaServiceImpl 保持一致：
     * 拿不到 bean 时不启动失败，而是在用到的地方显式判断并给出可读的报错。
     *
     * 这里必须用 @Autowired 而不是 @Resource：ObjectProvider 是 Spring 的可解析依赖类型，
     * @Resource 的「先按名字找」语义在这里没有意义。
     */
    @Autowired
    private ObjectProvider<StringRedisTemplate> redisProvider;

    /** 密码找回凭证的 Redis key 前缀（独立命名空间，方便单独清理） */
    private static final String KEY_PWD_RESET = "pwdreset:";

    /** 重置凭证有效期 10 分钟：够走完「填新密码」这一步，又不给凭证太长的可复用窗口 */
    private static final Duration PWD_RESET_TTL = Duration.ofMinutes(10);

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

        // 2. 联系方式：手机号 / 邮箱至少填一个
        String phone = normalize(dto.getPhone());
        String email = normalize(dto.getEmail());
        if (phone == null && email == null) {
            throw new BizException(ResultCode.CONTACT_REQUIRED);
        }

        // 3. 手机号唯一（非空才校验：唯一索引对 NULL 不生效，多个用户都可以不填手机号）
        if (phone != null) {
            long phoneCount = this.lambdaQuery()
                    .eq(TUser::getPhone, phone)
                    .count();
            if (phoneCount > 0) {
                throw new BizException(ResultCode.PHONE_REGISTERED);
            }
        }

        // 4. 邮箱唯一
        if (email != null) {
            boolean emailExists = this.lambdaQuery()
                    .eq(TUser::getEmail, email)
                    .exists();
            if (emailExists) {
                throw new BizException(ResultCode.EMAIL_REGISTERED);
            }
        }

        // 5. Lambda 校验账号是否已存在
        boolean usernameExists = this.lambdaQuery()
                .eq(TUser::getUsername, dto.getUsername())
                .exists();
        if (usernameExists) {
            throw new BizException(ResultCode.USERNAME_EXISTS);
        }

        /*
         * 5.5 验证码校验（只对自助注册生效）。
         */
        if (restrictToSelfRegisterRoles) {
            checkVerifyCodes(phone, email, dto.getPhoneCode(), dto.getEmailCode());
        }
        // 6. 组装实体
        TUser user = new TUser();
        user.setUsername(dto.getUsername());
        /*
         * 默认昵称：注册时自动分配，规则见 NicknameGenerator
         * （形容词 + 的 + 意象名词 + 3 位随机数，如「靠谱的鲸鱼527」）。
         *
         * 为什么要自动分配而不是留空等用户填：
         *   昵称会出现在站内咨询、评价列表、技能卡片上。留空时那些地方只能退回显示
         *   username，而很多人的账号是一串邮箱或纯数字 —— 聊天气泡旁边出现
         *   「2534604584@qq.com：你好」既不礼貌也不好认。
         *
         * 去重靠「生成时查一次库」而不是数据库唯一索引：
         *   昵称允许用户在「编辑资料」里自行修改，一旦有唯一索引，
         *   改昵称撞名就会收到「数据已存在」这种莫名其妙的报错。
         *   昵称不承担身份识别职责（身份靠 id / username），允许重名是可接受的。
         *
         * 管理端新增用户走的是同一个方法，所以也会自动分配 —— 否则新员工
         * 第一次登录看到的就是一片空白。
         */
        user.setNickname(NicknameGenerator.generate(
                candidate -> this.lambdaQuery().eq(TUser::getNickname, candidate).exists()));
        // BCrypt 加密后入库
        user.setPassword(PASSWORD_ENCODER.encode(dto.getPassword()));
        user.setPhone(phone);
        user.setEmail(email);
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

        // 0. 图形验证码（任务书要求「登录附图形验证码校验」）
        //    校验放在 login 的第一行，而不是 Controller：将来新增手机号登录、
        //    扫码登录等入口时，只要走 login() 就绕不过这道校验。
        captchaService.verifyAndConsume(dto.getCaptchaId(), dto.getCaptchaCode());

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
        vo.setNickname(user.getNickname());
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
    @Transactional(rollbackFor = Exception.class)
    public void changePassword(ChangePasswordDto dto) {
        // 身份只认 token：接口不接收 userId，客户端无法指定改谁的密码
        Long userId = UserContext.getUserId();
        if (userId == null) {
            throw new BizException(ResultCode.IDENTITY_MISSING);
        }

        TUser user = userMapper.selectById(userId);
        if (user == null || (user.getIsDeleted() != null && user.getIsDeleted() == 1)) {
            throw new BizException(ResultCode.USER_NOT_FOUND);
        }

        // 1. 原密码必须对得上 —— 这是防「token 泄漏后被改密码」的关键一步
        if (!PASSWORD_ENCODER.matches(dto.getOldPassword(), user.getPassword())) {
            throw new BizException(ResultCode.PARAM_ERROR.getCode(), "原密码不正确");
        }

        // 2. 新旧密码不能相同。
        //    看起来是废话，但不拦的话用户会得到一个「改了但感觉没改」的结果：
        //    服务端重新 BCrypt 编码后哈希变了，可用户下次登录还是用同一个密码。
        if (dto.getOldPassword().equals(dto.getNewPassword())) {
            throw new BizException(ResultCode.PARAM_ERROR.getCode(), "新密码不能与原密码相同");
        }

        user.setPassword(PASSWORD_ENCODER.encode(dto.getNewPassword()));
        // 与 uploadAvatar 同理：updateById 是全字段覆盖，不显式写 updateTime 会沿用旧值
        user.setUpdateTime(LocalDateTime.now());
        userMapper.updateById(user);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateProfile(UpdateProfileDto dto) {
        Long userId = UserContext.getUserId();
        if (userId == null) {
            throw new BizException(ResultCode.IDENTITY_MISSING);
        }
        TUser user = userMapper.selectById(userId);
        if (user == null || (user.getIsDeleted() != null && user.getIsDeleted() == 1)) {
            throw new BizException(ResultCode.USER_NOT_FOUND);
        }

        // 先把「最终值」算出来再统一校验，避免边改边判导致状态不一致
        String phone = dto.getPhone() == null ? user.getPhone() : normalize(dto.getPhone());
        String email = dto.getEmail() == null ? user.getEmail() : normalize(dto.getEmail());
        String realName = dto.getRealName() == null ? user.getRealName() : normalize(dto.getRealName());
        String nickname = dto.getNickname() == null ? user.getNickname() : normalize(dto.getNickname());

        // 手机号 / 邮箱全局唯一（排除自己）
        if (dto.getPhone() != null && phone != null) {
            boolean taken = this.lambdaQuery()
                    .eq(TUser::getPhone, phone)
                    .ne(TUser::getId, userId)
                    .exists();
            if (taken) {
                throw new BizException(ResultCode.PHONE_REGISTERED);
            }
        }
        if (dto.getEmail() != null && email != null) {
            boolean taken = this.lambdaQuery()
                    .eq(TUser::getEmail, email)
                    .ne(TUser::getId, userId)
                    .exists();
            if (taken) {
                throw new BizException(ResultCode.EMAIL_REGISTERED);
            }
        }

        // 兜底：手机号和邮箱不能同时为空 —— 那样这个账号再也无法通过「找回密码」自救
        if (phone == null && email == null) {
            throw new BizException(ResultCode.CONTACT_REQUIRED.getCode(),
                    "手机号和邮箱不能同时为空，否则账号将无法找回密码");
        }

        /*
         * 用 LambdaUpdateWrapper 显式 set，而不是改实体再 updateById()。
         *
         * 原因：MyBatis-Plus 的 updateById 默认只更新非 null 字段
         * （字段策略 NOT_NULL），把 phone 设成 null 再 updateById 是**不会清空**的 ——
         * 表现就是「点了清空手机号，保存后还在」。显式 set 才能写出 SET phone = null。
         */
        var update = Wrappers.<TUser>lambdaUpdate()
                .eq(TUser::getId, userId)
                .set(TUser::getPhone, phone)
                .set(TUser::getEmail, email)
                .set(TUser::getRealName, realName)
                .set(TUser::getNickname, nickname)
                .set(TUser::getUpdateTime, LocalDateTime.now());
        userMapper.update(null, update);
    }

    @Override
    public String verifyForget(ResetPasswordVerifyDto dto) {
        StringRedisTemplate redis = redisProvider.getIfAvailable();
        if (redis == null) {
            // 验证码与重置凭证都落在 Redis，没有 Redis 这条链路无法保证「一次性」，
            // 宁可明确报不可用，也不能退化成「不校验」。
            throw new BizException(ResultCode.FAIL.getCode(), "密码找回暂不可用，请稍后重试");
        }

        TUser user = this.lambdaQuery()
                .eq(TUser::getUsername, dto.getUsername().trim())
                .one();

        String contact = normalize(dto.getContact());
        boolean matched = user != null && contact != null
                && (contact.equalsIgnoreCase(nullToEmpty(user.getPhone()))
                || contact.equalsIgnoreCase(nullToEmpty(user.getEmail())));

        /*
         * 统一文案：不区分「账号不存在」和「联系方式不匹配」。
         * 分开写等于告诉攻击者「这个账号是存在的，只是手机号猜错了」，
         * 账号探测就从这儿开始了。
         */
        if (!matched) {
            throw new BizException(ResultCode.PARAM_ERROR.getCode(), "账号与手机号/邮箱不匹配");
        }

        /*
         * 校验发往该联系方式的验证码。
         *
         * 通道按「contact 长得像邮箱还是手机号」判断：库里 phone / email 是两列，
         * contact 命中哪一列决定了它自己是哪个通道，从而去对应的场景 key 里找码。
         * 这里不能简单地「哪个匹配就用哪个」—— 必须用 contact 本身匹配到的那一列。
         */
        ContactChannel channel = contact.indexOf('@') > 0
                ? ContactChannel.EMAIL : ContactChannel.PHONE;
        verifyCodeService.verifyAndConsume(VerifyScene.RESET_PWD, channel, contact, dto.getVerifyCode());

        String token = UUID.randomUUID().toString().replace("-", "");
        redis.opsForValue().set(KEY_PWD_RESET + token, String.valueOf(user.getId()), PWD_RESET_TTL);
        return token;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void resetPassword(ResetPasswordDto dto) {
        StringRedisTemplate redis = redisProvider.getIfAvailable();
        if (redis == null) {
            throw new BizException(ResultCode.FAIL.getCode(), "密码找回暂不可用，请稍后重试");
        }

        String key = KEY_PWD_RESET + dto.getResetToken().trim();
        String userIdStr = redis.opsForValue().get(key);
        if (userIdStr == null) {
            throw new BizException(ResultCode.RESET_TOKEN_INVALID);
        }
        // 一次性消费：先删再改。并发下即使两个请求同时进来，也只有一个能取到 userId
        redis.delete(key);

        TUser user = userMapper.selectById(Long.valueOf(userIdStr));
        if (user == null) {
            throw new BizException(ResultCode.USER_NOT_FOUND);
        }
        if (PASSWORD_ENCODER.matches(dto.getNewPassword(), user.getPassword())) {
            throw new BizException(ResultCode.PARAM_ERROR.getCode(), "新密码不能与原密码相同");
        }

        user.setPassword(PASSWORD_ENCODER.encode(dto.getNewPassword()));
        user.setUpdateTime(LocalDateTime.now());
        userMapper.updateById(user);
    }

    /* ==================================================================
     * 发送验证码
     * ================================================================== */

    @Override
    public SendVerifyCodeVo sendVerifyCode(SendVerifyCodeDto dto, String ip) {
        VerifyScene scene = parseScene(dto.getScene());
        ContactChannel channel = ContactChannel.parse(dto.getChannel());
        if (channel == null) {
            throw new BizException(ResultCode.VERIFY_PARAM_ERROR.getCode(), "不支持的接收方式");
        }

        String target = normalize(dto.getTarget());
        if (target == null) {
            throw new BizException(ResultCode.VERIFY_PARAM_ERROR.getCode(),
                    "请填写接收验证码的" + channel.getDesc());
        }

        /*
         * 找回密码场景必须先确认「这个联系方式属于这个账号」。
         *
         * 不做这层校验的话，本接口就是一个「给任意邮箱/手机号发验证码」的发射器：
         * 攻击者可以拿它去轰炸别人。虽然单 IP 日上限能兜住大部分滥用，
         * 但「只能给自己账号绑定的联系方式发码」是更干净的约束。
         *
         * 注意这里返回的是【明确的不匹配提示】而不是统一的「已发送」。
         * 行业惯例（如微信、淘宝）会返回统一文案以防账号枚举；本项目选择明确提示，
         * 因为：a) 单 IP 每日 30 条的硬上限已经把枚举成本抬得很高；
         *      b) 毕设答辩时演示「账号填错了」的场景，含糊的成功提示反而更像 bug。
         * 这个取舍在论文里要写清楚，不能既享受明确提示又说自己防住了枚举。
         */
        if (scene == VerifyScene.RESET_PWD) {
            String username = normalize(dto.getUsername());
            if (username == null) {
                throw new BizException(ResultCode.VERIFY_PARAM_ERROR.getCode(), "找回密码请先填写账号");
            }
            TUser user = this.lambdaQuery().eq(TUser::getUsername, username).one();
            boolean owned = user != null && (channel == ContactChannel.EMAIL
                    ? target.equalsIgnoreCase(nullToEmpty(user.getEmail()))
                    : target.equals(nullToEmpty(user.getPhone())));
            if (!owned) {
                throw new BizException(ResultCode.PARAM_ERROR.getCode(), "账号与手机号/邮箱不匹配");
            }
        }

        return verifyCodeService.send(scene, channel, target, ip);
    }

    /**
     * 场景字符串解析。
     *
     * 用前缀匹配而不是精确相等：前端传 register / REGISTER / reset / RESET_PWD
     * 都能认出来。这样前端写法变了也不会突然报「不支持的场景」这种低级错误。
     */
    private static VerifyScene parseScene(String value) {
        String scene = normalize(value);
        if (scene == null) {
            throw new BizException(ResultCode.VERIFY_PARAM_ERROR.getCode(), "请指定验证码用途");
        }
        String lower = scene.toLowerCase();
        if (lower.startsWith("reg")) {
            return VerifyScene.REGISTER;
        }
        if (lower.startsWith("res")) {
            return VerifyScene.RESET_PWD;
        }
        throw new BizException(ResultCode.VERIFY_PARAM_ERROR.getCode(), "不支持的验证码用途：" + scene);
    }

    /* ==================================================================
     * 小工具
     * ================================================================== */

    /** 去空白；空串统一成 null，避免数据库里出现 '' 和 null 两种「没填」 */
    private static String normalize(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }

    /**
     * 校验注册时提交的验证码。
     *
     * 规则（与 RegisterDto 的注释一致）：手机号优先。
     *   填了手机号 → 只校验手机号那个码，emailCode 即使填了也忽略；
     *   只有邮箱   → 校验邮箱那个码。
     */
    private void checkVerifyCodes(String phone, String email, String phoneCode, String emailCode) {
        if (phone != null) {
            if (phoneCode == null || phoneCode.isBlank()) {
                throw new BizException(ResultCode.VERIFY_CODE_ERROR.getCode(), "请填写手机号验证码");
            }
            verifyCodeService.verifyAndConsume(VerifyScene.REGISTER, ContactChannel.PHONE, phone, phoneCode);
            return;
        }
        if (emailCode == null || emailCode.isBlank()) {
            throw new BizException(ResultCode.VERIFY_CODE_ERROR.getCode(), "请填写邮箱验证码");
        }
        verifyCodeService.verifyAndConsume(VerifyScene.REGISTER, ContactChannel.EMAIL, email, emailCode);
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
