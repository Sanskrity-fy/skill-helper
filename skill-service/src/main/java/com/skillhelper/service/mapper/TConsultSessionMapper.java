package com.skillhelper.service.mapper;

import com.skillhelper.service.entity.TConsultSession;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName TConsultSessionMapper.java
 */
/**
 * 咨询会话 Mapper。
 *
 * 会话表的两个职责，各自对应一组方法：
 *   1. 「一对用户只有一个会话」—— selectByBuyerAndSeller + uk_session 唯一索引；
 *   2. 「会话列表不扫消息表」—— last_msg_* + buyer_unread/seller_unread 三个字段，
 *      列表查询只碰这一张表。
 */
@Mapper
public interface TConsultSessionMapper {

    /**
     * 创建会话。
     *
     * 用 INSERT IGNORE 靠 uk_session (buyer_user_id, seller_user_id) 去重：
     * 用户连点两下「咨询」，两个请求同时进来时只有一条能插入成功，
     * 另一个拿到影响行数 0，Service 再按 (buyer, seller) 查回来即可。
     * 这比「先查再插」可靠 —— 后者在两个并发请求下会双双查到 null 然后双双插入。
     */
    int insertIgnore(TConsultSession session);

    TConsultSession selectById(@Param("id") Long id);

    /** 按会话唯一键查（创建会话后回填用） */
    TConsultSession selectByBuyerAndSeller(@Param("buyerUserId") Long buyerUserId,
                                           @Param("sellerUserId") Long sellerUserId);

    /**
     * 发消息后更新会话摘要与未读数。
     *
     * 两个未读数的更新必须区分方向：
     *   toBuyer = true  → buyer_unread + 1（是我发的，对方是买家）
     *   toBuyer = false → seller_unread + 1
     * 用两条 <if> 而不是在 Java 里算好再传，
     * 是为了避免「把 buyer_unread 和 seller_unread 传反」这种低级但致命的错误
     * —— 传反的表现是「自己发的消息让自己多了个红点」。
     */
    int updateLastMsg(@Param("sessionId") Long sessionId,
                      @Param("lastMsgId") Long lastMsgId,
                      @Param("preview") String preview,
                      @Param("toBuyer") boolean toBuyer);

    /** 我的未读数清零（我方已读）：只清一个方向，另一方的不动 */
    int clearUnread(@Param("sessionId") Long sessionId, @Param("clearBuyer") boolean clearBuyer);

    /**
     * 我的会话列表。
     *
     * 【为什么用 OR 而不是 UNION ALL】
     * 同一个用户既可能是买家（发起咨询）也可能是卖家（被咨询），
     * 而索引 idx_buyer_time / idx_seller_time 是分开的两条。
     * 这里用 (buyer = ? OR seller = ?) 交给 MySQL 的 index_merge，
     * 单个用户的会话数通常在几十条量级，filesort 完全扛得住，可读性也最好。
     *
     * 如果将来某个服务商有上千个会话，再改成「两条索引各查一段再归并」即可，
     * 对上层接口没有影响。
     *
     * ORDER BY 用 COALESCE(last_msg_time, create_time)：
     * 刚创建、还没发消息的会话 last_msg_time 是 NULL，
     * DESC 排序时 NULL 会被排到最后，导致新会话反而看不见。
     */
    List<TConsultSession> selectMySessionPage(@Param("userId") Long userId,
                                              @Param("offset") Long offset,
                                              @Param("pageSize") Long pageSize);

    Long selectMySessionTotal(@Param("userId") Long userId);

    /**
     * 我的总未读数（导航栏红点）。
     *
     * 只扫会话表、只对单个用户的少量行求和，走 idx_buyer_time / idx_seller_time。
     * 绝不能写成 COUNT(*) FROM t_consult_message WHERE to_user_id=? AND is_read=0：
     * 那是一个随未读消息数线性变慢的热点查询，而红点是每次切页面都要刷的。
     */
    Long sumMyUnread(@Param("userId") Long userId);

    /** 关闭会话（任一方都可以） */
    int close(@Param("sessionId") Long sessionId);
}
