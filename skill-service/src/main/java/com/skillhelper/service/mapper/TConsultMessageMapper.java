package com.skillhelper.service.mapper;

import com.skillhelper.service.entity.TConsultMessage;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName TConsultMessageMapper.java
 */
/**
 * 咨询消息 Mapper。
 *
 * 【为什么只有游标分页，没有 offset 分页】
 * 消息列表是持续增长的。用 LIMIT 0,20 读第二页时，如果期间进来了 3 条新消息，
 * 第二页会把第一页尾部的内容再给你一遍（所有行整体后移了 3 位）。
 * 具体表现是：用户往上看历史消息，会看到重复的几条。
 *
 * 游标（WHERE id < beforeId ORDER BY id DESC）没有这个问题，
 * 而且完全命中 idx_session_cursor (session_id, id)，是顺序扫描，不需要回表排序。
 *
 * 【两个方向各一个方法】
 *   - selectPageBefore：往上翻历史（更早的消息）
 *   - selectAfter     ：掉线重连 / SSE 断线后拉增量（更新的消息）
 * 这两个方法都接受 afterId/lastMsgId 作为游标，所以离线消息的补拉
 * 完全走的是同一套接口 —— 推送通道挂了也不影响消息不丢。
 */
@Mapper
public interface TConsultMessageMapper {

    /** 落库（clentMsgId 重复时靠 uk_client 报错，Service 捕获后返回原消息） */
    int insert(TConsultMessage message);

    TConsultMessage selectById(@Param("id") Long id);

    /** 按幂等键查：重发时直接把原消息返回，用户不会看到两条一样的 */
    TConsultMessage selectByClientMsgId(@Param("sessionId") Long sessionId,
                                        @Param("clientMsgId") String clientMsgId);

    /**
     * 往上翻历史：返回 id 小于 beforeId 的最近 N 条（SQL 里 DESC，Service 反转成时间正序）。
     *
     * beforeId 传 null 时返回最新的 N 条 —— 首次进入会话就是这个场景。
     */
    List<TConsultMessage> selectPageBefore(@Param("sessionId") Long sessionId,
                                           @Param("beforeId") Long beforeId,
                                           @Param("pageSize") Long pageSize);

    /**
     * 拉增量：返回 id 大于 afterId 的消息（时间正序）。
     *
     * 这是「推送不可靠也不丢消息」的兜底：
     * SSE/WebSocket 断线期间漏掉的消息，重连后调这个方法一次性补齐。
     * 有上限 pageSize 防止一次拉爆。
     */
    List<TConsultMessage> selectAfter(@Param("sessionId") Long sessionId,
                                      @Param("afterId") Long afterId,
                                      @Param("pageSize") Long pageSize);

    /**
     * 标记已读：把该会话里「发给我的未读消息」全部置为已读。
     *
     * 条件带 to_user_id 是关键 —— 不能把对方的消息也标成已读，
     * 否则对方那边的「已读回执」就是假的。
     */
    int markRead(@Param("sessionId") Long sessionId, @Param("toUserId") Long toUserId);

    /**
     * 未读消息数（对账用）。
     *
     * 正常读未读数请用 t_consult_session 的冗余计数，
     * 这个方法只给「每日对账」和「怀疑计数飘了」时兜底，不进主链路。
     */
    Long countUnread(@Param("toUserId") Long toUserId);
}
