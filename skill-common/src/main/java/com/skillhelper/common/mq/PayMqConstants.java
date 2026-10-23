package com.skillhelper.common.mq;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName PayMqConstants.java
 */
/**
 * 支付 MQ 的拓扑常量。
 *
 * 生产端（skill-pay）与消费端（skill-order）必须用同一套名字，
 * 所以放在 skill-common 里，改一处两边同时生效。
 *
 * 拓扑：
 *   exchange  skill.pay.exchange        (topic)
 *     ├─ routingKey pay.success  ──> queue skill.order.pay.queue
 *     └─ routingKey pay.fail     ──> queue skill.order.pay.queue（用 pay.* 通配绑定）
 *
 * 两个服务都会声明 exchange/queue/binding（Spring AMQP 的声明是幂等的），
 * 谁先启动都能把拓扑建好，不依赖启动顺序。
 */
public final class PayMqConstants {

    /** 支付结果交换机（topic） */
    public static final String PAY_EXCHANGE = "skill.pay.exchange";

    /** 支付成功 routingKey */
    public static final String PAY_SUCCESS_ROUTING_KEY = "pay.success";

    /** 支付失败 routingKey */
    public static final String PAY_FAIL_ROUTING_KEY = "pay.fail";

    /** 订单侧消费队列 */
    public static final String ORDER_PAY_QUEUE = "skill.order.pay.queue";

    /** 队列绑定用的通配符：pay.success / pay.fail 都进同一个队列 */
    public static final String PAY_ROUTING_PATTERN = "pay.*";

    private PayMqConstants() {
    }
}
