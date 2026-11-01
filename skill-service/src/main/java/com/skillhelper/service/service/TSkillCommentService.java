package com.skillhelper.service.service;

import com.skillhelper.service.dto.TSkillCommentHideDto;
import com.skillhelper.service.dto.TSkillCommentReplyDto;
import com.skillhelper.service.dto.TSkillCommentSubmitDto;
import com.skillhelper.service.vo.PageVo;
import com.skillhelper.service.vo.TSkillCommentStatVo;
import com.skillhelper.service.vo.TSkillCommentVo;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName TSkillCommentService.java
 */
/**
 * 技能评价。
 *
 * 【整个模块最重要的三件事】
 *
 * 1. **评价粒度是「子单」，不是「订单」。**
 *    订单已经改成一单多卖家（卖家下沉到 t_order_item.seller_user_id）。
 *    如果按 order_id 唯一，一个订单里 A、B 两个服务商只有一个人能评价 ——
 *    第二个人插入直接撞唯一键。所以唯一键是 (order_id, seller_user_id)，
 *    这既满足需求「同一订单仅可评价一次」（同一服务商不能刷两次），
 *    又不会让另一个服务商失去评价权。
 *
 * 2. **幂等靠数据库唯一索引，不靠「先查再插」。**
 *    查与插之间有窗口，并发下两个请求会同时查到「没评过」然后双双插入。
 *    正确做法是直接 insert，捕获 DuplicateKeyException 转成友好提示。
 *
 * 3. **评价资格由订单服务判定。**
 *    「这单是不是我的」「服务完成了没有」这些信息全在 order_db。
 *    本服务不跨库查，而是 Feign 调 skill-order 的 /internal/order/{orderNo}/evaluate-check，
 *    拿回 allowed + 权威快照（skillId / subOrderNo / orderNo）。
 *    绝不相信请求体里的 skillId / sellerUserId。
 */
public interface TSkillCommentService {

    /**
     * 提交评价。
     *
     * @return 新评价的 id
     * @throws com.skillhelper.common.exception.BizException
     *         <ul>
     *           <li>订单不属于你 / 服务未完成 → 由订单服务给出的 reason 原样透传</li>
     *           <li>该订单已评价 → 由唯一索引冲突翻译而来</li>
     *         </ul>
     */
    Long submit(TSkillCommentSubmitDto dto);

    /**
     * 技能详情页的评价列表（只含 status=1 的展示中评价）。
     *
     * @param score 可选：只看某个星级（1~5），用于「只看好评/差评」
     */
    PageVo<TSkillCommentVo> skillComments(Long skillId, Integer score,
                                          Long pageNum, Long pageSize);

    /** 技能评分统计：平均分 + 条数 + 五星分布 + 好评率 */
    TSkillCommentStatVo skillStat(Long skillId);

    /**
     * 服务商维度的统计（服务商主页头部、服务商自己的收益统计都读它）。
     *
     * 数据源是 t_seller_stat —— 与技能评分在同一事务里维护，口径必然一致。
     * 不在这里现算 AVG：那会把「被屏蔽的评价」也算进去。
     */
    com.skillhelper.service.vo.TSellerStatVo sellerStat(Long sellerUserId);

    /** 服务商主页的评价列表（"TA 收到的评价"） */
    PageVo<TSkillCommentVo> sellerComments(Long sellerUserId, Long pageNum, Long pageSize);

    /** 我的评价（含被屏蔽的，让用户知道自己的评价为什么不见了） */
    PageVo<TSkillCommentVo> myComments(Long pageNum, Long pageSize);

    /**
     * 服务商回复评价。
     *
     * 只有被评价的那个服务商本人能回复 —— 这条校验必须比对
     * comment.sellerUserId 与当前登录用户，权限码表达不了「你是当事人」。
     * 一条评价只能回复一次，多轮沟通应该走咨询会话。
     */
    void reply(TSkillCommentReplyDto dto);

    /** 管理端评价列表：能看到所有状态，包括被屏蔽的原文与屏蔽理由 */
    PageVo<TSkillCommentVo> adminPage(Integer status, Long skillId, Long sellerUserId,
                                      String orderNo, String keyword,
                                      Long pageNum, Long pageSize);

    /**
     * 屏蔽 / 恢复评价（管理端）。
     *
     * 屏蔽 = status 改 2，**不动 is_deleted**，原文完整保留 ——
     * 这正是需求「删除须填写理由并保留原始记录」要求的。
     * 屏蔽后同时重算技能评分与服务商评分，避免出现「屏蔽了但分数没变」。
     */
    void hide(TSkillCommentHideDto dto);
}
