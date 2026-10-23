package com.skillhelper.service.service;

import com.skillhelper.service.dto.TSkillInfoAddDto;
import com.skillhelper.service.dto.TSkillInfoAuditDto;
import com.skillhelper.service.dto.TSkillInfoUpdateDto;
import com.skillhelper.service.vo.PageVo;
import com.skillhelper.service.vo.TSkillInfoVo;
import com.skillhelper.service.vo.TSkillMarketVo;
import org.springframework.web.multipart.MultipartFile;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @create 2026-10-21 10:10
 * @project skill-helper
 * @fileName TSkillInfoService.java
 */
/**
 * 技能发布（卖家端）+ 技能审核（管理端）。
 *
 * 卖家侧方法都做两道校验，缺一不可：
 * 1. 角色：登录用户必须有 provider（卖家）角色；
 * 2. 归属：操作的技能必须属于登录用户本人（新增时 userId 由服务端写入）。
 *
 * 审核侧方法（auditSkill / getAuditPage）只要求登录，角色由 Controller 上的
 * skill:audit 权限码把关 —— 审核本来就要跨用户操作，不能套 provider + 归属。
 */
public interface TSkillInfoService {

    /** 发布技能：userId 取登录身份，status 固定 0 待审核 */
    void addSkill(TSkillInfoAddDto dto);

    /**
     * 修改自己的技能（部分更新）。
     *
     * status 受限：卖家只能做「上架 -> 下架」「下架 -> 重新提交审核」，
     * 不能把待审核直接置为上架（否则等于自己给自己审核）。
     */
    void updateSkill(TSkillInfoUpdateDto dto);

    /** 按 id 查自己的技能 */
    TSkillInfoVo getSkillById(Long id);

    /** 逻辑删除自己的技能（同时删除 OSS 封面图） */
    void deleteSkill(Long id);

    /** 逻辑恢复自己的技能 */
    void recoverSkill(Long id);

    /**
     * 分页查询自己的技能列表。
     *
     * @param pageNum    页码，null 或 &lt;1 按 1 处理
     * @param pageSize   每页条数，null 或 &lt;1 按 10 处理
     * @param categoryId 可选：按类目过滤
     * @param status     可选：按状态过滤（0 待审核 1 上架 2 下架）
     * @param keyword    可选：标题模糊匹配
     */
    PageVo<TSkillInfoVo> getSkillPage(Long pageNum, Long pageSize,
                                      Long categoryId, Integer status, String keyword);

    /** 上传技能封面到 OSS，返回可访问 url（目录 skill/cover） */
    String uploadCover(MultipartFile file);

    /* ================= 管理端：审核（skill:audit） ================= */

    /** 审核技能：1 通过(上架) / 2 驳回(下架) */
    void auditSkill(TSkillInfoAuditDto dto);

    /**
     * 分页查询待审核/全部技能（跨用户）。
     *
     * @param status 建议传 0（待审核）；传 null 则查全部
     */
    PageVo<TSkillInfoVo> getAuditPage(Long pageNum, Long pageSize,
                                      Long categoryId, Integer status, String keyword);

    /* ================= 客户端：技能市场（只读上架技能） ================= */

    /**
     * 技能市场分页：只返回 status = 1（上架）的技能，带类目名 + 卖家手机号/默认地址。
     *
     * 需要登录（客户下单前的浏览场景）；不需要权限码 —— 客户角色本身没有额外权限。
     *
     * @param sort priceAsc 价格升序 / priceDesc 价格降序 / 其它按上架时间倒序
     */
    PageVo<TSkillMarketVo> getMarketPage(Long pageNum, Long pageSize,
                                         Long categoryId, String keyword, String sort);

    /** 技能快照（内部接口给 order 服务下单校验用）：不存在抛 404 */
    com.skillhelper.common.skill.SkillSnapshotVo getSkillSnapshot(Long id);
}
