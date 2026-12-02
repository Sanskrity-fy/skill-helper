package com.skillhelper.user.controller;

import com.skillhelper.common.auth.RequiresPermission;
import com.skillhelper.common.result.Result;
import com.skillhelper.common.utils.ResultUtil;
import com.skillhelper.user.dto.NoticeSaveDto;
import com.skillhelper.user.service.TNoticeService;
import com.skillhelper.user.vo.NoticeVo;
import com.skillhelper.user.vo.PageVo;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName TNoticeController.java
 */

/**
 * 系统公告接口。
 *
 * 路径分两段，一眼能看出哪些是给普通登录用户、哪些是管理端：
 *   /user/notice/**        —— 已登录用户（买家 / 卖家 / 管理员都能调），按自己的角色过滤
 *   /user/notice/admin/**  —— 需要 notice:manage 权限
 *
 * 为什么不做成 /notice/**：网关只路由 /user、/service、/order、/pay、/rag 这几个前缀，
 * 新开一个前缀就要改网关路由 + CORS + 白名单，为一个模块不值得。
 * 挂在 /user 下面还有个附带好处：登录态、X-User-Id 注入这些既有能力直接复用。
 */
@Slf4j
@RestController
@RequestMapping("/user/notice")
public class TNoticeController {

    @Resource
    private TNoticeService noticeService;

    // ==================================================================================
    // 用户端
    // ==================================================================================

    /**
     * 当前用户未读、且允许弹窗的公告。
     *
     * 前端在进入系统后调这个：返回非空就弹窗，弹窗关闭时调 /read 标记已读。
     * 这样同一条公告只会打扰用户一次。
     *
     * @param limit 最多返回几条，默认 5
     */
    @GetMapping("/unread")
    public Result<List<NoticeVo>> unread(@RequestParam(value = "limit", defaultValue = "5") int limit) {
        return ResultUtil.success(noticeService.listUnreadForCurrentUser(limit));
    }

    /** 未读数量（右上角「公告」按钮的小红点） */
    @GetMapping("/unread/count")
    public Result<Long> unreadCount() {
        return ResultUtil.success(noticeService.countUnreadForCurrentUser());
    }

    /**
     * 标记已读。
     *
     * 传 id 数组表示标记指定的几条；传空或不传表示「当前所有未读，别再提醒」。
     * 后者是弹窗「我知道了」按钮用的：前端不必先查有哪些未读。
     */
    @PostMapping("/read")
    public Result<Void> markRead(@RequestBody(required = false) List<Long> noticeIds) {
        noticeService.markRead(noticeIds);
        return ResultUtil.success();
    }

    /** 历史公告（含日期与已读状态），买家/卖家都能翻 */
    @GetMapping("/page")
    public Result<PageVo<NoticeVo>> page(
            @RequestParam(value = "pageNum", defaultValue = "1") Long pageNum,
            @RequestParam(value = "pageSize", defaultValue = "10") Long pageSize) {
        return ResultUtil.success(noticeService.pageForCurrentUser(pageNum, pageSize));
    }

    // ==================================================================================
    // 管理端
    // ==================================================================================

    /** 管理端列表：含草稿与已下线，可按标题/正文关键词与状态过滤 */
    @GetMapping("/admin/page")
    @RequiresPermission("notice:manage")
    public Result<PageVo<NoticeVo>> adminPage(
            @RequestParam(value = "pageNum", defaultValue = "1") Long pageNum,
            @RequestParam(value = "pageSize", defaultValue = "10") Long pageSize,
            @RequestParam(value = "keyword", required = false) String keyword,
            @RequestParam(value = "status", required = false) Integer status) {
        return ResultUtil.success(noticeService.pageForAdmin(pageNum, pageSize, keyword, status));
    }

    /**
     * 新增或编辑公告。
     * body.status：0 存草稿 / 1 立即发布；不传默认存草稿。
     */
    @PostMapping("/admin/save")
    @RequiresPermission("notice:manage")
    public Result<Long> save(@RequestBody @Valid NoticeSaveDto dto) {
        return ResultUtil.success(noticeService.save(dto));
    }

    /** 发布（草稿 → 已发布） */
    @PutMapping("/admin/{id}/publish")
    @RequiresPermission("notice:manage")
    public Result<Void> publish(@PathVariable("id") Long id) {
        noticeService.publish(id);
        return ResultUtil.success();
    }

    /** 下线（已发布 → 已下线）：公告不再出现在用户端，但记录保留可追溯 */
    @PutMapping("/admin/{id}/offline")
    @RequiresPermission("notice:manage")
    public Result<Void> offline(@PathVariable("id") Long id) {
        noticeService.offline(id);
        return ResultUtil.success();
    }

    /** 删除（逻辑删除） */
    @DeleteMapping("/admin/{id}")
    @RequiresPermission("notice:manage")
    public Result<Void> remove(@PathVariable("id") Long id) {
        noticeService.remove(id);
        return ResultUtil.success();
    }
}
