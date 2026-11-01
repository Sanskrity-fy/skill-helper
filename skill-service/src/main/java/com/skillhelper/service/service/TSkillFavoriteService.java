package com.skillhelper.service.service;

import com.skillhelper.service.vo.PageVo;
import com.skillhelper.service.vo.TSkillFavoriteVo;

import java.util.List;
import java.util.Set;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName TSkillFavoriteService.java
 */
/**
 * 技能收藏。
 *
 * 【三条设计原则，贯穿整个实现】
 *
 * 1. **接口必须幂等**。收藏/取消收藏的返回值表达「现在的状态」而不是
 *    「这次操作有没有生效」—— 重复调用不报错。
 *    前端用户疯狂点爱心时，如果第二个请求报「你已收藏过了」，
 *    就会出现一堆无意义的 toast。
 *
 * 2. **计数只在真的发生变化时才动**。靠 INSERT IGNORE / DELETE 的影响行数判断，
 *    而不是无脑 +1/-1。这是收藏数错乱的唯一正确解法。
 *
 * 3. **列表页必须批量查状态**。一页 12 个技能逐个查 isFavorited 就是 12 次查库，
 *    所以提供 favoritedIds 批量接口，前端一次请求把整页的爱心状态定下来。
 */
public interface TSkillFavoriteService {

    /**
     * 收藏。
     *
     * @return true 表示当前处于「已收藏」状态（可能是本次新增，也可能是本来就有）
     */
    boolean add(Long skillId);

    /**
     * 取消收藏。
     *
     * @return true 表示当前处于「未收藏」状态（可能本次删除成功，也可能本来就没收藏）
     */
    boolean remove(Long skillId);

    /** 单条：详情页判断爱心是实心还是空心 */
    boolean isFavorited(Long skillId);

    /**
     * 批量：给定一批技能 id，返回其中「我收藏过的那些」。
     *
     * 列表页用它一次性定下整页的爱心状态，避免 N+1。
     * 入参上限由实现类卡住（100），防止前端传一个超大数组把 SQL 撑爆。
     */
    Set<Long> favoritedIds(List<Long> skillIds);

    /**
     * 我的收藏分页。
     *
     * 返回的每一项都带 invalid 标记：技能已下架/删除时不从列表里消失，
     * 而是灰显 + 给失效原因。用户会困惑「我收藏的东西哪去了」，
     * 而不是困惑「为什么有个灰色的」。
     */
    PageVo<TSkillFavoriteVo> myPage(Long pageNum, Long pageSize);
}
