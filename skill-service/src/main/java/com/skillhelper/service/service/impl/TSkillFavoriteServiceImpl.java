package com.skillhelper.service.service.impl;

import com.skillhelper.common.auth.UserContext;
import com.skillhelper.common.exception.BizException;
import com.skillhelper.common.result.ResultCode;
import com.skillhelper.service.enums.SkillStatusEnum;
import com.skillhelper.service.mapper.TSkillFavoriteMapper;
import com.skillhelper.service.mapper.TSkillInfoMapper;
import com.skillhelper.service.service.TSkillFavoriteService;
import com.skillhelper.service.vo.PageVo;
import com.skillhelper.service.vo.TSkillFavoriteVo;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName TSkillFavoriteServiceImpl.java
 */
@Slf4j
@Service
public class TSkillFavoriteServiceImpl implements TSkillFavoriteService {

    private static final Long DEFAULT_PAGE_NUM = 1L;
    private static final Long DEFAULT_PAGE_SIZE = 10L;

    /**
     * 批量查收藏状态的上限。
     *
     * 市场页一页最多 50 条，给 100 留够余量。
     * 不设上限的话，前端传 10 万个 id 会生成一条巨大的 IN 语句，
     * 轻则慢查询、重则把连接打挂。
     */
    private static final int MAX_BATCH_SIZE = 100;

    @Resource
    private TSkillFavoriteMapper favoriteMapper;
    @Resource
    private TSkillInfoMapper skillInfoMapper;

    /**
     * 收藏。
     *
     * 三个动作的顺序很关键：
     *   1. 先校验技能存在（不然会收藏到不存在的 id，形成脏数据）；
     *   2. INSERT IGNORE 靠唯一索引去重；
     *   3. **只有影响行数 > 0 才给技能表 +1**。
     *
     * 第 3 步是重点。如果写成「不管返回值直接 +1」，
     * 用户连点 5 次爱心，favorite_count 就会比真实收藏数多 4，
     * 而且这种偏差没有任何告警，只有等到某天有人核对列表才被发现。
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean add(Long skillId) {
        Long userId = currentUserId();
        // 存在性校验：不返回实体，只借它把「技能不存在」挡在这里。
        // 收藏一个不存在的 id 会形成一条永远查不到对应技能的脏数据。
        requireSkill(skillId);

        int inserted = favoriteMapper.insertIgnore(userId, skillId);
        if (inserted > 0) {
            // 真的新增了才 +1
            skillInfoMapper.incrFavoriteCount(skillId, 1);
            log.debug("收藏成功: userId={}, skillId={}", userId, skillId);
        } else {
            // 已经收藏过：幂等返回成功，不动计数
            log.debug("重复收藏已忽略: userId={}, skillId={}", userId, skillId);
        }
        return true;
    }

    /**
     * 取消收藏。
     *
     * 与 add 对称：DELETE 的影响行数 > 0 才 -1。
     * t_skill_favorite 没有 is_deleted，所以这里是真的物理删除
     * —— 逻辑删除会和 uk_user_skill 唯一键打架（详见 TSkillFavorite 类注释）。
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean remove(Long skillId) {
        Long userId = currentUserId();
        if (skillId == null) {
            throw new BizException(ResultCode.PARAM_ERROR.getCode(), "技能id不能为空");
        }

        int deleted = favoriteMapper.delete(userId, skillId);
        if (deleted > 0) {
            skillInfoMapper.incrFavoriteCount(skillId, -1);
            log.debug("取消收藏成功: userId={}, skillId={}", userId, skillId);
        }
        return true;
    }

    @Override
    public boolean isFavorited(Long skillId) {
        Long userId = UserContext.getUserId();
        if (userId == null || skillId == null) {
            // 没登录就当作未收藏：详情页对未登录用户也要能看（这里只是不做收藏态判断）
            return false;
        }
        Integer count = favoriteMapper.countByUserAndSkill(userId, skillId);
        return count != null && count > 0;
    }

    @Override
    public Set<Long> favoritedIds(List<Long> skillIds) {
        Long userId = UserContext.getUserId();
        if (userId == null || skillIds == null || skillIds.isEmpty()) {
            return Set.of();
        }
        // 去重 + 过滤 null + 卡上限，一次性做完再查库
        List<Long> ids = new ArrayList<>(new LinkedHashSet<>(
                skillIds.stream().filter(Objects::nonNull).toList()));
        if (ids.isEmpty()) {
            return Set.of();
        }
        if (ids.size() > MAX_BATCH_SIZE) {
            // 不是抛异常，而是截断：列表页拿不到部分状态比整页报错好得多，
            // 前端对未返回的 id 按"未收藏"处理即可（这类场景都是刚翻页的新数据）。
            log.warn("批量查收藏状态超过上限，已截断: 请求={}, 上限={}", ids.size(), MAX_BATCH_SIZE);
            ids = ids.subList(0, MAX_BATCH_SIZE);
        }
        return new LinkedHashSet<>(favoriteMapper.selectFavoritedIds(userId, ids));
    }

    @Override
    public PageVo<TSkillFavoriteVo> myPage(Long pageNum, Long pageSize) {
        Long userId = currentUserId();
        long num = (pageNum == null || pageNum < 1) ? DEFAULT_PAGE_NUM : pageNum;
        long size = (pageSize == null || pageSize < 1) ? DEFAULT_PAGE_SIZE : Math.min(pageSize, 50);
        long offset = (num - 1) * size;

        List<TSkillFavoriteVo> records = favoriteMapper.selectMyPage(userId, offset, size);
        if (records == null) {
            records = List.of();
        }
        for (TSkillFavoriteVo vo : records) {
            fillInvalid(vo);
        }

        PageVo<TSkillFavoriteVo> pageVo = new PageVo<>();
        pageVo.setRecords(records);
        pageVo.setTotal(favoriteMapper.selectMyTotal(userId));
        pageVo.setPageNum(num);
        pageVo.setPageSize(size);
        return pageVo;
    }

    /**
     * 计算「失效」标记与原因。
     *
     * SQL 里只做了 LEFT JOIN 取状态，具体算不算失效是业务语义，
     * 放在 Java 里比塞进 SQL 更容易改（将来要支持"已售罄也算失效"只需改这里）。
     *
     * skillStatus 为 null 说明技能行不存在 —— 本系统用逻辑删除，理论上
     * 只会是「从来没存在过」这种脏数据，也统一按已删除处理。
     */
    private void fillInvalid(TSkillFavoriteVo vo) {
        Integer status = vo.getSkillStatus();
        if (status == null) {
            vo.setInvalid(true);
            vo.setInvalidReason("该技能已删除");
            return;
        }
        if (status == SkillStatusEnum.ON.getCode()) {
            vo.setInvalid(false);
            vo.setInvalidReason(null);
            return;
        }
        vo.setInvalid(true);
        vo.setInvalidReason("该技能" + SkillStatusEnum.descOf(status) + "，暂不可下单");
    }

    /** 校验技能存在：收藏一个不存在的 id 只会产生脏数据 */
    private void requireSkill(Long skillId) {
        if (skillId == null) {
            throw new BizException(ResultCode.PARAM_ERROR.getCode(), "技能id不能为空");
        }
        if (skillInfoMapper.selectById(skillId) == null) {
            throw new BizException(ResultCode.NOT_FOUND.getCode(), "技能不存在或已删除");
        }
    }

    private Long currentUserId() {
        Long userId = UserContext.getUserId();
        if (userId == null) {
            throw new BizException(ResultCode.IDENTITY_MISSING);
        }
        return userId;
    }
}
