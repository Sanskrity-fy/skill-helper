package com.skillhelper.service.controller;

import com.skillhelper.common.result.Result;
import com.skillhelper.service.service.TSkillInfoService;
import com.skillhelper.service.vo.PageVo;
import com.skillhelper.service.vo.TSkillMarketVo;
import jakarta.annotation.Resource;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName TSkillMarketController.java
 */
/**
 * 技能市场（客户视角）。
 *
 * 为什么不并进 TSkillInfoController：
 * 那个类上有类级 @RequiresPermission("skill:publish")，而市场是客户浏览用的，
 * 客户没有、也不该有 skill:publish。注解没法在方法上"取消"类上的声明，
 * 所以单独开一个 Controller 才干净。
 *
 * 鉴权：不加权限码，但 Service 里要求登录（currentUserId()）——
 * 市场是登录后浏览并下单的场景，不该变成匿名可爬的公开接口。
 * 路径必须带 /service 前缀：网关 Path=/service/** 原样转发，不剥前缀。
 */
@RestController
@RequestMapping("/service/skill/market")
public class TSkillMarketController {

    @Resource
    private TSkillInfoService skillInfoService;

    /**
     * 技能市场分页。
     *
     * 只会返回 status = 1（上架）的技能，每行带：
     * 技能标题/描述/价格/封面、类目名、卖家手机号、卖家默认地址。
     *
     * @param pageNum    页码，不传按 1
     * @param pageSize   每页条数，不传按 12，上限 50
     * @param categoryId 可选：类目筛选（下拉框）
     * @param keyword    可选：技能标题模糊匹配
     * @param sort       可选：priceAsc 价格升序 / priceDesc 价格降序，其它值=默认（最新在前）
     */
    @GetMapping("/page")
    public Result<PageVo<TSkillMarketVo>> page(
            @RequestParam(value = "pageNum", required = false) Long pageNum,
            @RequestParam(value = "pageSize", required = false) Long pageSize,
            @RequestParam(value = "categoryId", required = false) Long categoryId,
            @RequestParam(value = "keyword", required = false) String keyword,
            @RequestParam(value = "sort", required = false) String sort) {
        return Result.success(skillInfoService.getMarketPage(pageNum, pageSize, categoryId, keyword, sort));
    }
}
