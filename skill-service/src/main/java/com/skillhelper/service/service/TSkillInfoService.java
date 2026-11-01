package com.skillhelper.service.service;

import com.skillhelper.common.skill.SkillSnapshotVo;
import com.skillhelper.service.dto.TSkillInfoAddDto;
import com.skillhelper.service.dto.TSkillInfoAuditDto;
import com.skillhelper.service.dto.TSkillInfoUpdateDto;
import com.skillhelper.service.vo.PageVo;
import com.skillhelper.service.vo.TSkillAuditLogVo;
import com.skillhelper.service.vo.TSkillDetailVo;
import com.skillhelper.service.vo.TSkillInfoVo;
import com.skillhelper.service.vo.TSkillMarketVo;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @create 2026-10-21 10:10
 * @project skill-helper
 * @fileName TSkillInfoService.java
 */
/**
 * 技能发布（卖家端）+ 技能审核（管理端）+ 技能市场（客户端）。
 *
 * 卖家侧方法都做两道校验，缺一不可：
 * 1. 角色：登录用户必须有 provider（卖家）角色；
 * 2. 归属：操作的技能必须属于登录用户本人（新增时 userId 由服务端写入）。
 *
 * 审核侧方法（auditSkill / getAuditPage / getAuditTrail）只要求登录，
 * 角色由 Controller 上的 skill:audit 权限码把关 ——
 * 审核本来就要跨用户操作，不能套 provider + 归属。
 *
 * 【optimize_v2】状态机从 3 态扩到 4 态（新增 3=审核驳回），
 * 并且每次状态变更都会写一条 t_skill_audit_log，
 * 这样「驳回 → 改 → 重提 → 通过」的完整链路才能追溯（需求③）。
 */
public interface TSkillInfoService {

    /** 发布技能：userId 取登录身份，status 固定 0 待审核，并记一条 SUBMIT 流水 */
    void addSkill(TSkillInfoAddDto dto);

    /**
     * 修改自己的技能（部分更新）。
     *
     * status 受限，卖家只能做这三种迁移：
     *   1 上架   -> 2 已下架     （主动下架）
     *   2 已下架 -> 0 待审核     （重新提交审核）
     *   3 驳回   -> 0 待审核     （改完内容重提，同时清空 reject_reason）
     * 直接改成 1(上架) 会被拒绝 —— 上架只能由管理端 skill:audit 产生。
     */
    void updateSkill(TSkillInfoUpdateDto dto);

    /** 按 id 查自己的技能（含驳回理由，卖家据此改内容） */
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
     * @param status     可选：按状态过滤（0待审核 1通过 2下架 3驳回）
     * @param keyword    可选：标题模糊匹配
     */
    PageVo<TSkillInfoVo> getSkillPage(Long pageNum, Long pageSize,
                                      Long categoryId, Integer status, String keyword);

    /** 上传技能封面到 OSS，返回可访问 url（目录 skill/cover） */
    String uploadCover(MultipartFile file);

    /* ================= 管理端：审核（skill:audit） ================= */

    /**
     * 审核技能。
     *
     * @param dto.status 1 通过(上架) / 2 强制下架 / 3 驳回
     *                   驳回与强制下架必须带 rejectReason，通过时理由会被清空
     */
    void auditSkill(TSkillInfoAuditDto dto);

    /**
     * 分页查询待审核/全部技能（跨用户）。
     *
     * @param status 建议传 0（待审核）；传 null 则查全部；
     *               需求要求「可按状态查询已上架、已下架、驳回的记录」，所以 1/2/3 都能传
     */
    PageVo<TSkillInfoVo> getAuditPage(Long pageNum, Long pageSize,
                                      Long categoryId, Integer status, String keyword);

    /**
     * 某个技能的审核流水（时间正序，前端直接渲成时间轴）。
     *
     * 需求「实现审核过程可追溯」的落地点：
     * 只看 t_skill_info.status 只能知道「现在怎样」，
     * 看不到「中间被驳回过一次、理由是封面含二维码」。
     */
    List<TSkillAuditLogVo> getAuditTrail(Long skillId);

    /* ================= 客户端：技能市场（只读上架技能） ================= */

    /**
     * 技能市场分页：只返回 status = 1 且【类目启用】的技能，
     * 带类目名 + 成交笔数 + 评分 + 卖家手机号（已脱敏）/默认地址。
     *
     * 需要登录（客户下单前的浏览场景）；不需要权限码 —— 客户角色本身没有额外权限。
     *
     * @param sort priceAsc 价格升序 / priceDesc 价格降序 /
     *             salesDesc 销量降序 / ratingDesc 评分降序 / 其它按上架时间倒序
     */
    PageVo<TSkillMarketVo> getMarketPage(Long pageNum, Long pageSize,
                                         Long categoryId, String keyword, String sort);

    /**
     * 技能详情（客户视角，需求①③）。
     *
     * 返回封面、描述、交付三要素、单价、服务商信息（手机号已脱敏）、
     * 当前用户是否已收藏、服务商评分与在售技能数。
     *
     * 同样要求 status = 1 且类目启用 —— 详情页可以直敲 URL，
     * 只在列表过滤等于允许绕过下架。
     */
    TSkillDetailVo getMarketDetail(Long id);

    /** 服务商主页：TA 的全部在售技能（需求③「进入服务商主页查看其全部在售技能」） */
    PageVo<TSkillMarketVo> getSellerSkillPage(Long sellerUserId, Long pageNum, Long pageSize);

    /* ================= 内部接口 ================= */

    /** 技能快照（内部接口给 order 服务下单校验用）：不存在抛 404 */
    SkillSnapshotVo getSkillSnapshot(Long id);

    /**
     * 成交笔数回写（内部接口，order 服务在子单流转到 FINISHED 时调用）。
     *
     * 为什么不让 order 服务直接 UPDATE t_skill_info：
     * 那是跨库写，order_db 的连接写不到 skill_db。只能走内部 HTTP 接口。
     * delta 允许为负（退款场景），SQL 里用 GREATEST 兜住负数。
     */
    void addSalesCount(Long skillId, Integer delta);
}
