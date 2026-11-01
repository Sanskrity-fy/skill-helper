package com.skillhelper.service.controller;

import com.skillhelper.common.auth.RequiresPermission;
import com.skillhelper.common.result.Result;
import com.skillhelper.service.dto.TSkillInfoAddDto;
import com.skillhelper.service.dto.TSkillInfoAuditDto;
import com.skillhelper.service.dto.TSkillInfoUpdateDto;
import com.skillhelper.service.service.TSkillInfoService;
import com.skillhelper.service.vo.PageVo;
import com.skillhelper.service.vo.TSkillAuditLogVo;
import com.skillhelper.service.vo.TSkillInfoVo;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @create 2026-10-21 10:15
 * @project skill-helper
 * @fileName TSkillInfoController.java
 */
/**
 * 技能发布接口（卖家端）。
 *
 * 两层校验，都在服务端，客户端无法绕过：
 * 1. 角色：类级 @RequiresPermission("skill:publish") —— 该权限码在 user_db 里只授给 provider 角色；
 *    同时 Service 里还会显式判断角色码 provider，避免权限数据没初始化时被误放行。
 * 2. 归属：userId 一律取自登录身份（UserContext），DTO 不接受 userId；
 *    update/delete/recover 的 SQL 条件里也带 user_id，只能动自己的数据。
 *
 * 路径带 /service 前缀：网关路由 Path=/service/** 且未配 StripPrefix，原样转发。
 */
@RestController
@RequestMapping("/service/skill")
@RequiresPermission("skill:publish")
public class TSkillInfoController {

    @Resource
    private TSkillInfoService skillInfoService;

    /**
     * 发布技能（status 固定为 0 待审核）
     */
    @PostMapping("/add")
    public Result<Void> addSkill(@RequestBody @Valid TSkillInfoAddDto dto) {
        skillInfoService.addSkill(dto);
        return Result.success();
    }

    /**
     * 修改自己的技能（部分更新，只传要改的字段）
     */
    @PutMapping("/update")
    public Result<Void> updateSkill(@RequestBody @Valid TSkillInfoUpdateDto dto) {
        skillInfoService.updateSkill(dto);
        return Result.success();
    }

    /**
     * 查自己的某个技能
     */
    @GetMapping("/{id}")
    public Result<TSkillInfoVo> getSkillById(@PathVariable("id") Long id) {
        return Result.success(skillInfoService.getSkillById(id));
    }

    /**
     * 逻辑删除自己的技能（同时清理 OSS 封面）
     */
    @DeleteMapping("/{id}")
    public Result<Void> deleteSkill(@PathVariable("id") Long id) {
        skillInfoService.deleteSkill(id);
        return Result.success();
    }

    /**
     * 逻辑恢复自己的技能
     *
     * 用 PUT 而不是 GET：这个接口会改数据，GET 会被浏览器预取/爬虫/误点链接触发。
     */
    @PutMapping("/recover/{id}")
    public Result<Void> recoverSkill(@PathVariable("id") Long id) {
        skillInfoService.recoverSkill(id);
        return Result.success();
    }

    /**
     * 分页查询自己的技能列表。
     *
     * categoryId / status / keyword 都是可选条件；结果永远被限制在当前登录用户名下。
     */
    @GetMapping("/page")
    public Result<PageVo<TSkillInfoVo>> getSkillPage(
            @RequestParam("pageNum") Long pageNum,
            @RequestParam("pageSize") Long pageSize,
            @RequestParam(value = "categoryId", required = false) Long categoryId,
            @RequestParam(value = "status", required = false) Integer status,
            @RequestParam(value = "keyword", required = false) String keyword) {
        PageVo<TSkillInfoVo> pageVo = skillInfoService.getSkillPage(pageNum, pageSize, categoryId, status, keyword);
        return Result.success(pageVo);
    }

    /**
     * 上传技能封面图（OSS）。
     *
     * Postman: POST /service/skill/uploadCover
     *          Body: form-data，key=file，选一张 5MB 以内的图片
     * 返回的 url 直接填到 add/update 的 coverImg 字段。
     */
    @PostMapping("/uploadCover")
    public Result<String> uploadCover(@RequestParam("file") MultipartFile file) {
        return Result.success(skillInfoService.uploadCover(file));
    }

    /* ==================== 管理端：审核（skill:audit） ==================== */

    /**
     * 审核技能：body = { id, status }，status 1 通过(上架) / 2 驳回(下架)。
     *
     * 方法级注解会覆盖类级注解（AuthInterceptor 先取方法注解），
     * 所以这里的权限码是 skill:audit 而不是类上的 skill:publish ——
     * 审核是运营动作，卖家即使有 skill:publish 也调不动。
     */
    @PutMapping("/audit")
    @RequiresPermission("skill:audit")
    public Result<Void> auditSkill(@RequestBody @Valid TSkillInfoAuditDto dto) {
        skillInfoService.auditSkill(dto);
        return Result.success();
    }

    /**
     * 待审核/全部技能分页（管理端，跨用户）。
     *
     * 卖家侧的 /page 永远被限制在自己名下，管理端要看全平台的待审核技能，
     * 只能另开一个接口，并且它不能用 provider 角色去卡（管理员通常不是卖家）。
     */
    @GetMapping("/audit/page")
    @RequiresPermission("skill:audit")
    public Result<PageVo<TSkillInfoVo>> getAuditPage(
            @RequestParam("pageNum") Long pageNum,
            @RequestParam("pageSize") Long pageSize,
            @RequestParam(value = "categoryId", required = false) Long categoryId,
            @RequestParam(value = "status", required = false) Integer status,
            @RequestParam(value = "keyword", required = false) String keyword) {
        return Result.success(skillInfoService.getAuditPage(pageNum, pageSize, categoryId, status, keyword));
    }

    /**
     * 某个技能的审核流水（需求：实现审核过程可追溯）。
     *
     * Postman: GET /service/skill/audit/trail/12
     * 返回时间正序的流水列表，前端直接渲成时间轴：
     *   提交审核 → 审核驳回（理由：封面含二维码）→ 重新提交审核 → 审核通过
     *
     * 只看 t_skill_info.status 是看不到中间那次的 ——
     * 它只保留「现在怎样」，一旦后来通过了，中间那次驳回就彻底消失。
     *
     * 路径写成 /audit/trail/{skillId} 而不是 /{id}/audit 是为了留在 /audit 前缀下，
     * 与上面的审核列表在权限和管理端语义上保持一致。
     */
    @GetMapping("/audit/trail/{skillId}")
    @RequiresPermission("skill:audit")
    public Result<List<TSkillAuditLogVo>> getAuditTrail(@PathVariable("skillId") Long skillId) {
        return Result.success(skillInfoService.getAuditTrail(skillId));
    }
}
