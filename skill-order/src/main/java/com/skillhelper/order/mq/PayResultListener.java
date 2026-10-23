package com.skillhelper.order.mq;

import com.skillhelper.common.mq.PayMqConstants;
import com.skillhelper.common.mq.PayResultMessage;
import com.skillhelper.order.service.OrderService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName PayResultListener.java
 */
/**
 * 支付结果消费者：收到 MQ 消息后改订单状态。
 *
 * 三个关键点：
 * 1. 幂等：真正的去重靠 SQL 的「带前置状态的条件 UPDATE」，重复消息只会影响 0 行，这里不额外加锁；
 * 2. 不让异常冒泡：监听方法抛异常会让消息被反复重投（默认 requeue），
 *    遇到「订单不存在」这类永远不可能成功的毒消息就会死循环，所以全部 catch 后记日志；
 * 3. 手动 ack 不用：Spring AMQP 默认是 auto ack（方法正常返回即确认），已满足需求。
 */
@Slf4j
@Component
public class PayResultListener {

    @Resource
    private OrderService orderService;

    @RabbitListener(queues = PayMqConstants.ORDER_PAY_QUEUE)
    public void onMessage(PayResultMessage message) {
        try {
            log.info("收到支付结果消息: orderNo={}, payStatus={}, tradeNo={}",
                    message == null ? null : message.getOrderNo(),
                    message == null ? null : message.getPayStatus(),
                    message == null ? null : message.getTradeNo());
            orderService.onPayResult(message);
        } catch (Exception e) {
            // 不抛出：宁可这条消息只改一半（幂等实现下不会），也不要让它无限重投
            log.error("处理支付结果消息失败: orderNo={}", message == null ? null : message.getOrderNo(), e);
        }
    }
}
