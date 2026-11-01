package com.skillhelper.service.consult;

import com.skillhelper.service.vo.TConsultMessageVo;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName ConsultPusher.java
 */
/**
 * 咨询消息的实时推送器（基于 SSE）。
 *
 * 【为什么选 SSE 而不是 WebSocket】
 *   - SSE 是纯 HTTP：`/service/**` 的路由网关上早就配好了，
 *     不需要新增 `lb:ws://` 路由，也不需要改任何过滤器（除了 token 取法，见下）；
 *   - 浏览器 EventSource 自带断线重连，不用自己写指数退避；
 *   - 咨询的场景是「服务端 → 客户端」单向推送，客户端发消息仍然走 POST，
 *     不需要 WebSocket 的双向能力。
 * WebSocket 的优势（双向、二进制）在这个需求里都用不上，而它带来的
 * 心跳、重连、连接态管理成本却要自己全部实现。
 *
 * 【推送通道绝不承担送达保证】
 * 连接不存在、发送抛异常、进程重启 —— 一律直接丢弃，什么都不做。
 * 消息的可靠性由「落库 + 客户端连上后按 lastMsgId 拉增量」保证。
 * 这样推送层可以随时挂掉、随时降级，业务不会出错。
 *
 * 【单机内存 Map 的边界】
 * EMITTERS 是进程内的。如果部署多个 skill-service 实例，
 * A 节点收不到 B 节点上用户的连接，消息推不过去。
 * 当前是单机部署，够用；要扩多实例时把 push() 改成
 * Redis Pub/Sub 广播（本机有连接才推），对上层无影响。
 * 即使忘了改，也不会丢消息 —— 对方重连后拉增量就能补齐。
 */
@Slf4j
@Component
public class ConsultPusher {

    /** 用户 id → 该用户所有的 SSE 连接（同一个人可以多端同时在线） */
    private static final Map<Long, Set<SseEmitter>> EMITTERS = new ConcurrentHashMap<>();

    /**
     * 注册一个新连接。
     *
     * timeout 传 0 表示「不超时」：SseEmitter 默认走容器（Tomcat）的
     * async timeout，到点就断开，表现为「用户挂在会话页，60 秒后开始收不到消息」。
     * 真正的连接生命周期由心跳 + 前端重连来维持。
     */
    public SseEmitter register(Long userId) {
        SseEmitter emitter = new SseEmitter(0L);
        Set<SseEmitter> set = EMITTERS.computeIfAbsent(userId, k -> ConcurrentHashMap.newKeySet());
        set.add(emitter);

        emitter.onCompletion(() -> remove(userId, emitter));
        emitter.onTimeout(() -> remove(userId, emitter));
        emitter.onError(e -> remove(userId, emitter));

        log.debug("SSE 已连接: userId={}, 当前连接数={}", userId, set.size());
        return emitter;
    }

    /**
     * 推送一条咨询消息。
     *
     * 对每个连接单独 try/catch：一个连接写失败（对端已关闭）不能影响其它连接，
     * 也不能把异常抛回发送方 —— 发送方的事务已经提交了，抛异常只会让人误以为发送失败。
     */
    public void pushMessage(Long userId, TConsultMessageVo message) {
        push(userId, "message", message);
    }

    /** 推送未读总数变化（前端拿它更新导航红点，不必再轮询） */
    public void pushUnread(Long userId, Long total) {
        push(userId, "unread", total);
    }

    /** 通用推送入口：找不到连接就直接返回，调用方无需关心对方在不在线 */
    public void push(Long userId, String eventName, Object data) {
        Set<SseEmitter> set = EMITTERS.get(userId);
        if (set == null || set.isEmpty()) {
            return;
        }
        for (SseEmitter emitter : set) {
            try {
                emitter.send(SseEmitter.event().name(eventName).data(data));
            } catch (Exception e) {
                // IOException / IllegalStateException 都表示这个连接已经废了，
                // 直接摘掉，避免每推一条消息都在日志里刷一次同样的错
                remove(userId, emitter);
                log.debug("SSE 连接已失效并移除: userId={}, err={}", userId, e.getMessage());
            }
        }
    }

    /**
     * 心跳。
     *
     * 中间隔着网关 + 反向代理（frp），链路上一堆组件的空闲超时都可能掐断长连接，
     * 而这类断开**不会通知前端**，表现为「页面看着还连着，其实早就收不到消息了」。
     * 每 20 秒发一个注释行（SSE 的 ": xxx" 会被客户端忽略），
     * 既保活又让前端能通过心跳缺失发现连接异常。
     */
    @Scheduled(fixedDelay = 20_000L)
    public void heartbeat() {
        if (EMITTERS.isEmpty()) {
            return;
        }
        for (Map.Entry<Long, Set<SseEmitter>> entry : EMITTERS.entrySet()) {
            for (SseEmitter emitter : entry.getValue()) {
                try {
                    emitter.send(SseEmitter.event().comment("keepalive"));
                } catch (IOException | IllegalStateException e) {
                    remove(entry.getKey(), emitter);
                }
            }
        }
    }

    /** 当前连接数（排查用） */
    public int connectionCount() {
        return EMITTERS.values().stream().mapToInt(Set::size).sum();
    }

    private void remove(Long userId, SseEmitter emitter) {
        Set<SseEmitter> set = EMITTERS.get(userId);
        if (set != null) {
            set.remove(emitter);
            if (set.isEmpty()) {
                EMITTERS.remove(userId);
            }
        }
    }

    /**
     * 事务提交后再推送。
     *
     * AFTER_COMMIT 保证「对方收到推送时，消息已经能在数据库里查到」。
     * 这是先落库再推送原则的技术落地点 ——
     * 少了这个注解，对方一点进来就会发现自己刚收到的消息不见了。
     */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onMessageCreated(ConsultMessageCreatedEvent event) {
        try {
            pushMessage(event.toUserId(), event.message());
        } catch (Exception e) {
            // 推送失败只影响"对方多久看到"，不影响消息本身
            log.warn("推送咨询消息失败（消息已落库，对方可通过拉取补齐）: toUserId={}, err={}",
                    event.toUserId(), e.getMessage());
        }
    }

    /** 容器关闭时把连接都收掉，避免前端一直挂着等超时 */
    @PreDestroy
    public void shutdown() {
        for (Set<SseEmitter> set : EMITTERS.values()) {
            for (SseEmitter emitter : set) {
                try {
                    emitter.complete();
                } catch (Exception ignored) {
                    // 关闭阶段不需要关心单个连接的失败
                }
            }
        }
        EMITTERS.clear();
    }
}
