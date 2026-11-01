package com.skillhelper.service.client;

import com.skillhelper.common.message.MessageSendDto;
import com.skillhelper.common.result.Result;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName UserMessageClient.java
 */
/**
 * 调 skill-user 的内部接口投递站内消息。
 *
 * 【为什么消息统一由 skill-user 落库】
 * 消息的生产者横跨多个服务（技能审核结果、评价回复、咨询消息、订单状态、超时提醒），
 * 但消费者永远是「某个用户」。
 * 集中在用户域写有两个好处：
 *   1. 只有一处写库，不会出现「4 个库各存一份、前端要聚合查 4 次」；
 *   2. /user/** 在网关上已经配好路由，消息接口不需要再动网关配置。
 *
 * 【失败必须降级，不能让主流程失败】
 * 发通知这种行为是「锦上添花」：评价提交成功了但通知没发出去，
 * 顶多对方晚点自己发现；但如果因为通知失败把整个评价事务回滚了，
 * 那才是真的 bug。所以调用方一律 try/catch 吞掉异常并打日志，
 * 见各 Service 里的 notifyBestEffort 方法。
 */
@FeignClient(name = "skill-user", contextId = "userMessageClient",
        path = "/internal/message", url = "${skillhelper.user-service-url:}")
public interface UserMessageClient {

    /** 投递一条站内消息（同步落库，不走 MQ，保证「接口返回时消息已经能查到」） */
    @PostMapping("/send")
    Result<Void> send(@RequestBody MessageSendDto message);
}
