package com.skillhelper.rag.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName AiExecutorConfig.java
 */

/**
 * AI 问答专用的线程池。
 *
 * 为什么必须有它，不能直接在 Servlet 请求线程里跑：
 *   一次流式回答要阻塞 10~60 秒（边收边发）。如果用 Tomcat 的工作线程去等，
 *   20 个用户同时提问就能把默认 200 线程里的 20 个长期占住，
 *   高峰期会把整个 RAG 服务（包括管理端接口）拖死。
 *   所以请求线程立刻返回 SseEmitter，真正的等待交给这个小线程池。
 *
 * 为什么池子开得这么小（4 个）：
 *   这是演示级部署，同时对答 4 个人已经足够；开太大反而会在上游模型限流时
 *   一次性打出 32 个 429。队列容量给到 64，超出的直接拒绝——
 *   拒绝比无限排队好：用户等 5 分钟后才收到「排队超时」比立刻被告知「忙」更糟。
 */
@Configuration
public class AiExecutorConfig {

    @Bean(name = "aiChatExecutor", destroyMethod = "shutdown")
    public ExecutorService aiChatExecutor() {
        AtomicInteger seq = new AtomicInteger(1);
        ThreadFactory factory = runnable -> {
            Thread thread = new Thread(runnable, "ai-chat-" + seq.getAndIncrement());
            // 守护线程：Spring 关闭时不必等一个 60 秒的流式回答跑完
            thread.setDaemon(true);
            return thread;
        };
        return new ThreadPoolExecutor(
                4, 4,
                60L, TimeUnit.SECONDS,
                new LinkedBlockingQueue<>(64),
                factory,
                // 队列满时抛异常（RejectedExecutionException），由业务层翻译成「当前咨询人数较多」
                new ThreadPoolExecutor.AbortPolicy());
    }
}
