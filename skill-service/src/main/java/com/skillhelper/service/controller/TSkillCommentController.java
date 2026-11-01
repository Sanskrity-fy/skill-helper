package com.skillhelper.service.controller;

import com.skillhelper.common.auth.RequiresPermission;
import com.skillhelper.common.result.Result;
import com.skillhelper.service.dto.TSkillCommentHideDto;
import com.skillhelper.service.dto.TSkillCommentReplyDto;
import com.skillhelper.service.dto.TSkillCommentSubmitDto;
import com.skillhelper.service.service.TSkillCommentService;
import com.skillhelper.service.vo.PageVo;
import com.skillhelper.service.vo.TSellerStatVo;
import com.skillhelper.service.vo.TSkillCommentStatVo;
import com.skillhelper.service.vo.TSkillCommentVo;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName TSkillCommentController.java
 */
/**
 * 技能评价接口。
 *
 * 【为什么客户侧和服务商侧不做类级权限码】
 * 评价是「客户」干的，回复是「服务商」干的，两种身份都要用同一个 Controller。
 * 类级注解只能写一种权限码，硬要加就得拆成两个类，代价大于收益。
 * 所以这里只做登录校验（Service 里 UserContext 为空即抛 1006），
 * 「谁能回复哪条评价」这类当事人校验放在 Service ——
 * 权限码表达不了「你是这条评价的被评价人」。
 *
 * 唯一需要权限码的是管理端的列表与屏蔽接口：comment:manage。
 * 用方法级注解，只有管理员能调。
 *
 * 路径带 /service 前缀：网关路由 Path=/service/** 且未配 StripPrefix，原样转发。
 */
@RestController
@RequestMapping("/service/comment")
public class TSkillCommentController {

    @Resource
    private TSkillCommentService commentService;

    /* ==================== 客户侧 ==================== */

    /**
     * 提交评价（订单完成并确认收货后）。
     *
     * Postman: POST /service/comment/submit
     * body: { "orderNo":"SO2026...", "sellerUserId":2, "score":5,
     *         "commentContent":"交付很及时", "isAnonymous":0 }
     *
     * 【注意请求体里没有 skillId】
     * 它由订单服务按 (orderNo, sellerUserId) 查出来带给我们。
     * 允许前端传 skillId 的话，就可以把评价挂到没买过的技能上刷分。
     */
    @PostMapping("/submit")
    public Result<Long> submit(@RequestBody @Valid TSkillCommentSubmitDto dto) {
        return Result.success(commentService.submit(dto));
    }

    /**
     * 技能详情页的评价列表（只含展示中的评价）。
     *
     * Postman: GET /service/comment/skill/12?pageNum=1&pageSize=10&score=5
     * score 可选，传 5 就是「只看五星」，用于详情页的评价筛选标签。
     */
    @GetMapping("/skill/{skillId}")
    public Result<PageVo<TSkillCommentVo>> skillComments(
            @PathVariable("skillId") Long skillId,
            @RequestParam(value = "score", required = false) Integer score,
            @RequestParam(value = "pageNum", required = false) Long pageNum,
            @RequestParam(value = "pageSize", required = false) Long pageSize) {
        return Result.success(commentService.skillComments(skillId, score, pageNum, pageSize));
    }

    /**
     * 技能评分统计：平均分 + 条数 + 五星分布 + 好评率。
     *
     * Postman: GET /service/comment/skill/12/stat
     * 详情页顶部的「4.8 分 · 235 条评价 · 五星分布条形图」用这个接口。
     */
    @GetMapping("/skill/{skillId}/stat")
    public Result<TSkillCommentStatVo> skillStat(@PathVariable("skillId") Long skillId) {
        return Result.success(commentService.skillStat(skillId));
    }

    /**
     * 服务商收到的评价（服务商主页 / 服务商自己后台都走这个）。
     *
     * Postman: GET /service/comment/seller/2?pageNum=1&pageSize=10
     * 当 sellerUserId 等于当前登录用户时，未回复的评价会带 canReply=true。
     */
    @GetMapping("/seller/{sellerUserId}")
    public Result<PageVo<TSkillCommentVo>> sellerComments(
            @PathVariable("sellerUserId") Long sellerUserId,
            @RequestParam(value = "pageNum", required = false) Long pageNum,
            @RequestParam(value = "pageSize", required = false) Long pageSize) {
        return Result.success(commentService.sellerComments(sellerUserId, pageNum, pageSize));
    }

    /**
     * 服务商维度的统计（评分 / 完成率 / 累计收益 / 在售技能数）。
     *
     * Postman: GET /service/comment/seller/2/stat
     * 数据源是 t_seller_stat，与技能评分同事务维护，口径一致。
     *
     * 两个使用场景：服务商主页头部、服务商自己的收益统计面板。
     */
    @GetMapping("/seller/{sellerUserId}/stat")
    public Result<TSellerStatVo> sellerStat(@PathVariable("sellerUserId") Long sellerUserId) {
        return Result.success(commentService.sellerStat(sellerUserId));
    }

    /**
     * 我的评价（含被屏蔽的，带屏蔽原因让用户知道为什么不见了）。
     *
     * Postman: GET /service/comment/my?pageNum=1&pageSize=10
     */
    @GetMapping("/my")
    public Result<PageVo<TSkillCommentVo>> myComments(
            @RequestParam(value = "pageNum", required = false) Long pageNum,
            @RequestParam(value = "pageSize", required = false) Long pageSize) {
        return Result.success(commentService.myComments(pageNum, pageSize));
    }

    /* ==================== 服务商侧 ==================== */

    /**
     * 服务商回复评价。
     *
     * Postman: POST /service/comment/reply
     * body: { "commentId": 3, "replyContent": "感谢认可，后续有需要随时找我" }
     *
     * 用 POST 而不是 PUT：回复是一次「新建一条回复内容」的动作，
     * 而且只允许一次，PUT 的「替换」语义在这里不成立。
     */
    @PostMapping("/reply")
    public Result<Void> reply(@RequestBody @Valid TSkillCommentReplyDto dto) {
        commentService.reply(dto);
        return Result.success();
    }

    /* ==================== 管理端 ==================== */

    /**
     * 管理端评价列表（能看到所有状态，包括被屏蔽的原文与屏蔽理由）。
     *
     * Postman: GET /service/comment/admin/page?status=2&pageNum=1&pageSize=10
     *   status  可选：0待审核 1正常 2已屏蔽；不传查全部
     *   skillId / sellerUserId / orderNo / keyword 都是可选组合条件
     *
     * 需求③「查看用户评价内容与关联订单」—— orderNo 就是关联订单的业务主键。
     */
    @GetMapping("/admin/page")
    @RequiresPermission("comment:manage")
    public Result<PageVo<TSkillCommentVo>> adminPage(
            @RequestParam(value = "status", required = false) Integer status,
            @RequestParam(value = "skillId", required = false) Long skillId,
            @RequestParam(value = "sellerUserId", required = false) Long sellerUserId,
            @RequestParam(value = "orderNo", required = false) String orderNo,
            @RequestParam(value = "keyword", required = false) String keyword,
            @RequestParam(value = "pageNum", required = false) Long pageNum,
            @RequestParam(value = "pageSize", required = false) Long pageSize) {
        return Result.success(commentService.adminPage(status, skillId, sellerUserId,
                orderNo, keyword, pageNum, pageSize));
    }

    /**
     * 屏蔽 / 恢复评价。
     *
     * Postman: PUT /service/comment/admin/hide
     * body: { "commentId": 3, "hidden": true, "hideReason": "含站外联系方式" }
     *
     * 需求「对含违规信息的评价执行删除或屏蔽，删除须填写理由并保留原始记录」：
     * 这里只做「屏蔽」，status 改成 2 并记理由，**原文完整保留在库里**，
     * 不提供物理/逻辑删除接口 —— 删了之后用户申诉时无法自证。
     *
     * 用 PUT：这是对同一条评价的状态位反复设置（屏蔽 ↔ 恢复）。
     */
    @PutMapping("/admin/hide")
    @RequiresPermission("comment:manage")
    public Result<Void> hide(@RequestBody @Valid TSkillCommentHideDto dto) {
        commentService.hide(dto);
        return Result.success();
    }
}
