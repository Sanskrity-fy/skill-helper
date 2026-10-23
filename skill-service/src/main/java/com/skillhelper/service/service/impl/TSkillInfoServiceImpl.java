package com.skillhelper.service.service.impl;

import com.skillhelper.common.auth.PermissionProvider;
import com.skillhelper.common.auth.UserContext;
import com.skillhelper.common.contact.UserContactVo;
import com.skillhelper.common.exception.BizException;
import com.skillhelper.common.oss.OssUtil;
import com.skillhelper.common.result.Result;
import com.skillhelper.common.result.ResultCode;
import com.skillhelper.common.skill.SkillSnapshotVo;
import com.skillhelper.service.client.UserContactClient;
import com.skillhelper.service.dto.TSkillInfoAddDto;
import com.skillhelper.service.dto.TSkillInfoAuditDto;
import com.skillhelper.service.dto.TSkillInfoUpdateDto;
import com.skillhelper.service.entity.TSkillCategory;
import com.skillhelper.service.entity.TSkillInfo;
import com.skillhelper.service.mapper.TSkillCategoryMapper;
import com.skillhelper.service.mapper.TSkillInfoMapper;
import com.skillhelper.service.service.TSkillInfoService;
import com.skillhelper.service.vo.PageVo;
import com.skillhelper.service.vo.TSkillInfoVo;
import com.skillhelper.service.vo.TSkillMarketVo;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @create 2026-10-21 10:11
 * @project skill-helper
 * @fileName TSkillInfoServiceImpl.java
 */
@Slf4j
@Service
public class TSkillInfoServiceImpl implements TSkillInfoService {

    /** 卖家角色码（user_db.t_role.role_code） */
    private static final String ROLE_PROVIDER = "provider";

    /* 技能状态：0 待审核 1 上架 2 下架 */
    private static final int STATUS_PENDING = 0;
    private static final int STATUS_ON = 1;
    private static final int STATUS_OFF = 2;

    private static final Long DEFAULT_PAGE_NUM = 1L;
    private static final Long DEFAULT_PAGE_SIZE = 10L;

    /** 封面图在 OSS 上的目录 */
    private static final String COVER_DIR = "skill/cover";

    /** 市场页默认/最大每页条数：卡片式布局一页 12 个刚好，最多 50 防止被当成导出接口 */
    private static final long DEFAULT_MARKET_PAGE_SIZE = 12L;
    private static final long MAX_MARKET_PAGE_SIZE = 50L;

    @Resource
    private TSkillInfoMapper skillInfoMapper;
    @Resource
    private TSkillCategoryMapper categoryMapper;
    @Resource
    private OssUtil ossUtil;
    /** 接口由 skill-common 定义，本服务的实现是 RemotePermissionProvider（Feign 调 skill-user） */
    @Resource
    private PermissionProvider permissionProvider;
    /** 市场列表补卖家手机号/地址用（Feign 调 skill-user 的 /internal/contact） */
    @Resource
    private UserContactClient userContactClient;

    @Override
    public void addSkill(TSkillInfoAddDto dto) {
        Long userId = currentUserId();
        requireProvider(userId);

        validateTitle(dto.getSkillTitle());
        validatePrice(dto.getPrice());
        validateCategory(dto.getCategoryId());

        TSkillInfo skillInfo = new TSkillInfo();
        BeanUtils.copyProperties(dto, skillInfo);
        // userId 只认登录身份：DTO 里没有这个字段，前端也没法伪造
        skillInfo.setUserId(userId);
        skillInfo.setSkillTitle(dto.getSkillTitle().trim());
        // 新发布的技能一律待审核，卖家不能自己上架
        skillInfo.setStatus(STATUS_PENDING);
        skillInfo.setIsDeleted(0);
        LocalDateTime now = LocalDateTime.now();
        skillInfo.setCreateTime(now);
        skillInfo.setUpdateTime(now);
        skillInfoMapper.insert(skillInfo);
    }

    @Override
    public void updateSkill(TSkillInfoUpdateDto dto) {
        Long userId = currentUserId();
        requireProvider(userId);

        TSkillInfo exist = mustOwn(dto.getId(), userId);

        if (dto.getSkillTitle() != null) {
            validateTitle(dto.getSkillTitle());
        }
        if (dto.getPrice() != null) {
            validatePrice(dto.getPrice());
        }
        if (dto.getCategoryId() != null) {
            validateCategory(dto.getCategoryId());
        }
        // 状态迁移由单独的方法把关：卖家不能靠 update 把自己"审"过去
        if (dto.getStatus() != null) {
            validateSellerStatusTransition(exist.getStatus(), dto.getStatus());
        }

        // 只有换成【另一张】封面才删旧图：传同一个 url 或 null 都不该动 OSS 上的文件
        String newCover = dto.getCoverImg();
        String oldCover = exist.getCoverImg();
        boolean coverChanged = newCover != null && !newCover.equals(oldCover);

        TSkillInfo skillInfo = new TSkillInfo();
        BeanUtils.copyProperties(dto, skillInfo);
        skillInfo.setUserId(userId);   // SQL 的 WHERE 条件要用
        if (dto.getSkillTitle() != null) {
            skillInfo.setSkillTitle(dto.getSkillTitle().trim());
        }
        skillInfo.setUpdateTime(LocalDateTime.now());

        if (skillInfoMapper.update(skillInfo) == 0) {
            throw new BizException(ResultCode.NOT_FOUND.getCode(), "技能不存在、已删除或不属于你");
        }
        // 数据库先落库成功再删旧图：顺序反了的话，更新失败会让用户丢封面
        if (coverChanged) {
            ossUtil.deleteFile(oldCover);
        }
    }

    @Override
    public TSkillInfoVo getSkillById(Long id) {
        Long userId = currentUserId();
        requireProvider(userId);

        TSkillInfo skillInfo = mustOwn(id, userId);
        TSkillInfoVo vo = new TSkillInfoVo();
        BeanUtils.copyProperties(skillInfo, vo);
        return vo;
    }

    @Override
    public void deleteSkill(Long id) {
        Long userId = currentUserId();
        requireProvider(userId);

        TSkillInfo exist = mustOwn(id, userId);
        if (skillInfoMapper.logicDelete(id, userId) == 0) {
            throw new BizException(ResultCode.NOT_FOUND.getCode(), "技能不存在或已删除");
        }
        // 逻辑删除后封面图已无人引用，顺手清理 OSS，避免桶里堆垃圾
        ossUtil.deleteFile(exist.getCoverImg());
    }

    @Override
    public void recoverSkill(Long id) {
        Long userId = currentUserId();
        requireProvider(userId);

        // 已删除的记录查不出来（selectById 带 is_deleted = 0），所以这里不先 mustOwn；
        // 归属校验交给 logicRecover 的 user_id 条件，影响 0 行就说明不是你的或本来就没删
        if (skillInfoMapper.logicRecover(id, userId) == 0) {
            throw new BizException(ResultCode.NOT_FOUND.getCode(), "技能不存在、未被删除或不属于你");
        }
    }

    @Override
    public PageVo<TSkillInfoVo> getSkillPage(Long pageNum, Long pageSize,
                                             Long categoryId, Integer status, String keyword) {
        Long userId = currentUserId();
        requireProvider(userId);

        long num = (pageNum == null || pageNum < 1) ? DEFAULT_PAGE_NUM : pageNum;
        long size = (pageSize == null || pageSize < 1) ? DEFAULT_PAGE_SIZE : pageSize;
        long offset = (num - 1) * size;
        String kw = (keyword == null || keyword.isBlank()) ? null : keyword.trim();

        PageVo<TSkillInfoVo> pageVo = new PageVo<>();
        List<TSkillInfoVo> records = skillInfoMapper.selectSkillPage(offset, size, userId, categoryId, status, kw);
        pageVo.setRecords(records);
        pageVo.setTotal(skillInfoMapper.selectSkillTotal(userId, categoryId, status, kw));
        pageVo.setPageNum(num);
        pageVo.setPageSize(size);
        return pageVo;
    }

    @Override
    public String uploadCover(MultipartFile file) {
        Long userId = currentUserId();
        requireProvider(userId);
        // 只负责传图并返回 url；真正写库在 add/update 里，
        // 这样「先传图预览、再提交表单」的交互也能用
        return ossUtil.upload(file, COVER_DIR);
    }

    // ------------------------------------------------------------------
    // 管理端：审核（权限码 skill:audit 在 Controller 上）
    // ------------------------------------------------------------------

    @Override
    public void auditSkill(TSkillInfoAuditDto dto) {
        // 只要求登录：审核是跨用户的操作，不能套 provider 角色 + 归属校验
        currentUserId();

        if (dto.getStatus() == null || dto.getStatus() == STATUS_PENDING) {
            throw new BizException(ResultCode.PARAM_ERROR.getCode(),
                    "审核结果只能是 1(通过/上架) 或 2(驳回/下架)");
        }
        if (dto.getStatus() != STATUS_ON && dto.getStatus() != STATUS_OFF) {
            throw new BizException(ResultCode.PARAM_ERROR.getCode(),
                    "审核结果只能是 1(通过/上架) 或 2(驳回/下架)");
        }

        // 影响 0 行 = 技能不存在 / 已被逻辑删除，明确报错而不是静默成功
        if (skillInfoMapper.updateStatusById(dto.getId(), dto.getStatus()) == 0) {
            throw new BizException(ResultCode.NOT_FOUND.getCode(), "技能不存在或已删除");
        }
    }

    @Override
    public PageVo<TSkillInfoVo> getAuditPage(Long pageNum, Long pageSize,
                                             Long categoryId, Integer status, String keyword) {
        currentUserId();

        long num = (pageNum == null || pageNum < 1) ? DEFAULT_PAGE_NUM : pageNum;
        long size = (pageSize == null || pageSize < 1) ? DEFAULT_PAGE_SIZE : pageSize;
        long offset = (num - 1) * size;
        String kw = (keyword == null || keyword.isBlank()) ? null : keyword.trim();

        PageVo<TSkillInfoVo> pageVo = new PageVo<>();
        pageVo.setRecords(skillInfoMapper.selectAuditPage(offset, size, categoryId, status, kw));
        pageVo.setTotal(skillInfoMapper.selectAuditTotal(categoryId, status, kw));
        pageVo.setPageNum(num);
        pageVo.setPageSize(size);
        return pageVo;
    }

    // ------------------------------------------------------------------
    // 客户端：技能市场 + 内部技能快照
    // ------------------------------------------------------------------

    @Override
    public PageVo<TSkillMarketVo> getMarketPage(Long pageNum, Long pageSize,
                                                Long categoryId, String keyword, String sort) {
        // 市场是「登录后浏览」的场景：没身份直接 1006，避免被当成公开接口爬数据。
        // 不需要权限码：客户角色本身没有额外权限码。
        currentUserId();

        long num = (pageNum == null || pageNum < 1) ? 1L : pageNum;
        long size = (pageSize == null || pageSize < 1) ? DEFAULT_MARKET_PAGE_SIZE
                : Math.min(pageSize, MAX_MARKET_PAGE_SIZE);
        long offset = (num - 1) * size;
        String kw = (keyword == null || keyword.isBlank()) ? null : keyword.trim();
        // 只认三种取值，其它一律当默认排序（排序字段绝不能由前端直接拼进 SQL）
        String order = ("priceAsc".equals(sort) || "priceDesc".equals(sort)) ? sort : null;

        List<TSkillMarketVo> records = skillInfoMapper.selectMarketPage(offset, size, categoryId, kw, order);
        if (records == null) {
            records = List.of();
        }
        fillSellerContact(records);

        PageVo<TSkillMarketVo> pageVo = new PageVo<>();
        pageVo.setRecords(records);
        pageVo.setTotal(skillInfoMapper.selectMarketTotal(categoryId, kw));
        pageVo.setPageNum(num);
        pageVo.setPageSize(size);
        return pageVo;
    }

    /**
     * 给市场列表补上卖家的手机号与默认地址。
     *
     * 一条 SQL 查不出来的原因：这两项在 user_db，本服务只有 skill_db。
     * 所以走 user 服务的 /internal/contact 批量接口（一次 RPC 补齐一页的所有卖家）。
     *
     * 失败降级：user 服务抖动时只把联系方式留空，不能让整个市场页 500 ——
     * 买家至少还能看到技能、价格和类目。
     */
    private void fillSellerContact(List<TSkillMarketVo> records) {
        if (records.isEmpty()) {
            return;
        }
        List<Long> sellerIds = records.stream()
                .map(TSkillMarketVo::getSellerUserId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        if (sellerIds.isEmpty()) {
            return;
        }
        try {
            Result<List<UserContactVo>> result = userContactClient.listContacts(sellerIds);
            if (result == null || result.getData() == null) {
                log.warn("查询卖家联系方式为空: sellerIds={}", sellerIds);
                return;
            }
            Map<Long, UserContactVo> contactMap = result.getData().stream()
                    .filter(c -> c.getUserId() != null)
                    .collect(Collectors.toMap(UserContactVo::getUserId, c -> c, (a, b) -> a));
            for (TSkillMarketVo vo : records) {
                UserContactVo contact = contactMap.get(vo.getSellerUserId());
                if (contact != null) {
                    vo.setSellerPhone(contact.getPhone());
                    vo.setSellerAddress(contact.getAddressText());
                }
            }
        } catch (Exception e) {
            log.warn("调用 skill-user 查询卖家联系方式失败，本次只展示技能基础信息: {}", e.getMessage());
        }
    }

    @Override
    public SkillSnapshotVo getSkillSnapshot(Long id) {
        if (id == null) {
            throw new BizException(ResultCode.PARAM_ERROR.getCode(), "技能id不能为空");
        }
        // 注意这里【不做 provider 角色校验、也不校验归属】：
        // 它是给其它服务下单前查价的内部接口，调用方是 skill-order，请求里没有用户身份。
        TSkillInfo skillInfo = skillInfoMapper.selectById(id);
        if (skillInfo == null) {
            throw new BizException(ResultCode.NOT_FOUND.getCode(), "技能不存在或已删除");
        }
        SkillSnapshotVo vo = new SkillSnapshotVo();
        vo.setId(skillInfo.getId());
        vo.setSellerUserId(skillInfo.getUserId());
        vo.setSkillTitle(skillInfo.getSkillTitle());
        vo.setPrice(skillInfo.getPrice());
        vo.setCoverImg(skillInfo.getCoverImg());
        vo.setCategoryId(skillInfo.getCategoryId());
        vo.setStatus(skillInfo.getStatus());
        return vo;
    }

    // ------------------------------------------------------------------
    // 校验
    // ------------------------------------------------------------------

    /** 登录身份：来自网关透传的 X-User-Id（AuthInterceptor 写入 UserContext） */
    private Long currentUserId() {
        Long userId = UserContext.getUserId();
        if (userId == null) {
            // 与 skill-user 保持一致：用 1006 区分「绕过网关没身份」和「token 过期」
            throw new BizException(ResultCode.IDENTITY_MISSING);
        }
        return userId;
    }

    /** 只有卖家(provider)角色才能发布/管理技能 */
    private void requireProvider(Long userId) {
        Set<String> roles = permissionProvider.getRoleCodes(userId);
        if (roles == null || !roles.contains(ROLE_PROVIDER)) {
            throw new BizException(ResultCode.FORBIDDEN.getCode(),
                    "只有卖家(provider)角色才能发布和管理技能，当前角色: " + (roles == null ? "[]" : roles));
        }
    }

    /** 查出来并校验归属：不是自己的就 403，存在性与归属分开报错便于前端定位 */
    private TSkillInfo mustOwn(Long id, Long userId) {
        if (id == null) {
            throw new BizException(ResultCode.PARAM_ERROR.getCode(), "技能id不能为空");
        }
        TSkillInfo skillInfo = skillInfoMapper.selectById(id);
        if (skillInfo == null) {
            throw new BizException(ResultCode.NOT_FOUND.getCode(), "技能不存在");
        }
        if (!userId.equals(skillInfo.getUserId())) {
            throw new BizException(ResultCode.FORBIDDEN.getCode(), "只能操作自己发布的技能");
        }
        return skillInfo;
    }

    private void validateTitle(String skillTitle) {
        if (skillTitle == null || skillTitle.isBlank()) {
            throw new BizException(ResultCode.PARAM_ERROR.getCode(), "技能标题不能为空");
        }
        if (skillTitle.trim().length() > 200) {
            throw new BizException(ResultCode.PARAM_ERROR.getCode(), "技能标题不能超过200个字符");
        }
    }

    private void validatePrice(BigDecimal price) {
        if (price == null) {
            throw new BizException(ResultCode.PARAM_ERROR.getCode(), "单价不能为空");
        }
        if (price.signum() <= 0) {
            throw new BizException(ResultCode.PARAM_ERROR.getCode(), "单价必须大于0");
        }
        // 表字段是 decimal(10,2)，小数超过两位会被数据库静默四舍五入，不如直接拦住
        if (price.scale() > 2) {
            throw new BizException(ResultCode.PARAM_ERROR.getCode(), "单价最多保留两位小数");
        }
    }

    /** 类目必须存在且启用：否则会发布到已删除/已禁用的类目上，前端分类树也展示不出来 */
    private void validateCategory(Long categoryId) {
        if (categoryId == null) {
            throw new BizException(ResultCode.PARAM_ERROR.getCode(), "类目id不能为空");
        }
        TSkillCategory category = categoryMapper.selectById(categoryId);
        if (category == null) {
            throw new BizException(ResultCode.PARAM_ERROR.getCode(), "类目不存在或已删除");
        }
        if (category.getStatus() != null && category.getStatus() == 0) {
            throw new BizException(ResultCode.PARAM_ERROR.getCode(), "该类目已禁用，不能发布技能");
        }
    }

    private boolean isValidStatus(Integer status) {
        // 先判 null 再比较：Integer 与 int 比较会自动拆箱，null 会直接 NPE
        return status != null && (status == STATUS_PENDING || status == STATUS_ON || status == STATUS_OFF);
    }

    /**
     * 卖家可达的状态迁移（刻意做窄，杜绝「自己给自己审核」）：
     *
     * <pre>
     * 0 待审核 --(管理端 skill:audit)--> 1 上架 / 2 驳回
     * 1 上架   --(卖家自己)-----------> 2 下架
     * 2 下架   --(卖家自己)-----------> 0 重新提交审核
     * 2 下架   --(管理端 skill:audit)--> 1 上架
     * </pre>
     *
     * 关键点：任何路径都不允许卖家把状态直接改成 1，
     * 「上架」只能由管理端审核产生；否则 updateSkill 就成了绕过审核的后门。
     *
     * @param current 数据库里的当前状态
     * @param target  卖家请求改成的状态
     */
    private void validateSellerStatusTransition(Integer current, Integer target) {
        if (!isValidStatus(target)) {
            throw new BizException(ResultCode.PARAM_ERROR.getCode(), "状态只能是 0(待审核) 1(上架) 2(下架)");
        }
        if (target == STATUS_ON) {
            throw new BizException(ResultCode.FORBIDDEN.getCode(),
                    "上架必须由管理端审核通过（skill:audit），卖家不能自行上架");
        }
        if (current == null || current == STATUS_PENDING) {
            throw new BizException(ResultCode.FORBIDDEN.getCode(),
                    "技能正在待审核，状态不能自行修改，请等待管理端审核");
        }
        if (current == STATUS_ON && target != STATUS_OFF) {
            throw new BizException(ResultCode.FORBIDDEN.getCode(),
                    "已上架的技能只能下架（改成 2）");
        }
        if (current == STATUS_OFF && target != STATUS_PENDING) {
            throw new BizException(ResultCode.FORBIDDEN.getCode(),
                    "已下架的技能只能重新提交审核（改成 0）");
        }
    }
}
