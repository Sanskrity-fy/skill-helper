package com.skillhelper.service.service.impl;

import com.skillhelper.common.auth.PermissionProvider;
import com.skillhelper.common.auth.UserContext;
import com.skillhelper.common.contact.UserContactVo;
import com.skillhelper.common.exception.BizException;
import com.skillhelper.common.message.MessageSendDto;
import com.skillhelper.common.oss.OssUtil;
import com.skillhelper.common.profile.UserBriefVo;
import com.skillhelper.common.result.Result;
import com.skillhelper.common.result.ResultCode;
import com.skillhelper.common.skill.SkillSnapshotVo;
import com.skillhelper.common.utils.MaskUtil;
import com.skillhelper.service.client.UserBriefClient;
import com.skillhelper.service.client.UserContactClient;
import com.skillhelper.service.client.UserMessageClient;
import com.skillhelper.service.dto.TSkillInfoAddDto;
import com.skillhelper.service.dto.TSkillInfoAuditDto;
import com.skillhelper.service.dto.TSkillInfoUpdateDto;
import com.skillhelper.service.entity.TSellerStat;
import com.skillhelper.service.entity.TSkillAuditLog;
import com.skillhelper.service.entity.TSkillCategory;
import com.skillhelper.service.entity.TSkillInfo;
import com.skillhelper.service.enums.SkillStatusEnum;
import com.skillhelper.service.mapper.TSellerStatMapper;
import com.skillhelper.service.mapper.TSkillAuditLogMapper;
import com.skillhelper.service.mapper.TSkillCategoryMapper;
import com.skillhelper.service.mapper.TSkillFavoriteMapper;
import com.skillhelper.service.mapper.TSkillInfoMapper;
import com.skillhelper.service.service.TSkillCategoryService;
import com.skillhelper.service.service.TSkillInfoService;
import com.skillhelper.service.vo.PageVo;
import com.skillhelper.service.vo.TSkillAuditLogVo;
import com.skillhelper.service.vo.TSkillDetailVo;
import com.skillhelper.service.vo.TSkillInfoVo;
import com.skillhelper.service.vo.TSkillMarketVo;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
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

    private static final Long DEFAULT_PAGE_NUM = 1L;
    private static final Long DEFAULT_PAGE_SIZE = 10L;

    /** 封面图在 OSS 上的目录 */
    private static final String COVER_DIR = "skill/cover";

    /** 市场页默认/最大每页条数：卡片式布局一页 12 个刚好，最多 50 防止被当成导出接口 */
    private static final long DEFAULT_MARKET_PAGE_SIZE = 12L;
    private static final long MAX_MARKET_PAGE_SIZE = 50L;

    /** 审核流水的动作码，与 t_skill_audit_log.action 对应 */
    private static final String ACTION_SUBMIT = "SUBMIT";
    private static final String ACTION_RESUBMIT = "RESUBMIT";
    private static final String ACTION_APPROVE = "APPROVE";
    private static final String ACTION_REJECT = "REJECT";
    private static final String ACTION_OFFLINE = "OFFLINE";

    @Resource
    private TSkillInfoMapper skillInfoMapper;
    @Resource
    private TSkillCategoryMapper categoryMapper;

    /**
     * 类目层级展开（把选中的类目变成「自身 + 全部后代」的 id 列表）。
     * 放在 CategoryService 里而不是在这里重复写 BFS，是为了让「类目树怎么算」
     * 只有一处实现 —— 将来加「多选类目」「类目统计」时都能复用。
     */
    @Resource
    private TSkillCategoryService categoryService;
    @Resource
    private TSkillAuditLogMapper auditLogMapper;
    @Resource
    private TSellerStatMapper sellerStatMapper;
    @Resource
    private TSkillFavoriteMapper favoriteMapper;
    @Resource
    private OssUtil ossUtil;
    /** 接口由 skill-common 定义，本服务的实现是 RemotePermissionProvider（Feign 调 skill-user） */
    @Resource
    private PermissionProvider permissionProvider;
    /** 市场列表补卖家手机号/地址用（Feign 调 skill-user 的 /internal/contact） */
    @Resource
    private UserContactClient userContactClient;
    /** 补昵称/头像用（Feign 调 skill-user 的 /internal/profile） */
    @Resource
    private UserBriefClient userBriefClient;
    /** 站内消息投递（Feign 调 skill-user 的 /internal/message） */
    @Resource
    private UserMessageClient userMessageClient;

    // ------------------------------------------------------------------
    // 卖家侧：发布 / 修改 / 查询 / 上下架
    // ------------------------------------------------------------------

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void addSkill(TSkillInfoAddDto dto) {
        Long userId = currentUserId();
        requireProvider(userId);

        validateTitle(dto.getSkillTitle());
        validatePrice(dto.getPrice());
        validateCategory(dto.getCategoryId());
        validateDeliverCycle(dto.getDeliverCycle());

        TSkillInfo skillInfo = new TSkillInfo();
        BeanUtils.copyProperties(dto, skillInfo);
        // userId 只认登录身份：DTO 里没有这个字段，前端也没法伪造
        skillInfo.setUserId(userId);
        skillInfo.setSkillTitle(dto.getSkillTitle().trim());
        // 新发布的技能一律待审核，卖家不能自己上架
        skillInfo.setStatus(SkillStatusEnum.PENDING.getCode());
        skillInfo.setIsDeleted(0);
        LocalDateTime now = LocalDateTime.now();
        skillInfo.setCreateTime(now);
        skillInfo.setUpdateTime(now);
        skillInfoMapper.insert(skillInfo);

        // 记一条 SUBMIT 流水：需求「审核过程可追溯」从这一刻开始
        writeAuditLog(skillInfo.getId(), ACTION_SUBMIT, null,
                SkillStatusEnum.PENDING.getCode(), null, userId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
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
        validateDeliverCycle(dto.getDeliverCycle());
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

        // 状态真的变了才记流水：只是改价格/标题不需要在审核时间轴上留痕
        if (dto.getStatus() != null && !Objects.equals(exist.getStatus(), dto.getStatus())) {
            boolean isResubmit = dto.getStatus() == SkillStatusEnum.PENDING.getCode();
            writeAuditLog(exist.getId(),
                    isResubmit ? ACTION_RESUBMIT : ACTION_OFFLINE,
                    exist.getStatus(), dto.getStatus(),
                    isResubmit ? "卖家修改后重新提交审核" : "卖家主动下架",
                    userId);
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
        vo.setStatusDesc(SkillStatusEnum.descOf(skillInfo.getStatus()));
        return vo;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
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

        // 类目按「子树」筛选：选中父类目时把整棵子树都算进来，否则看起来像筛选失效
        List<Long> categoryIds = categoryService.listSelfAndDescendantIds(categoryId);
        // 关键词若命中某个类目名，就把该类目整棵子树也算进命中范围
        List<Long> kwCategoryIds = categoryService.listIdsByNameKeywordWithDescendants(kw);

        PageVo<TSkillInfoVo> pageVo = new PageVo<>();
        List<TSkillInfoVo> records = skillInfoMapper.selectSkillPage(offset, size, userId, categoryIds, status, kw, kwCategoryIds);
        fillStatusDesc(records);
        pageVo.setRecords(records);
        pageVo.setTotal(skillInfoMapper.selectSkillTotal(userId, categoryIds, status, kw, kwCategoryIds));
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
    @Transactional(rollbackFor = Exception.class)
    public void auditSkill(TSkillInfoAuditDto dto) {
        // 只要求登录：审核是跨用户的操作，不能套 provider 角色 + 归属校验
        Long operatorId = currentUserId();

        Integer target = dto.getStatus();
        // 只接受 1 通过 / 2 强制下架 / 3 驳回。
        // 刻意不接受 0：那是「还没审」，由发布流程和卖家重提写入，
        // 审核接口把技能退回未审会让审核记录断链。
        if (target == null
                || (target != SkillStatusEnum.ON.getCode()
                && target != SkillStatusEnum.OFF.getCode()
                && target != SkillStatusEnum.REJECTED.getCode())) {
            throw new BizException(ResultCode.PARAM_ERROR.getCode(),
                    "审核结果只能是 1(通过/上架)、2(强制下架) 或 3(驳回)");
        }

        String reason = dto.getRejectReason() == null ? null : dto.getRejectReason().trim();
        // 驳回与强制下架必须给理由：没有理由的驳回，卖家不知道该改什么；
        // 没有理由的强制下架，事后也无法向卖家/监管解释。
        if (target != SkillStatusEnum.ON.getCode() && (reason == null || reason.isEmpty())) {
            throw new BizException(ResultCode.PARAM_ERROR.getCode(),
                    target == SkillStatusEnum.REJECTED.getCode()
                            ? "驳回必须填写驳回理由"
                            : "强制下架必须填写理由");
        }

        TSkillInfo exist = skillInfoMapper.selectById(dto.getId());
        if (exist == null) {
            throw new BizException(ResultCode.NOT_FOUND.getCode(), "技能不存在或已删除");
        }

        // updateAudit 在 status=1 时会把 reject_reason 清空，
        // 避免出现「已上架但还挂着上次驳回理由」的矛盾数据
        if (skillInfoMapper.updateAudit(dto.getId(), target, reason, operatorId) == 0) {
            throw new BizException(ResultCode.NOT_FOUND.getCode(), "技能不存在或已删除");
        }

        // 审核流水：需求「实现审核过程可追溯」
        writeAuditLog(exist.getId(),
                target == SkillStatusEnum.ON.getCode() ? ACTION_APPROVE
                        : target == SkillStatusEnum.REJECTED.getCode() ? ACTION_REJECT : ACTION_OFFLINE,
                exist.getStatus(), target, reason, operatorId);

        // 审核结果通知卖家（需求⑥「技能审核结果…消息站内推送」）
        notifyAuditResult(exist, target, reason);
    }

    @Override
    public PageVo<TSkillInfoVo> getAuditPage(Long pageNum, Long pageSize,
                                             Long categoryId, Integer status, String keyword) {
        currentUserId();

        long num = (pageNum == null || pageNum < 1) ? DEFAULT_PAGE_NUM : pageNum;
        long size = (pageSize == null || pageSize < 1) ? DEFAULT_PAGE_SIZE : pageSize;
        long offset = (num - 1) * size;
        String kw = (keyword == null || keyword.isBlank()) ? null : keyword.trim();

        // 同上：类目筛选按子树展开
        List<Long> categoryIds = categoryService.listSelfAndDescendantIds(categoryId);
        // 关键词命中类目名时，把该类目整棵子树也算进命中范围
        List<Long> kwCategoryIds = categoryService.listIdsByNameKeywordWithDescendants(kw);

        PageVo<TSkillInfoVo> pageVo = new PageVo<>();
        List<TSkillInfoVo> records = skillInfoMapper.selectAuditPage(offset, size, categoryIds, status, kw, kwCategoryIds);
        fillStatusDesc(records);
        pageVo.setRecords(records);
        pageVo.setTotal(skillInfoMapper.selectAuditTotal(categoryIds, status, kw, kwCategoryIds));
        pageVo.setPageNum(num);
        pageVo.setPageSize(size);
        return pageVo;
    }

    @Override
    public List<TSkillAuditLogVo> getAuditTrail(Long skillId) {
        currentUserId();
        if (skillId == null) {
            throw new BizException(ResultCode.PARAM_ERROR.getCode(), "技能id不能为空");
        }
        List<TSkillAuditLog> logs = auditLogMapper.selectBySkillId(skillId);
        if (logs == null || logs.isEmpty()) {
            return List.of();
        }
        return logs.stream().map(this::toAuditLogVo).toList();
    }

    // ------------------------------------------------------------------
    // 客户端：技能市场 + 技能详情 + 服务商主页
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
        // 只认四种取值，其它一律当默认排序（排序字段绝不能由前端直接拼进 SQL）
        String order = normalizeSort(sort);

        // 类目按子树筛选：选「游戏类」应该带出它下面 三角洲行动 / 跑刀 的技能
        List<Long> categoryIds = categoryService.listSelfAndDescendantIds(categoryId);
        /*
         * 关键词也参与类目匹配：用户搜「三角洲行动」时，期望的是这一类下的全部技能，
         * 而技能标题未必含这几个字（比如叫「跑刀老手」）。
         * 所以把「类目名命中的类目 + 其整棵子树」也并进关键词的命中范围。
         */
        List<Long> kwCategoryIds = categoryService.listIdsByNameKeywordWithDescendants(kw);

        List<TSkillMarketVo> records = skillInfoMapper.selectMarketPage(offset, size, categoryIds, kw, kwCategoryIds, order);
        if (records == null) {
            records = List.of();
        }
        fillSellerContact(records);

        PageVo<TSkillMarketVo> pageVo = new PageVo<>();
        pageVo.setRecords(records);
        pageVo.setTotal(skillInfoMapper.selectMarketTotal(categoryIds, kw, kwCategoryIds));
        pageVo.setPageNum(num);
        pageVo.setPageSize(size);
        return pageVo;
    }

    @Override
    public TSkillDetailVo getMarketDetail(Long id) {
        Long userId = currentUserId();
        if (id == null) {
            throw new BizException(ResultCode.PARAM_ERROR.getCode(), "技能id不能为空");
        }

        TSkillDetailVo vo = skillInfoMapper.selectDetailById(id);
        if (vo == null) {
            // 统一报「不存在或已下架」而不区分具体原因：
            // 区分了等于把"这个技能存在但被下架了"告诉外部，属于不必要的信息泄露
            throw new BizException(ResultCode.NOT_FOUND.getCode(), "技能不存在或已下架");
        }

        // 收藏状态：详情页要渲染实心/空心爱心
        vo.setFavorited(favoriteMapper.countByUserAndSkill(userId, id) > 0);

        // 服务商信息：昵称/头像走 profile 接口，手机号走 contact 接口并【脱敏】
        fillSellerInfo(vo);
        return vo;
    }

    @Override
    public PageVo<TSkillMarketVo> getSellerSkillPage(Long sellerUserId, Long pageNum, Long pageSize) {
        currentUserId();
        if (sellerUserId == null) {
            throw new BizException(ResultCode.PARAM_ERROR.getCode(), "服务商id不能为空");
        }
        long num = (pageNum == null || pageNum < 1) ? 1L : pageNum;
        long size = (pageSize == null || pageSize < 1) ? DEFAULT_MARKET_PAGE_SIZE
                : Math.min(pageSize, MAX_MARKET_PAGE_SIZE);
        long offset = (num - 1) * size;

        List<TSkillMarketVo> records = skillInfoMapper.selectOnSalePageBySeller(sellerUserId, offset, size);
        if (records == null) {
            records = List.of();
        }
        fillSellerContact(records);

        PageVo<TSkillMarketVo> pageVo = new PageVo<>();
        pageVo.setRecords(records);
        pageVo.setTotal(skillInfoMapper.countOnSalePageBySeller(sellerUserId));
        pageVo.setPageNum(num);
        pageVo.setPageSize(size);
        return pageVo;
    }

    // ------------------------------------------------------------------
    // 内部接口
    // ------------------------------------------------------------------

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
        // 类目名一起带出：order 侧要把它快照进 t_order_item，
        // 之后「按类目看成交趋势」就不用跨库 JOIN 了。
        // 类目可能已被删除（LEFT JOIN 口径允许这种情况），取不到就留 null。
        TSkillCategory category = categoryMapper.selectById(skillInfo.getCategoryId());
        if (category != null) {
            vo.setCategoryName(category.getCategoryName());
        }
        vo.setStatus(skillInfo.getStatus());
        return vo;
    }

    @Override
    public void addSalesCount(Long skillId, Integer delta) {
        if (skillId == null || delta == null || delta == 0) {
            return;
        }
        // 成交笔数回写：order 服务在子单流转到 FINISHED 时调这里。
        // 跨库写不了（order_db 的连接写不到 skill_db），只能走内部 HTTP 接口。
        skillInfoMapper.incrSalesCount(skillId, delta);
    }

    // ------------------------------------------------------------------
    // 内部工具：卖家联系方式 / 服务商信息 / 脱敏
    // ------------------------------------------------------------------

    /**
     * 给市场列表补上卖家的手机号（脱敏后）、昵称与默认地址。
     *
     * 一条 SQL 查不出来的原因：这些在 user_db，本服务只有 skill_db。
     * 所以走 user 服务的内部批量接口（一次 RPC 补齐一页的所有卖家）。
     *
     * 失败降级：user 服务抖动时只把联系方式留空，不能让整个市场页 500 ——
     * 买家至少还能看到技能、价格和类目。
     *
     * 【脱敏在这一步统一做】MaskUtil.maskPhone，前端拿到的永远是 138****1234。
     */
    private void fillSellerContact(List<TSkillMarketVo> records) {
        if (records == null || records.isEmpty()) {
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

        // 1. 手机号 + 地址（user_db）
        Map<Long, UserContactVo> contactMap = loadContacts(sellerIds);
        // 2. 昵称 + 头像（user_db）
        Map<Long, UserBriefVo> briefMap = loadBriefs(sellerIds);

        for (TSkillMarketVo vo : records) {
            UserContactVo contact = contactMap.get(vo.getSellerUserId());
            if (contact != null) {
                // 关键：脱敏后再赋值，明文绝不出本方法
                vo.setSellerPhone(MaskUtil.maskPhone(contact.getPhone()));
                vo.setSellerAddress(contact.getAddressText());
            }
            UserBriefVo brief = briefMap.get(vo.getSellerUserId());
            if (brief != null) {
                vo.setSellerNickname(brief.getDisplayName());
                vo.setSellerAvatar(brief.getAvatar());
            }
        }
    }

    /** 详情页的服务商信息：把 brief / contact / 统计三份数据拼到一个 VO 上 */
    private void fillSellerInfo(TSkillDetailVo vo) {
        Long sellerId = vo.getSellerUserId();
        if (sellerId == null) {
            return;
        }

        UserBriefVo brief = loadBriefs(List.of(sellerId)).get(sellerId);
        if (brief != null) {
            vo.setSellerNickname(brief.getDisplayName());
            vo.setSellerAvatar(brief.getAvatar());
        }

        UserContactVo contact = loadContacts(List.of(sellerId)).get(sellerId);
        if (contact != null) {
            // 需求「联系方式脱敏展示，避免站外交易」—— 服务端出网前就打好码
            vo.setSellerPhoneMasked(MaskUtil.maskPhone(contact.getPhone()));
        }

        // 服务商在售技能数 + 综合评分 + 完成率
        vo.setSellerSkillCount(safeLongToInt(skillInfoMapper.countOnSaleBySeller(sellerId)));
        TSellerStat stat = sellerStatMapper.selectById(sellerId);
        if (stat != null) {
            vo.setSellerRatingAvg(stat.getRatingAvg());
            vo.setSellerFinishRate(stat.getFinishRate());
        }
    }

    /** 批量取联系方式，失败返回空 Map（降级，不抛） */
    private Map<Long, UserContactVo> loadContacts(List<Long> ids) {
        try {
            Result<List<UserContactVo>> result = userContactClient.listContacts(ids);
            if (result == null || result.getData() == null) {
                return Map.of();
            }
            return result.getData().stream()
                    .filter(c -> c.getUserId() != null)
                    .collect(Collectors.toMap(UserContactVo::getUserId, c -> c, (a, b) -> a));
        } catch (Exception e) {
            log.warn("调用 skill-user 查询联系方式失败，本次只展示技能基础信息: {}", e.getMessage());
            return Map.of();
        }
    }

    /** 批量取昵称/头像，失败返回空 Map（降级，不抛） */
    private Map<Long, UserBriefVo> loadBriefs(List<Long> ids) {
        try {
            Result<List<UserBriefVo>> result = userBriefClient.listBriefs(ids);
            if (result == null || result.getData() == null) {
                return Map.of();
            }
            return result.getData().stream()
                    .filter(b -> b.getUserId() != null)
                    .collect(Collectors.toMap(UserBriefVo::getUserId, b -> b, (a, b) -> a));
        } catch (Exception e) {
            log.warn("调用 skill-user 查询用户昵称失败，本次不展示昵称: {}", e.getMessage());
            return Map.of();
        }
    }

    // ------------------------------------------------------------------
    // 通知 & 流水
    // ------------------------------------------------------------------

    /**
     * 审核结果通知卖家。
     *
     * 刻意 try/catch 吞掉异常：通知是锦上添花，
     * 不能因为用户服务抖动就把已经成功的审核事务回滚掉
     * （那会导致「管理员点了通过、结果报错说失败、其实数据库已经改了」）。
     */
    private void notifyAuditResult(TSkillInfo skill, Integer target, String reason) {
        try {
            MessageSendDto msg = new MessageSendDto();
            msg.setUserId(skill.getUserId());
            msg.setMsgType("SKILL_AUDIT");
            msg.setBizType("SKILL");
            msg.setBizId(String.valueOf(skill.getId()));
            if (target == SkillStatusEnum.ON.getCode()) {
                msg.setTitle("技能审核通过");
                msg.setContent("你的技能《" + skill.getSkillTitle() + "》已审核通过，现在可以在市场中被搜索到。");
            } else if (target == SkillStatusEnum.REJECTED.getCode()) {
                msg.setTitle("技能审核未通过");
                msg.setContent("你的技能《" + skill.getSkillTitle() + "》未通过审核，原因："
                        + reason + "。修改后可重新提交审核。");
            } else {
                msg.setTitle("技能已被下架");
                msg.setContent("你的技能《" + skill.getSkillTitle() + "》已被平台下架，原因：" + reason + "。");
            }
            userMessageClient.send(msg);
        } catch (Exception e) {
            log.warn("审核结果通知发送失败，不影响审核结果: skillId={}, err={}", skill.getId(), e.getMessage());
        }
    }

    private void writeAuditLog(Long skillId, String action, Integer beforeStatus,
                               Integer afterStatus, String reason, Long operatorId) {
        TSkillAuditLog logRow = new TSkillAuditLog();
        logRow.setSkillId(skillId);
        logRow.setAction(action);
        logRow.setBeforeStatus(beforeStatus);
        logRow.setAfterStatus(afterStatus);
        logRow.setReason(reason);
        logRow.setOperatorId(operatorId);
        logRow.setOperatorName(UserContext.getUsername());
        auditLogMapper.insert(logRow);
    }

    private TSkillAuditLogVo toAuditLogVo(TSkillAuditLog row) {
        TSkillAuditLogVo vo = new TSkillAuditLogVo();
        BeanUtils.copyProperties(row, vo);
        vo.setActionDesc(actionDescOf(row.getAction()));
        vo.setBeforeStatusDesc(row.getBeforeStatus() == null ? null : SkillStatusEnum.descOf(row.getBeforeStatus()));
        vo.setAfterStatusDesc(SkillStatusEnum.descOf(row.getAfterStatus()));
        return vo;
    }

    private String actionDescOf(String action) {
        return switch (action == null ? "" : action) {
            case ACTION_SUBMIT -> "提交审核";
            case ACTION_RESUBMIT -> "重新提交审核";
            case ACTION_APPROVE -> "审核通过";
            case ACTION_REJECT -> "审核驳回";
            case ACTION_OFFLINE -> "下架";
            default -> action;
        };
    }

    private void fillStatusDesc(List<TSkillInfoVo> records) {
        if (records == null) {
            return;
        }
        for (TSkillInfoVo vo : records) {
            vo.setStatusDesc(SkillStatusEnum.descOf(vo.getStatus()));
        }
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

    /**
     * 交付周期校验。
     *
     * 允许为 null（历史数据与「面议」场景），但一旦填了就必须是正整数：
     * 0 天交付、-1 天交付都是没有业务含义的值，
     * 而且前端拿它算「预计 X 月 X 日交付」时会出现过去时间。
     */
    private void validateDeliverCycle(Integer deliverCycle) {
        if (deliverCycle == null) {
            return;
        }
        if (deliverCycle <= 0) {
            throw new BizException(ResultCode.PARAM_ERROR.getCode(), "交付周期必须大于0天");
        }
        if (deliverCycle > 365) {
            throw new BizException(ResultCode.PARAM_ERROR.getCode(), "交付周期不能超过365天");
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

    /** 排序参数白名单：只有这四个值会进 SQL，其它一律落回默认排序 */
    private String normalizeSort(String sort) {
        if (sort == null) {
            return null;
        }
        return switch (sort) {
            case "priceAsc", "priceDesc", "salesDesc", "ratingDesc" -> sort;
            default -> null;
        };
    }

    private int safeLongToInt(Long value) {
        return value == null ? 0 : value.intValue();
    }

    /**
     * 卖家可达的状态迁移（刻意做窄，杜绝「自己给自己审核」）。
     *
     * <pre>
     * 0 待审核 --(管理端 skill:audit)--> 1 上架 / 3 驳回
     * 1 上架   --(卖家自己)-----------> 2 已下架
     * 2 已下架 --(卖家自己)-----------> 0 重新提交审核
     * 3 驳回   --(卖家自己)-----------> 0 改完重提
     * 1/2/3    --(管理端 skill:audit)--> 2 强制下架
     * </pre>
     *
     * 关键点：任何路径都不允许卖家把状态直接改成 1，
     * 「上架」只能由管理端审核产生；否则 updateSkill 就成了绕过审核的后门。
     *
     * 需求里的「重新上架」在这里实现为「重新提交审核」：
     * 下架期间内容可能已经改过，直接复用旧审核结论等于让审核失效。
     *
     * @param current 数据库里的当前状态
     * @param target  卖家请求改成的状态
     */
    private void validateSellerStatusTransition(Integer current, Integer target) {
        SkillStatusEnum targetEnum = SkillStatusEnum.getByCode(target);
        if (targetEnum == null) {
            throw new BizException(ResultCode.PARAM_ERROR.getCode(),
                    "状态只能是 0(待审核) 1(通过) 2(已下架) 3(驳回)");
        }
        if (targetEnum == SkillStatusEnum.ON) {
            throw new BizException(ResultCode.FORBIDDEN.getCode(),
                    "上架必须由管理端审核通过（skill:audit），卖家不能自行上架");
        }
        if (current == null || current == SkillStatusEnum.PENDING.getCode()) {
            throw new BizException(ResultCode.FORBIDDEN.getCode(),
                    "技能正在待审核，状态不能自行修改，请等待管理端审核");
        }
        if (current == SkillStatusEnum.ON.getCode() && target != SkillStatusEnum.OFF.getCode()) {
            throw new BizException(ResultCode.FORBIDDEN.getCode(),
                    "已上架的技能只能下架（改成 2）");
        }
        if (current == SkillStatusEnum.OFF.getCode() && target != SkillStatusEnum.PENDING.getCode()) {
            throw new BizException(ResultCode.FORBIDDEN.getCode(),
                    "已下架的技能只能重新提交审核（改成 0）");
        }
        if (current == SkillStatusEnum.REJECTED.getCode() && target != SkillStatusEnum.PENDING.getCode()) {
            throw new BizException(ResultCode.FORBIDDEN.getCode(),
                    "审核驳回的技能只能修改后重新提交审核（改成 0）");
        }
        if (current != SkillStatusEnum.ON.getCode()
                && current != SkillStatusEnum.OFF.getCode()
                && current != SkillStatusEnum.REJECTED.getCode()) {
            throw new BizException(ResultCode.FORBIDDEN.getCode(),
                    "当前状态（" + SkillStatusEnum.descOf(current) + "）不允许修改状态");
        }
    }
}
