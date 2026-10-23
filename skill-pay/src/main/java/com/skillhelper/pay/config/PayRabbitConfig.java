package com.skillhelper.pay.config;

import com.skillhelper.common.mq.PayMqConstants;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName PayRabbitConfig.java
 */
/**
 * 支付侧的 RabbitMQ 拓扑声明 + JSON 消息转换器。
 *
 * 拓扑声明与 skill-order 的 OrderRabbitConfig 完全一致（都从 PayMqConstants 取名字）：
 * 声明是幂等的，谁先启动都能把 exchange/queue/binding 建好，不依赖启动顺序。
 */
@Configuration
public class PayRabbitConfig {

    @Bean
    public MessageConverter jsonMessageConverter() {
        return new Jackson2JsonMessageConverter();
    }

    @Bean
    public TopicExchange payExchange() {
        return new TopicExchange(PayMqConstants.PAY_EXCHANGE, true, false);
    }

    @Bean
    public Queue orderPayQueue() {
        return new Queue(PayMqConstants.ORDER_PAY_QUEUE, true);
    }

    @Bean
    public Binding orderPayBinding(Queue orderPayQueue, TopicExchange payExchange) {
        return BindingBuilder.bind(orderPayQueue)
                .to(payExchange)
                .with(PayMqConstants.PAY_ROUTING_PATTERN);
    }
}
