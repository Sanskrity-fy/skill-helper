package com.skillhelper.rag.llm;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName LlmException.java
 */

/**
 * 大模型 / 向量模型调用失败的统一异常。
 *
 * 为什么单独造一个异常类型而不是直接抛 RuntimeException：
 *   1) 上层要能区分「模型服务出问题」和「代码 bug」——前者应该回给用户一句
 *      可读的提示（比如「智能助手暂时不可用，请稍后再试」），后者应该是 500；
 *   2) 需要携带 HTTP 状态码和服务端返回的原始错误片段，否则排查时只有一句
 *      "call failed"，根本不知道是欠费、限流、还是模型名写错了。
 */
public class LlmException extends RuntimeException {

    /** 上游返回的 HTTP 状态码；本地网络异常时为 0 */
    private final int status;

    /** 上游返回的原始响应片段（已截断），仅用于日志排查，不要直接展示给用户 */
    private final String rawBody;

    public LlmException(String message) {
        this(message, 0, null);
    }

    public LlmException(String message, Throwable cause) {
        super(message, cause);
        this.status = 0;
        this.rawBody = null;
    }

    public LlmException(String message, int status, String rawBody) {
        super(message);
        this.status = status;
        this.rawBody = rawBody;
    }

    public int getStatus() {
        return status;
    }

    public String getRawBody() {
        return rawBody;
    }
}
