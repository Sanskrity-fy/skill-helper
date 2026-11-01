package com.skillhelper.service.service.impl;

import com.skillhelper.common.auth.UserContext;
import com.skillhelper.common.comment.EvaluateCheckVo;
import com.skillhelper.common.exception.BizException;
import com.skillhelper.common.message.MessageSendDto;
import com.skillhelper.common.profile.UserBriefVo;
import com.skillhelper.common.result.Result;
import com.skillhelper.common.result.ResultCode;
import com.skillhelper.service.client.InternalOrderClient;
import com.skillhelper.service.client.UserBriefClient;
import com.skillhelper.service.client.UserMessageClient;
import com.skillhelper.service.dto.TSkillCommentHideDto;
import com.skillhelper.service.dto.TSkillCommentReplyDto;
import com.skillhelper.service.dto.TSkillCommentSubmitDto;
import com.skillhelper.service.entity.TSellerStat;
import com.skillhelper.service.entity.TSkillComment;
import com.skillhelper.service.enums.CommentStatusEnum;
import com.skillhelper.service.mapper.TSellerStatMapper;
import com.skillhelper.service.mapper.TSkillCommentMapper;
import com.skillhelper.service.mapper.TSkillInfoMapper;
import com.skillhelper.service.service.TSkillCommentService;
import com.skillhelper.service.vo.PageVo;
import com.skillhelper.service.vo.TSkillCommentStatVo;
import com.skillhelper.service.vo.TSkillCommentVo;
import com.skillhelper.service.vo.TSellerStatVo;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName TSkillCommentServiceImpl.java
 */
@Slf4j
@Service
public class TSkillCommentServiceImpl implements TSkillCommentService {

    private static final Long DEFAULT_PAGE_NUM = 1L;
    private static final Long DEFAULT_PAGE_SIZE = 10L;
    private static final long MAX_PAGE_SIZE = 50L;

    /** 匿名评价时对外展示的昵称 */
    private static final String ANONYMOUS_NICKNAME = "匿名用户";

    @Resource
    private TSkillCommentMapper commentMapper;
    @Resource
    private TSkillInfoMapper skillInfoMapper;
    @Resource
    private TSellerStatMapper sellerStatMapper;
    @Resource
    private InternalOrderClient internalOrderClient;
    @Resource
    private UserBriefClient userBriefClient;
    @Resource
    private UserMessageClient userMessageClient;

    // ------------------------------------------------------------------
    // 提交评价
    // ------------------------------------------------------------------

    /**
     * 提交评价。
     *
     * 完整链路（顺序不能变）：
     *   1. 取当前登录身份
     *   2. 问订单服务「这单能不能评」，拿回权威快照
     *   3. 二次核对买家身份（不能只信订单服务的返回）
     *   4. INSERT（唯一索引兜幂等）
     *   5. 同事务重算技能评分 + 服务商评分
     *   6. 事务提交后通知服务商（best-effort）
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long submit(TSkillCommentSubmitDto dto) {
        Long me = currentUserId();

        // ---- 2. 评价资格校验：必须在订单服务侧判定 ----
        EvaluateCheckVo check = requireEvaluateCheck(dto.getOrderNo(), me, dto.getSellerUserId());
        if (!Boolean.TRUE.equals(check.getAllowed())) {
            throw new BizException(ResultCode.PARAM_ERROR.getCode(), check.getReason());
        }
        // ---- 3. 二次核对：订单服务的结论也可能被错误使用（比如传了别人的订单号） ----
        if (check.getBuyerUserId() == null || !check.getBuyerUserId().equals(me)) {
            throw new BizException(ResultCode.FORBIDDEN.getCode(), "只有该订单的买家才能评价");
        }
        if (check.getSkillId() == null) {
            throw new BizException(ResultCode.PARAM_ERROR.getCode(), "订单明细缺少技能信息，无法评价");
        }

        // ---- 4. 组装并落库：所有关键字段都取订单侧快照，不用请求体里的值 ----
        TSkillComment comment = new TSkillComment();
        comment.setSkillId(check.getSkillId());
        comment.setSellerUserId(check.getSellerUserId());
        comment.setSubOrderNo(check.getSubOrderNo());
        comment.setOrderNo(check.getOrderNo());
        comment.setOrderId(check.getOrderId());
        comment.setFromUserId(me);
        comment.setScore(dto.getScore());
        // 当前实现提交即展示；将来接敏感词机审时把这里改成 PENDING 即可，
        // 列表 SQL 已经过滤 status=1，接口层不需要动。
        comment.setStatus(CommentStatusEnum.NORMAL.getCode());
        comment.setCommentContent(dto.getCommentContent() == null ? null : dto.getCommentContent().trim());
        comment.setIsAnonymous(Integer.valueOf(1).equals(dto.getIsAnonymous()) ? 1 : 0);

        try {
            commentMapper.insert(comment);
        } catch (DuplicateKeyException e) {
            // 唯一索引 uk_order_seller 挡住了重复提交。
            // 这里【不做】"先查再插"的原因见接口注释：查与插之间的窗口必然导致并发双写。
            throw new BizException(ResultCode.DUPLICATE_KEY.getCode(),
                    "该订单的这个服务商已评价过，请勿重复提交");
        }

        // ---- 5. 同事务重算冗余评分 ----
        // 用重算而不是增量公式：增量在并发下会漂移，重算幂等。
        refreshSkillRating(check.getSkillId());
        refreshSellerRating(check.getSellerUserId());

        // ---- 6. 通知服务商 ----
        // 注意这里还在事务里，但 Feign 调用失败只会被 try/catch 吞掉，
        // 不会影响事务；真正的"提交后发送"语义由吞异常 + 主流程成功来保证
        // （评价是主业务，通知是附赠，附赠失败不能回滚主业务）。
        notifyNewComment(check, dto.getScore(), comment.getIsAnonymous());

        log.info("评价提交成功: commentId={}, orderNo={}, sellerUserId={}, score={}",
                comment.getId(), check.getOrderNo(), check.getSellerUserId(), dto.getScore());
        return comment.getId();
    }

    /**
     * 调订单服务做评价资格校验。
     *
     * 失败分两种，必须区别对待：
     *   - 订单服务不可用（网络/Feign 异常）→ 5001「暂时无法校验」，让用户稍后重试。
     *     绝不能降级成"允许评价"，那等于绕过「确认收货才能评」的约束。
     *   - 订单服务正常返回但 allowed=false → 把它的 reason 原样给用户。
     */
    private EvaluateCheckVo requireEvaluateCheck(String orderNo, Long buyerUserId, Long sellerUserId) {
        Result<EvaluateCheckVo> result;
        try {
            result = internalOrderClient.checkEvaluate(orderNo, buyerUserId, sellerUserId);
        } catch (Exception e) {
            log.error("调用订单服务校验评价资格失败: orderNo={}, err={}", orderNo, e.getMessage());
            throw new BizException(ResultCode.FAIL.getCode(), "暂时无法校验评价资格，请稍后重试");
        }
        if (result == null || result.getData() == null) {
            throw new BizException(ResultCode.FAIL.getCode(), "评价资格校验返回为空，请稍后重试");
        }
        return result.getData();
    }

    // ------------------------------------------------------------------
    // 用户侧查询
    // ------------------------------------------------------------------

    @Override
    public PageVo<TSkillCommentVo> skillComments(Long skillId, Integer score,
                                                 Long pageNum, Long pageSize) {
        // 评价列表是公开可见的（技能详情页的一部分），但本服务整体要求登录浏览，
        // 与技能市场保持一致的入口策略
        currentUserId();
        if (skillId == null) {
            throw new BizException(ResultCode.PARAM_ERROR.getCode(), "技能id不能为空");
        }
        long num = normNum(pageNum);
        long size = normSize(pageSize);
        long offset = (num - 1) * size;

        List<TSkillCommentVo> records = commentMapper.selectSkillCommentPage(skillId, score, offset, size);
        fillUserInfo(records, false);

        PageVo<TSkillCommentVo> pageVo = new PageVo<>();
        pageVo.setRecords(records == null ? List.of() : records);
        pageVo.setTotal(commentMapper.selectSkillCommentTotal(skillId, score));
        pageVo.setPageNum(num);
        pageVo.setPageSize(size);
        return pageVo;
    }

    @Override
    public TSkillCommentStatVo skillStat(Long skillId) {
        currentUserId();
        if (skillId == null) {
            throw new BizException(ResultCode.PARAM_ERROR.getCode(), "技能id不能为空");
        }

        TSkillCommentStatVo vo = new TSkillCommentStatVo();

        // 平均分与条数取 t_skill_info 的冗余值，
        // 而不是现场 AVG：这样详情页和市场列表显示的一定是同一个数，
        // 不会出现「列表 4.8、详情 4.79」这种自相矛盾。
        var skill = skillInfoMapper.selectById(skillId);
        if (skill != null) {
            vo.setAvgScore(skill.getRatingAvg() == null ? BigDecimal.ZERO : skill.getRatingAvg());
            vo.setTotalCount(skill.getRatingCount() == null ? 0 : skill.getRatingCount());
        } else {
            vo.setAvgScore(BigDecimal.ZERO);
            vo.setTotalCount(0);
        }

        // 五星分布现场聚合：只用于详情页展示、不参与排序，
        // 没必要为它在 t_skill_info 上再冗余 5 列（那是纯写放大）
        List<Integer> distribution = new ArrayList<>(List.of(0, 0, 0, 0, 0));
        List<Map<String, Object>> rows = commentMapper.selectScoreDistribution(skillId);
        if (rows != null) {
            for (Map<String, Object> row : rows) {
                Object scoreObj = row.get("score");
                Object cntObj = row.get("cnt");
                if (scoreObj == null || cntObj == null) {
                    continue;
                }
                int idx = ((Number) scoreObj).intValue() - 1;
                if (idx >= 0 && idx < 5) {
                    // GROUP BY 不会为「0 条」的星级出行，所以要先把数组填满 0 再覆盖，
                    // 否则前端拿到的数组长度会随数据变化，画柱状图时会错位
                    distribution.set(idx, ((Number) cntObj).intValue());
                }
            }
        }
        vo.setScoreDistribution(distribution);

        int total = distribution.stream().mapToInt(Integer::intValue).sum();
        if (total == 0) {
            vo.setPositiveRate(BigDecimal.ZERO);
        } else {
            // 好评率 = 4 星及以上占比
            int positive = distribution.get(3) + distribution.get(4);
            vo.setPositiveRate(BigDecimal.valueOf(positive * 100L)
                    .divide(BigDecimal.valueOf(total), 2, RoundingMode.HALF_UP));
        }
        return vo;
    }

    /**
     * 服务商维度统计。
     *
     * 【为什么不现场聚合 t_skill_comment】
     * 现场 AVG 有两个问题：
     *   1. 要把 status=1 的过滤条件再写一遍，一旦和重算逻辑写歪，两个页面就会显示不同的分；
     *   2. 服务商主页是高频页面，聚合查询没必要每次都做一遍。
     * t_seller_stat 由评价提交/屏蔽在同一事务里维护，读它就是读权威值。
     *
     * 统计行不存在（新服务商还没被评价过）时返回全 0 而不是 404：
     * 前端要能正常渲染「暂无评分」，不能因为没数据就整页报错。
     */
    @Override
    public TSellerStatVo sellerStat(Long sellerUserId) {
        currentUserId();
        if (sellerUserId == null) {
            throw new BizException(ResultCode.PARAM_ERROR.getCode(), "服务商id不能为空");
        }

        TSellerStatVo vo = new TSellerStatVo();
        vo.setSellerUserId(sellerUserId);

        TSellerStat stat = sellerStatMapper.selectById(sellerUserId);
        if (stat == null) {
            vo.setRatingAvg(BigDecimal.ZERO);
            vo.setRatingCount(0);
            vo.setOrderCount(0);
            vo.setFinishCount(0);
            vo.setFinishRate(BigDecimal.ZERO);
            vo.setIncomeTotal(BigDecimal.ZERO);
        } else {
            vo.setRatingAvg(stat.getRatingAvg());
            vo.setRatingCount(stat.getRatingCount());
            vo.setOrderCount(stat.getOrderCount());
            vo.setFinishCount(stat.getFinishCount());
            vo.setFinishRate(stat.getFinishRate());
            vo.setIncomeTotal(stat.getIncomeTotal());
        }

        // 在售技能数实时算：技能上下架很频繁，存进统计表必然过期，
        // 而 countOnSaleBySeller 走 idx_seller_list，代价可以忽略
        Long onSale = skillInfoMapper.countOnSaleBySeller(sellerUserId);
        vo.setOnSaleSkillCount(onSale == null ? 0 : onSale.intValue());
        return vo;
    }

    @Override
    public PageVo<TSkillCommentVo> sellerComments(Long sellerUserId, Long pageNum, Long pageSize) {        Long me = currentUserId();
        if (sellerUserId == null) {
            throw new BizException(ResultCode.PARAM_ERROR.getCode(), "服务商id不能为空");
        }
        long num = normNum(pageNum);
        long size = normSize(pageSize);
        long offset = (num - 1) * size;

        List<TSkillCommentVo> records = commentMapper.selectSellerCommentPage(sellerUserId, offset, size);
        // 服务商看自己的评价列表时，未回复的那些要显示「回复」按钮
        fillUserInfo(records, me.equals(sellerUserId));

        PageVo<TSkillCommentVo> pageVo = new PageVo<>();
        pageVo.setRecords(records == null ? List.of() : records);
        pageVo.setTotal(commentMapper.selectSellerCommentTotal(sellerUserId));
        pageVo.setPageNum(num);
        pageVo.setPageSize(size);
        return pageVo;
    }

    @Override
    public PageVo<TSkillCommentVo> myComments(Long pageNum, Long pageSize) {
        Long me = currentUserId();
        long num = normNum(pageNum);
        long size = normSize(pageSize);
        long offset = (num - 1) * size;

        List<TSkillCommentVo> records = commentMapper.selectMyCommentPage(me, offset, size);
        // 我的评价列表：评价人恒等于自己，不需要再批量查昵称
        if (records != null) {
            for (TSkillCommentVo vo : records) {
                vo.setFromUserId(me);
                vo.setFromUserNickname("我");
                vo.setStatusDesc(CommentStatusEnum.descOf(vo.getStatus()));
                vo.setCanReply(false);
            }
        }

        PageVo<TSkillCommentVo> pageVo = new PageVo<>();
        pageVo.setRecords(records == null ? List.of() : records);
        pageVo.setTotal(commentMapper.selectMyCommentTotal(me));
        pageVo.setPageNum(num);
        pageVo.setPageSize(size);
        return pageVo;
    }

    // ------------------------------------------------------------------
    // 服务商回复
    // ------------------------------------------------------------------

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void reply(TSkillCommentReplyDto dto) {
        Long me = currentUserId();
        TSkillComment comment = commentMapper.selectById(dto.getCommentId());
        if (comment == null) {
            throw new BizException(ResultCode.NOT_FOUND.getCode(), "评价不存在或已删除");
        }
        // 当事人校验：这条不能用权限码表达 ——
        // 任意两个服务商都有相同的权限码，权限码只能说明"你是服务商"，
        // 说明不了"你是这条评价的被评价人"。
        if (!me.equals(comment.getSellerUserId())) {
            throw new BizException(ResultCode.FORBIDDEN.getCode(), "只有被评价的服务商本人才能回复");
        }
        if (comment.getStatus() != null && comment.getStatus() == CommentStatusEnum.HIDDEN.getCode()) {
            throw new BizException(ResultCode.PARAM_ERROR.getCode(), "该评价已被屏蔽，无法回复");
        }
        if (comment.getReplyContent() != null) {
            throw new BizException(ResultCode.PARAM_ERROR.getCode(), "该评价已回复过，不能重复回复");
        }

        int rows = commentMapper.reply(dto.getCommentId(), dto.getReplyContent().trim());
        if (rows == 0) {
            // 并发下另一个请求已经回复成功：reply 的 WHERE 里带 reply_content IS NULL
            throw new BizException(ResultCode.PARAM_ERROR.getCode(), "该评价已回复过，不能重复回复");
        }

        // 通知评价人（需求「服务商回复等消息」）
        notifyCommentReply(comment);
    }

    // ------------------------------------------------------------------
    // 管理端
    // ------------------------------------------------------------------

    @Override
    public PageVo<TSkillCommentVo> adminPage(Integer status, Long skillId, Long sellerUserId,
                                             String orderNo, String keyword,
                                             Long pageNum, Long pageSize) {
        currentUserId();
        long num = normNum(pageNum);
        long size = normSize(pageSize);
        long offset = (num - 1) * size;
        String kw = (keyword == null || keyword.isBlank()) ? null : keyword.trim();
        String no = (orderNo == null || orderNo.isBlank()) ? null : orderNo.trim();

        List<TSkillCommentVo> records = commentMapper.selectAdminPage(
                status, skillId, sellerUserId, no, kw, offset, size);

        // 管理端不做匿名处理：屏蔽/核查时需要知道是谁写的（需求「保留原始记录」）
        fillUserInfo(records, false);
        if (records != null) {
            for (TSkillCommentVo vo : records) {
                vo.setStatusDesc(CommentStatusEnum.descOf(vo.getStatus()));
                // 管理端不展示"回复"按钮，置 false 避免前端误判
                vo.setCanReply(false);
            }
        }

        PageVo<TSkillCommentVo> pageVo = new PageVo<>();
        pageVo.setRecords(records == null ? List.of() : records);
        pageVo.setTotal(commentMapper.selectAdminTotal(status, skillId, sellerUserId, no, kw));
        pageVo.setPageNum(num);
        pageVo.setPageSize(size);
        return pageVo;
    }

    /**
     * 屏蔽 / 恢复。
     *
     * 【为什么屏蔽不是删除】
     * 需求：「对含违规信息的评价执行删除或屏蔽，删除须填写理由并保留原始记录」。
     * 如果屏蔽时顺手把 is_deleted 置 1，管理员之后就再也拿不出原文核查了，
     * 用户来申诉时也无法回答「你的评价原本写了什么」。
     * 所以这里只改 status，is_deleted 一行不动。
     *
     * 屏蔽后必须做两件后续动作，否则数据自相矛盾：
     *   1. 重算技能评分（屏蔽的评价不能再给技能贡献分数）；
     *   2. 重算服务商评分（同理）。
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void hide(TSkillCommentHideDto dto) {
        Long operator = currentUserId();
        TSkillComment comment = commentMapper.selectById(dto.getCommentId());
        if (comment == null) {
            throw new BizException(ResultCode.NOT_FOUND.getCode(), "评价不存在或已删除");
        }

        boolean hidden = Boolean.TRUE.equals(dto.getHidden());
        String reason = dto.getHideReason() == null ? null : dto.getHideReason().trim();

        if (hidden) {
            if (reason == null || reason.isEmpty()) {
                throw new BizException(ResultCode.PARAM_ERROR.getCode(), "屏蔽评价必须填写理由");
            }
            int rows = commentMapper.hide(dto.getCommentId(), reason, operator);
            if (rows == 0) {
                throw new BizException(ResultCode.PARAM_ERROR.getCode(), "该评价已处于屏蔽状态，请勿重复操作");
            }
            log.info("评价已屏蔽: commentId={}, operator={}, reason={}", dto.getCommentId(), operator, reason);
        } else {
            int rows = commentMapper.unhide(dto.getCommentId());
            if (rows == 0) {
                throw new BizException(ResultCode.PARAM_ERROR.getCode(), "该评价未被屏蔽，无需恢复");
            }
            log.info("评价已恢复展示: commentId={}, operator={}", dto.getCommentId(), operator);
        }

        // 屏蔽/恢复都会改变「有效评价集合」，两个冗余评分都要重算
        refreshSkillRating(comment.getSkillId());
        refreshSellerRating(comment.getSellerUserId());
    }

    // ------------------------------------------------------------------
    // 内部工具：评分重算 / 用户信息填充 / 通知
    // ------------------------------------------------------------------

    /** 重算技能评分（同事务内调用，失败会回滚整个评价提交） */
    private void refreshSkillRating(Long skillId) {
        if (skillId == null) {
            return;
        }
        skillInfoMapper.recomputeRating(skillId);
    }

    /**
     * 重算服务商评分。
     *
     * 先 insertIfAbsent 再 recompute：recompute 是 UPDATE，
     * 统计行不存在时会静默影响 0 行，等于什么都没做。
     * 这个顺序错了的话，服务商的第一个评价永远不会被计入统计。
     */
    private void refreshSellerRating(Long sellerUserId) {
        if (sellerUserId == null) {
            return;
        }
        sellerStatMapper.insertIfAbsent(sellerUserId);
        sellerStatMapper.recomputeRating(sellerUserId);
        sellerStatMapper.recomputeFinishRate(sellerUserId);
    }

    /**
     * 批量补评价人昵称/头像，并处理匿名。
     *
     * 【匿名必须是服务端替换】
     * 常见错误做法是「返回真实昵称，前端判断 isAnonymous 后显示匿名」——
     * 打开 F12 看接口响应就拿到真名了，等于没匿名。
     * 所以这里在服务端就把昵称替换成「匿名用户」、头像置空。
     *
     * 批量查是关键：一页 10 条评价逐个 Feign 就是 10 次 RPC。
     *
     * @param forSellerView 是否服务商本人视角（决定 canReply）
     */
    private void fillUserInfo(List<TSkillCommentVo> records, boolean forSellerView) {
        if (records == null || records.isEmpty()) {
            return;
        }
        List<Long> userIds = records.stream()
                .map(TSkillCommentVo::getFromUserId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();

        Map<Long, UserBriefVo> briefMap = Map.of();
        if (!userIds.isEmpty()) {
            try {
                Result<List<UserBriefVo>> result = userBriefClient.listBriefs(userIds);
                if (result != null && result.getData() != null) {
                    briefMap = result.getData().stream()
                            .filter(b -> b.getUserId() != null)
                            .collect(Collectors.toMap(UserBriefVo::getUserId, b -> b, (a, b) -> a));
                }
            } catch (Exception e) {
                // 降级：昵称补不上就显示「用户{id}」，
                // 不能让用户服务抖动导致整个评价列表打不开
                log.warn("批量查询评价人昵称失败，使用兜底展示: {}", e.getMessage());
            }
        }

        for (TSkillCommentVo vo : records) {
            vo.setStatusDesc(CommentStatusEnum.descOf(vo.getStatus()));

            boolean anonymous = Integer.valueOf(1).equals(vo.getIsAnonymous());
            UserBriefVo brief = briefMap.get(vo.getFromUserId());
            if (anonymous) {
                // 关键：服务端直接替换，不把真名下发
                vo.setFromUserNickname(ANONYMOUS_NICKNAME);
                vo.setFromUserAvatar(null);
            } else if (brief != null) {
                vo.setFromUserNickname(brief.getDisplayName());
                vo.setFromUserAvatar(brief.getAvatar());
            } else {
                vo.setFromUserNickname("用户" + vo.getFromUserId());
                vo.setFromUserAvatar(null);
            }

            // 只有服务商本人、且这条评价还没回复过，才给"回复"能力
            vo.setCanReply(forSellerView
                    && vo.getReplyContent() == null
                    && vo.getStatus() != null
                    && vo.getStatus() == CommentStatusEnum.NORMAL.getCode());

            // 屏蔽理由只给到能走到这里的调用方（用户侧列表根本查不出屏蔽的评价）
            if (!Objects.equals(vo.getStatus(), CommentStatusEnum.HIDDEN.getCode())) {
                vo.setHideReason(null);
            }
        }
    }

    /** 新评价通知服务商；失败只记日志，绝不影响评价提交 */
    private void notifyNewComment(EvaluateCheckVo check, Integer score, Integer isAnonymous) {
        try {
            MessageSendDto msg = new MessageSendDto();
            msg.setUserId(check.getSellerUserId());
            msg.setMsgType("COMMENT");
            msg.setBizType("COMMENT");
            msg.setBizId(check.getOrderNo());
            msg.setTitle("收到新的订单评价");
            String who = Integer.valueOf(1).equals(isAnonymous) ? "一位匿名买家" : "买家";
            msg.setContent(who + "对《" + check.getSkillTitle() + "》给出了 " + score + " 星评价，去看看吧。");
            userMessageClient.send(msg);
        } catch (Exception e) {
            log.warn("新评价通知发送失败（不影响评价结果）: orderNo={}, err={}",
                    check.getOrderNo(), e.getMessage());
        }
    }

    /** 回复通知评价人；失败只记日志 */
    private void notifyCommentReply(TSkillComment comment) {
        try {
            MessageSendDto msg = new MessageSendDto();
            msg.setUserId(comment.getFromUserId());
            msg.setMsgType("COMMENT");
            msg.setBizType("COMMENT");
            msg.setBizId(comment.getOrderNo());
            msg.setTitle("服务商回复了你的评价");
            msg.setContent("服务商已回复你在订单 " + comment.getOrderNo() + " 中的评价。");
            userMessageClient.send(msg);
        } catch (Exception e) {
            log.warn("评价回复通知发送失败（不影响回复结果）: commentId={}, err={}",
                    comment.getId(), e.getMessage());
        }
    }

    // ------------------------------------------------------------------
    // 分页参数与身份
    // ------------------------------------------------------------------

    private long normNum(Long pageNum) {
        return (pageNum == null || pageNum < 1) ? DEFAULT_PAGE_NUM : pageNum;
    }

    private long normSize(Long pageSize) {
        if (pageSize == null || pageSize < 1) {
            return DEFAULT_PAGE_SIZE;
        }
        return Math.min(pageSize, MAX_PAGE_SIZE);
    }

    private Long currentUserId() {
        Long userId = UserContext.getUserId();
        if (userId == null) {
            throw new BizException(ResultCode.IDENTITY_MISSING);
        }
        return userId;
    }
}
