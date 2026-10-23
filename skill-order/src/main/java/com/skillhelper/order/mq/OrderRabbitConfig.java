package com.skillhelper.order.mq;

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
 * @fileName OrderRabbitConfig.java
 */
/**
 * 订单侧的 RabbitMQ 拓扑声明。
 *
 * 交换机/队列/绑定都在这里建（Spring AMQP 的声明是幂等的）：
 * 不依赖「先启动 pay 还是先启动 order」，两边各自启动都会把拓扑补全。
 *
 * 为什么要显式声明 MessageConverter：
 * 默认 SimpleMessageConverter 只认 String/byte[]/Serializable，
 * 直接发对象要么要求实体实现 Serializable，要么在消费端反序列化失败。
 * 用 Jackson 发 JSON，跨服务（pay 发 / order 收）才不会踩类版本不一致的坑。
 */
@Configuration
public class OrderRabbitConfig {

    @Bean
    public MessageConverter jsonMessageConverter() {
        return new Jackson2JsonMessageConverter();
    }

    @Bean
    public TopicExchange payExchange() {
        // durable=true：MQ 重启后拓扑还在，避免重启丢交换机导致消息静默丢失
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
