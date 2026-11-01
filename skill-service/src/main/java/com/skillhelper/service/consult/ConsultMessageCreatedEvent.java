package com.skillhelper.service.consult;

import com.skillhelper.service.vo.TConsultMessageVo;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName ConsultMessageCreatedEvent.java
 */
/**
 * 「咨询消息已落库」的进程内事件。
 *
 * 【为什么不直接在 send() 里推送】
 * send() 是 @Transactional 的。如果在方法内直接推 SSE，
 * 消息会先于事务提交到达对方浏览器 —— 对方点进会话时调接口查历史，
 * 会发现自己刚收到的那条消息"不见了"，等事务提交后才出现。
 * 这个 bug 在低频操作下几乎测不出来，但一定会在演示时出现。
 *
 * 所以推送统一挂在 AFTER_COMMIT 上（见 ConsultPusher 的监听方法）：
 * 顺序永远是「落库 → 提交 → 推送」。
 *
 * 用 record 是因为它就是个不可变的消息信封，没有行为。
 */
public record ConsultMessageCreatedEvent(Long toUserId, TConsultMessageVo message) {
}
