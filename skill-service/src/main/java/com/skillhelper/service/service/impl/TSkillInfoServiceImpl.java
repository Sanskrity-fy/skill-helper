package com.skillhelper.service.service.impl;

import com.skillhelper.common.auth.PermissionProvider;
import com.skillhelper.common.auth.UserContext;
import com.skillhelper.common.exception.BizException;
import com.skillhelper.common.oss.OssUtil;
import com.skillhelper.common.result.ResultCode;
import com.skillhelper.service.dto.TSkillInfoAddDto;
import com.skillhelper.service.dto.TSkillInfoUpdateDto;
import com.skillhelper.service.entity.TSkillCategory;
import com.skillhelper.service.entity.TSkillInfo;
import com.skillhelper.service.mapper.TSkillCategoryMapper;
import com.skillhelper.service.mapper.TSkillInfoMapper;
import com.skillhelper.service.service.TSkillInfoService;
import com.skillhelper.service.vo.PageVo;
import com.skillhelper.service.vo.TSkillInfoVo;
import jakarta.annotation.Resource;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @create 2026-10-21 10:11
 * @project skill-helper
 * @fileName TSkillInfoServiceImpl.java
 */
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

    @Resource
    private TSkillInfoMapper skillInfoMapper;
    @Resource
    private TSkillCategoryMapper categoryMapper;
    @Resource
    private OssUtil ossUtil;
    /** 接口由 skill-common 定义，本服务的实现是 RemotePermissionProvider（Feign 调 skill-user） */
    @Resource
    private PermissionProvider permissionProvider;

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
        if (dto.getStatus() != null && !isValidStatus(dto.getStatus())) {
            throw new BizException(ResultCode.PARAM_ERROR.getCode(), "状态只能是 0(待审核) 1(上架) 2(下架)");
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
}
