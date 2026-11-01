package com.skillhelper.user.service.impl;

import com.skillhelper.common.auth.UserContext;
import com.skillhelper.common.exception.BizException;
import com.skillhelper.common.message.MessageSendDto;
import com.skillhelper.common.result.ResultCode;
import com.skillhelper.user.entity.TMessage;
import com.skillhelper.user.mapper.TMessageMapper;
import com.skillhelper.user.service.TMessageService;
import com.skillhelper.user.vo.PageVo;
import com.skillhelper.user.vo.TMessageVo;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName TMessageServiceImpl.java
 */
@Slf4j
@Service
public class TMessageServiceImpl implements TMessageService {

    private static final long DEFAULT_PAGE_NUM = 1L;
    private static final long DEFAULT_PAGE_SIZE = 10L;
    private static final long MAX_PAGE_SIZE = 50L;

    /**
     * 消息类型 → 中文描述。
     *
     * 放在服务端而不是前端，原因很实际：这个映射会被多个页面用到
     * （消息列表、未读红点悬浮、消息详情），前端各写一份必然漏更新。
     * 新增消息类型时只改这里一处。
     */
    private static final Map<String, String> TYPE_DESC = Map.of(
            "ORDER_NEW", "新订单",
            "ORDER_STATUS", "订单状态",
            "ORDER_TIMEOUT", "订单提醒",
            "SKILL_AUDIT", "技能审核",
            "SKILL_STATUS", "技能状态",
            "CONSULT", "咨询消息",
            "COMMENT", "评价动态",
            "SYSTEM", "系统通知"
    );

    @Resource
    private TMessageMapper messageMapper;

    // ------------------------------------------------------------------
    // 用户侧
    // ------------------------------------------------------------------

    @Override
    public PageVo<TMessageVo> myPage(String msgType, boolean onlyUnread, Long pageNum, Long pageSize) {
        Long me = currentUserId();
        long num = (pageNum == null || pageNum < 1) ? DEFAULT_PAGE_NUM : pageNum;
        long size = (pageSize == null || pageSize < 1) ? DEFAULT_PAGE_SIZE : Math.min(pageSize, MAX_PAGE_SIZE);
        long offset = (num - 1) * size;
        String type = (msgType == null || msgType.isBlank()) ? null : msgType.trim();

        List<TMessageVo> records = messageMapper.selectPage(me, type, onlyUnread, offset, size);
        if (records == null) {
            records = List.of();
        }
        for (TMessageVo vo : records) {
            vo.setTypeDesc(TYPE_DESC.getOrDefault(vo.getMsgType(), vo.getMsgType()));
        }

        PageVo<TMessageVo> pageVo = new PageVo<>();
        pageVo.setRecords(records);
        pageVo.setTotal(messageMapper.selectTotal(me, type, onlyUnread));
        pageVo.setPageNum(num);
        pageVo.setPageSize(size);
        return pageVo;
    }

    @Override
    public Long unreadCount() {
        Long me = currentUserId();
        Long count = messageMapper.countUnread(me);
        return count == null ? 0L : count;
    }

    @Override
    public void markRead(Long messageId) {
        Long me = currentUserId();
        if (messageId == null) {
            throw new BizException(ResultCode.PARAM_ERROR.getCode(), "消息id不能为空");
        }
        // 影响 0 行的两种可能：消息不存在 / 不是我的 / 本来就是已读。
        // 前两种才该报错，第三种是幂等成功 —— 所以先查一次区分。
        if (messageMapper.markRead(messageId, me) > 0) {
            return;
        }
        TMessage exist = messageMapper.selectById(messageId);
        if (exist == null || !Objects.equals(exist.getUserId(), me)) {
            throw new BizException(ResultCode.NOT_FOUND.getCode(), "消息不存在");
        }
        // 已经是已读：静默成功。前端连点两次不该看到报错。
    }

    @Override
    public void markAllRead() {
        Long me = currentUserId();
        int rows = messageMapper.markAllRead(me);
        log.debug("全部标记已读: userId={}, 影响行数={}", me, rows);
    }

    @Override
    public void delete(Long messageId) {
        Long me = currentUserId();
        if (messageId == null) {
            throw new BizException(ResultCode.PARAM_ERROR.getCode(), "消息id不能为空");
        }
        if (messageMapper.logicDelete(messageId, me) == 0) {
            throw new BizException(ResultCode.NOT_FOUND.getCode(), "消息不存在或不属于你");
        }
    }

    // ------------------------------------------------------------------
    // 服务侧
    // ------------------------------------------------------------------

    @Override
    public void send(MessageSendDto dto) {
        // 内部接口没有用户身份，所以这里【不能】调 currentUserId()
        if (dto == null || dto.getUserId() == null) {
            throw new BizException(ResultCode.PARAM_ERROR.getCode(), "接收人不能为空");
        }
        if (dto.getTitle() == null || dto.getTitle().isBlank()) {
            // 没有标题的消息在列表里就是一行空白，用户点进去也不知道是什么，
            // 与其落一条废数据，不如让调用方在开发期就发现问题
            throw new BizException(ResultCode.PARAM_ERROR.getCode(), "消息标题不能为空");
        }
        if (dto.getMsgType() == null || dto.getMsgType().isBlank()) {
            throw new BizException(ResultCode.PARAM_ERROR.getCode(), "消息类型不能为空");
        }

        messageMapper.insert(dto);
        log.debug("站内消息已投递: userId={}, type={}, bizType={}, bizId={}",
                dto.getUserId(), dto.getMsgType(), dto.getBizType(), dto.getBizId());
    }

    private Long currentUserId() {
        Long userId = UserContext.getUserId();
        if (userId == null) {
            throw new BizException(ResultCode.IDENTITY_MISSING);
        }
        return userId;
    }
}
