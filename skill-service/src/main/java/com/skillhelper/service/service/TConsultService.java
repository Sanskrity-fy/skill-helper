package com.skillhelper.service.service;

import com.skillhelper.service.dto.TConsultOpenDto;
import com.skillhelper.service.dto.TConsultSendDto;
import com.skillhelper.service.vo.PageVo;
import com.skillhelper.service.vo.TConsultMessageVo;
import com.skillhelper.service.vo.TConsultSessionVo;

import java.util.List;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName TConsultService.java
 */
/**
 * 需求方 ↔ 服务商的站内咨询。
 *
 * 【整体设计：三层，可独立降级】
 *
 *   ┌──────────────────────────────────────────────┐
 *   │ 实时层（可选）  SSE 推送 / TConsultSseController │  ← 挂了也不影响业务
 *   ├──────────────────────────────────────────────┤
 *   │ 接口层（必做）  open / send / pull / read ...   │  ← 功能完整性靠这一层
 *   ├──────────────────────────────────────────────┤
 *   │ 存储层         会话表 + 消息表                  │
 *   └──────────────────────────────────────────────┘
 *
 * 关键取舍：**推送永不承担送达保证**。
 * 消息先落库，推送只是"让对方更快看到"的加速通道。
 * 客户端连上（或重连）后一律按 lastMsgId 拉增量补齐，
 * 所以 SSE 整条链路坏掉，功能依然完整 —— 只是有 3~5 秒感知延迟。
 *
 * 【未读数的两个来源】
 * 咨询未读来自本模块（会话表冗余计数）；
 * 站内消息未读来自 skill-user。前端导航红点 = 两者之和，
 * 故意不合并成一张表：它们生命周期不同（咨询要能跳到会话，消息要能跳到订单）。
 */
public interface TConsultService {

    /**
     * 打开（或创建）会话。
     *
     * 幂等：同一对用户永远只有一个会话（uk_session 保证）。
     * 从技能详情页点「咨询」时带上 skillId，会话上方会显示该技能卡片。
     *
     * firstMessage 非空时顺带把首条消息发出去，省掉一次往返。
     */
    TConsultSessionVo open(TConsultOpenDto dto);

    /**
     * 发送消息。
     *
     * 流程：权限校验 → 内容风控脱敏 → 落库 → 更新会话摘要与对方未读数
     *       → 事务提交后 SSE 推送。
     *
     * @return 落库后的消息（带 id 与真实时间），前端用它替换本地乐观插入的临时消息
     */
    TConsultMessageVo send(TConsultSendDto dto);

    /** 我的会话列表（按最后消息时间倒序，含未读数） */
    PageVo<TConsultSessionVo> mySessions(Long pageNum, Long pageSize);

    /**
     * 拉增量：id 大于 afterId 的消息（时间正序）。
     *
     * 两个场景共用它：
     *   1. 首次进入会话（afterId 传 0）；
     *   2. SSE 断线重连后补齐断线期间漏掉的消息。
     * 有这个接口，推送通道才敢"不可靠"。
     */
    List<TConsultMessageVo> pull(Long sessionId, Long afterId, Long size);

    /**
     * 往上翻历史：id 小于 beforeId 的最近 N 条（时间正序返回）。
     *
     * beforeId 传 null 等价于「最新的 N 条」。
     * 用游标而不是 offset，避免新消息插入导致翻页重复。
     */
    List<TConsultMessageVo> history(Long sessionId, Long beforeId, Long size);

    /**
     * 标记会话已读。
     *
     * 两件事一起做，缺一不可：
     *   1. 消息表：该会话里发给我的未读全部置已读；
     *   2. 会话表：我这边的未读计数清零。
     * 只做其一会导致「消息已读但红点还在」或「红点没了但消息还是未读」。
     */
    void markRead(Long sessionId);

    /** 我的咨询未读总数（导航红点的一部分） */
    Long unreadTotal();
}
