package com.skillhelper.user.service.impl;

import com.skillhelper.common.auth.UserContext;
import com.skillhelper.common.exception.BizException;
import com.skillhelper.common.result.ResultCode;
import com.skillhelper.user.auth.DbPermissionProvider;
import com.skillhelper.user.dto.NoticeSaveDto;
import com.skillhelper.user.entity.TNotice;
import com.skillhelper.user.mapper.TNoticeMapper;
import com.skillhelper.user.mapper.TNoticeReadMapper;
import com.skillhelper.user.service.TNoticeService;
import com.skillhelper.user.vo.NoticeVo;
import com.skillhelper.user.vo.PageVo;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName TNoticeServiceImpl.java
 */

/**
 * 公告服务实现。
 *
 * 三个状态的含义（0 草稿 / 1 已发布 / 2 已下线）直接体现在写操作上：
 *   保存：只能落成草稿或已发布，不允许一次调用直接置为「已下线」——
 *         下线要同时写下线时间，必须走 offline() 这一条路径，否则会出现
 *         「状态是下线的但 offline_time 是空」这种自相矛盾的数据。
 *   发布：写 publish_time（已有则保留，编辑老公告不会把它的日期刷成今天）。
 *   下线：写 offline_time。
 */
@Slf4j
@Service
public class TNoticeServiceImpl implements TNoticeService {

    /** 单页上限，防止前端传 pageSize=100000 把库拖垮 */
    private static final long MAX_PAGE_SIZE = 100L;

    private final TNoticeMapper noticeMapper;
    private final TNoticeReadMapper noticeReadMapper;
    private final DbPermissionProvider permissionProvider;

    public TNoticeServiceImpl(TNoticeMapper noticeMapper,
                              TNoticeReadMapper noticeReadMapper,
                              DbPermissionProvider permissionProvider) {
        this.noticeMapper = noticeMapper;
        this.noticeReadMapper = noticeReadMapper;
        this.permissionProvider = permissionProvider;
    }

    // ==================================================================================
    // 用户端
    // ==================================================================================

    @Override
    public List<NoticeVo> listUnreadForCurrentUser(int limit) {
        Long userId = requireLogin();
        List<String> roles = currentRoles(userId);
        List<NoticeVo> list = noticeMapper.selectUnread(userId, roles, limit <= 0 ? 5 : limit);
        return decorate(list);
    }

    @Override
    public long countUnreadForCurrentUser() {
        Long userId = requireLogin();
        return noticeMapper.countUnread(userId, currentRoles(userId));
    }

    @Override
    public void markRead(List<Long> noticeIds) {
        Long userId = requireLogin();
        List<Long> ids = noticeIds == null ? List.of() : noticeIds.stream()
                .filter(id -> id != null && id > 0)
                .distinct()
                .toList();

        if (!ids.isEmpty()) {
            noticeReadMapper.insertIgnoreBatch(userId, ids);
            return;
        }

        /*
         * 不传 id = 全部标为已读。
         *
         * 实现方式是「先查出当前所有未读的 id 再批量写」，而不是
         * 「INSERT ... SELECT 所有已发布公告」——后者会把用户本来不该看到的公告
         * （其它角色专属、或已下线的）也写成已读，将来这些公告改成对他可见时，
         * 他会因为「早被标成已读」而永远收不到弹窗。
         */
        List<NoticeVo> unread = noticeMapper.selectUnread(userId, currentRoles(userId), 200);
        List<Long> unreadIds = new ArrayList<>(unread.size());
        unread.forEach(vo -> {
            if (vo.getId() != null) {
                unreadIds.add(vo.getId());
            }
        });
        if (!unreadIds.isEmpty()) {
            noticeReadMapper.insertIgnoreBatch(userId, unreadIds);
        }
    }

    @Override
    public PageVo<NoticeVo> pageForCurrentUser(Long pageNum, Long pageSize) {
        Long userId = requireLogin();
        long num = pageNum == null || pageNum < 1 ? 1L : pageNum;
        long size = pageSize == null || pageSize < 1 ? 10L : Math.min(pageSize, MAX_PAGE_SIZE);
        List<String> roles = currentRoles(userId);

        PageVo<NoticeVo> pageVo = new PageVo<>();
        pageVo.setRecords(decorate(noticeMapper.selectPageForUser(userId, roles, (num - 1) * size, size)));
        pageVo.setTotal(noticeMapper.countForUser(userId, roles));
        pageVo.setPageNum(num);
        pageVo.setPageSize(size);
        return pageVo;
    }

    // ==================================================================================
    // 管理端
    // ==================================================================================

    @Override
    public PageVo<NoticeVo> pageForAdmin(Long pageNum, Long pageSize, String keyword, Integer status) {
        long num = pageNum == null || pageNum < 1 ? 1L : pageNum;
        long size = pageSize == null || pageSize < 1 ? 10L : Math.min(pageSize, MAX_PAGE_SIZE);
        String kw = keyword == null || keyword.isBlank() ? null : keyword.trim();

        PageVo<NoticeVo> pageVo = new PageVo<>();
        pageVo.setRecords(decorate(noticeMapper.selectPageForAdmin(kw, status, (num - 1) * size, size)));
        pageVo.setTotal(noticeMapper.countForAdmin(kw, status));
        pageVo.setPageNum(num);
        pageVo.setPageSize(size);
        return pageVo;
    }

    @Override
    public Long save(NoticeSaveDto dto) {
        Integer status = dto.getStatus() == null ? 0 : dto.getStatus();
        if (status != 0 && status != 1) {
            throw new BizException(ResultCode.PARAM_ERROR.getCode(),
                    "保存时只能选择「存草稿」或「立即发布」；下线请使用下线操作");
        }

        TNotice entity = dto.getId() == null ? new TNotice() : noticeMapper.selectById(dto.getId());
        if (entity == null || (entity.getIsDeleted() != null && entity.getIsDeleted() == 1)) {
            throw new BizException(ResultCode.NOT_FOUND.getCode(), "公告不存在或已删除");
        }

        entity.setTitle(dto.getTitle().trim());
        entity.setContent(dto.getContent());
        entity.setNoticeType(dto.getNoticeType() == null ? 1 : dto.getNoticeType());
        entity.setTargetRole(dto.getTargetRole() == null || dto.getTargetRole().isBlank()
                ? "ALL" : dto.getTargetRole().trim());
        entity.setIsPopup(dto.getIsPopup() == null ? 1 : dto.getIsPopup());
        entity.setStatus(status);

        /*
         * 发布时间只在「第一次变为已发布」时写入。
         * 编辑一条已发布的公告时，它的发布日期不该被刷成今天 ——
         * 否则用户会以为这是一条新公告（历史列表按 publish_time 排序，
         * 改个错别字就把它顶到最前面，非常误导）。
         */
        if (status == 1 && entity.getPublishTime() == null) {
            entity.setPublishTime(LocalDateTime.now());
        }
        if (status == 1) {
            // 重新发布时清掉下线时间，避免「已发布但 offline_time 有值」的矛盾状态
            entity.setOfflineTime(null);
        }

        if (entity.getId() == null) {
            entity.setOperatorId(UserContext.getUserId());
            entity.setIsDeleted(0);
            noticeMapper.insert(entity);
        } else {
            noticeMapper.updateById(entity);
        }
        log.info("公告已保存: id={}, status={}, targetRole={}",
                entity.getId(), entity.getStatus(), entity.getTargetRole());
        return entity.getId();
    }

    @Override
    public void publish(Long id) {
        TNotice notice = requireNotice(id);
        TNotice patch = new TNotice();
        patch.setId(notice.getId());
        patch.setStatus(1);
        patch.setPublishTime(notice.getPublishTime() == null ? LocalDateTime.now() : notice.getPublishTime());
        patch.setOfflineTime(null);
        noticeMapper.updateById(patch);
        log.info("公告已发布: id={}, title={}", id, notice.getTitle());
    }

    @Override
    public void offline(Long id) {
        TNotice notice = requireNotice(id);
        TNotice patch = new TNotice();
        patch.setId(notice.getId());
        patch.setStatus(2);
        patch.setOfflineTime(LocalDateTime.now());
        noticeMapper.updateById(patch);
        log.info("公告已下线: id={}, title={}", id, notice.getTitle());
    }

    @Override
    public void remove(Long id) {
        TNotice notice = requireNotice(id);
        TNotice patch = new TNotice();
        patch.setId(notice.getId());
        patch.setIsDeleted(1);
        noticeMapper.updateById(patch);
        log.info("公告已删除: id={}, title={}", id, notice.getTitle());
    }

    // ==================================================================================
    // 内部
    // ==================================================================================

    private Long requireLogin() {
        Long userId = UserContext.getUserId();
        if (userId == null) {
            throw new BizException(ResultCode.IDENTITY_MISSING);
        }
        return userId;
    }

    /**
     * 当前用户的角色码。
     *
     * 取不到角色时返回空列表而不是抛异常：公告是「进入系统后的附加信息」，
     * 不该因为它把整个页面卡住。空列表的语义是「只能看 ALL 的公告」，
     * 对普通会员（user 角色）来说本来就是正确结果。
     */
    private List<String> currentRoles(Long userId) {
        try {
            var roles = permissionProvider.getRoleCodes(userId);
            return roles == null ? List.of() : new ArrayList<>(roles);
        } catch (Exception e) {
            log.warn("查询用户角色失败，公告可见范围退化为 ALL: userId={}, err={}", userId, e.getMessage());
            return List.of();
        }
    }

    private TNotice requireNotice(Long id) {
        if (id == null) {
            throw new BizException(ResultCode.PARAM_ERROR.getCode(), "公告 id 不能为空");
        }
        TNotice notice = noticeMapper.selectById(id);
        if (notice == null || (notice.getIsDeleted() != null && notice.getIsDeleted() == 1)) {
            throw new BizException(ResultCode.NOT_FOUND.getCode(), "公告不存在或已删除");
        }
        return notice;
    }

    /** 补齐类型名与状态名，前端直接展示 */
    private List<NoticeVo> decorate(List<NoticeVo> list) {
        if (list == null || list.isEmpty()) {
            return List.of();
        }
        list.forEach(vo -> {
            vo.setNoticeTypeLabel(typeLabel(vo.getNoticeType()));
            vo.setStatusLabel(statusLabel(vo.getStatus()));
        });
        return list;
    }

    private static String typeLabel(Integer type) {
        if (type == null) {
            return "系统公告";
        }
        return switch (type) {
            case 2 -> "活动通知";
            case 3 -> "维护通知";
            default -> "系统公告";
        };
    }

    private static String statusLabel(Integer status) {
        if (status == null) {
            return "未知";
        }
        return switch (status) {
            case 1 -> "已发布";
            case 2 -> "已下线";
            default -> "草稿";
        };
    }
}
