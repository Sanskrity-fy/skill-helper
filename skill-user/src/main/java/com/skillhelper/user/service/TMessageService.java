package com.skillhelper.user.service;

import com.skillhelper.common.message.MessageSendDto;
import com.skillhelper.user.vo.PageVo;
import com.skillhelper.user.vo.TMessageVo;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName TMessageService.java
 */
/**
 * 站内消息。
 *
 * 【两类调用者，两套方法】
 *   - 用户侧（TMessageController，/user/message/**）：查列表、看未读、标记已读；
 *   - 服务侧（TInternalMessageController，/internal/message/send）：别的服务投递消息。
 *
 * 两套方法放在同一个 Service，是因为它们操作的是同一张表、同一套语义；
 * 分成两个 Service 反而会让"未读数的口径"出现两份实现。
 */
public interface TMessageService {

    /* ================= 用户侧 ================= */

    /**
     * 我的消息分页。
     *
     * @param msgType    可选：按类型过滤（ORDER_STATUS / SKILL_AUDIT / CONSULT / COMMENT ...）
     * @param onlyUnread true 只看未读
     */
    PageVo<TMessageVo> myPage(String msgType, boolean onlyUnread, Long pageNum, Long pageSize);

    /** 未读总数（导航红点） */
    Long unreadCount();

    /** 单条标记已读（幂等：已读的再标一次不报错） */
    void markRead(Long messageId);

    /** 全部标记已读 */
    void markAllRead();

    /** 逻辑删除单条 */
    void delete(Long messageId);

    /* ================= 服务侧 ================= */

    /**
     * 投递一条消息（内部接口调用）。
     *
     * 参数校验刻意宽松但必要：userId 为空、标题为空的消息落库也没有任何价值，
     * 只会变成一条用户点进去一脸问号的空行。
     */
    void send(MessageSendDto dto);
}
