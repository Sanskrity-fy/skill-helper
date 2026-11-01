package com.skillhelper.user.mapper;

import com.skillhelper.common.message.MessageSendDto;
import com.skillhelper.user.entity.TMessage;
import com.skillhelper.user.vo.TMessageVo;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName TMessageMapper.java
 */
/**
 * 站内消息 Mapper。
 *
 * 三条访问路径，各配一个索引：
 *   - 消息列表（全部）  → idx_user_time (user_id, create_time)
 *   - 未读列表          → idx_user_unread (user_id, is_read, create_time)
 *   - 未读总数          → idx_user_unread 的前两列
 *
 * 【未读数为什么用 COUNT 而不是冗余计数】
 * 与咨询会话不同：站内消息是「一次性通知」，同一个人通常只有个位数到几十条未读，
 * COUNT 走 idx_user_unread 只扫少量行，代价极小。
 * 而咨询是持续对话，单个会话能有上百条未读，才需要冗余计数。
 * 判断依据是「数据分布」，不是"要不要优化"这种主观感觉。
 */
@Mapper
public interface TMessageMapper {

    /** 投递一条消息（内部接口调用） */
    int insert(MessageSendDto dto);

    /** 我的消息分页 */
    List<TMessageVo> selectPage(@Param("userId") Long userId,
                                @Param("msgType") String msgType,
                                @Param("onlyUnread") boolean onlyUnread,
                                @Param("offset") Long offset,
                                @Param("pageSize") Long pageSize);

    Long selectTotal(@Param("userId") Long userId,
                     @Param("msgType") String msgType,
                     @Param("onlyUnread") boolean onlyUnread);

    /** 未读总数（导航红点） */
    Long countUnread(@Param("userId") Long userId);

    TMessage selectById(@Param("id") Long id);

    /** 单条标记已读：条件带 user_id + is_read=0，重复标记影响 0 行（幂等） */
    int markRead(@Param("id") Long id, @Param("userId") Long userId);

    /** 全部标记已读 */
    int markAllRead(@Param("userId") Long userId);

    /** 逻辑删除单条 */
    int logicDelete(@Param("id") Long id, @Param("userId") Long userId);
}
