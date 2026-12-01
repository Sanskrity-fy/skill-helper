package com.skillhelper.user.notify;

import com.skillhelper.user.enums.ContactChannel;
import com.skillhelper.user.enums.VerifyScene;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName CodeNotifier.java
 */

/**
 * 验证码「发送通道」抽象。
 *
 * 为什么抽这一层：验证码的业务逻辑（生成、存 Redis、限流、校验）跟「怎么把码送出去」
 * 是两件独立的事。抽出来之后：
 *   - 现在有 SMTP 实现（邮箱真发）和开发模式实现（只打日志）；
 *   - 将来接阿里云/腾讯云短信，只要新增一个实现类并让它 supports() 返回 PHONE 即可，
 *     上层 VerifyCodeService 一行都不用改。
 * 这也是本项目一贯的做法：外部依赖一律通过接口收敛，避免业务代码里散落 SDK 调用。
 */
public interface CodeNotifier {

    /**
     * 本实现负责哪个通道。
     *
     * 返回 null 表示「兜底实现」：只有当同一通道没有其它可用实现时才会被选中。
     * 开发模式实现就是这种兜底角色。
     */
    ContactChannel supports();

    /** 当前配置下是否可用（比如 SMTP 没配全时邮箱实现返回 false） */
    boolean available();

    /**
     * 真正发送。
     *
     * 抛异常表示发送失败，调用方会删掉刚写入的验证码并回「发送失败」——
     * 不能出现「接口说发送成功、实际没发出去」的状态，那样用户会一直等一个不存在的码。
     */
    void send(String target, String code, VerifyScene scene, int ttlSeconds) throws Exception;

    /** 日志与状态展示用的实现名 */
    default String name() {
        return getClass().getSimpleName();
    }
}
