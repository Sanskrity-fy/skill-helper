package com.skillhelper.rag.llm;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.function.Consumer;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName LlmHttpClient.java
 */

/**
 * 调用「OpenAI 兼容协议」HTTP 服务的极简客户端（对话流式 + 普通 JSON 请求）。
 *
 * 为什么自己写而不用 langchain4j 的官方 provider 适配器（langchain4j-open-ai / -deepseek）：
 *   1) 依赖体积：官方适配器会拖进 okhttp + retrofit + kotlin-stdlib 一整条依赖链。
 *      本项目跑在离线 Maven 环境，多一个没缓存过的 jar 就编译不过；
 *   2) 需求只有两件事——发一个 JSON、读一行行 SSE，用 JDK 自带 java.net.http 就够了；
 *   3) 厂商差异被收敛在这里：DeepSeek、硅基流动、百炼、Ollama 都是同一套协议，
 *      换服务只改 yml 的 base-url，Java 代码零改动。
 *
 * 注意：本类只负责「传输 + 报错信息翻译」，不掺业务逻辑。
 * 请求体怎么拼、响应怎么解析，都在各自的 ChatModel / EmbeddingModel 实现里。
 */
@Slf4j
@Component
public class LlmHttpClient {

    private final ObjectMapper objectMapper;

    /**
     * HttpClient 是设计上可复用、且线程安全的，全进程一个就够。
     * 每次请求新建会反复建连接池，流式场景下尤其浪费。
     */
    private final HttpClient client;

    public LlmHttpClient(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
        this.client = HttpClient.newBuilder()
                // 连接超时和读超时是两回事：这里只管 TCP 握手，读多久由单次请求的 timeout 决定
                .connectTimeout(Duration.ofSeconds(10))
                // 跟随重定向：部分代理型网关会做 302 转发
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();
    }

    // ==================================================================================
    // 普通 JSON 请求（向量化用）
    // ==================================================================================

    /**
     * POST 一个 JSON，返回解析后的 JsonNode。
     *
     * @param url            完整地址，如 https://api.deepseek.com/v1/chat/completions
     * @param apiKey         为空则不带 Authorization 头（本地 Ollama 不需要密钥）
     * @param payload        请求体对象，会被 Jackson 序列化
     * @param timeoutSeconds 整个请求（含读响应）的超时
     */
    public JsonNode postJson(String url, String apiKey, Object payload, int timeoutSeconds) {
        HttpRequest request = buildRequest(url, apiKey, payload, timeoutSeconds, "application/json");
        HttpResponse<String> response;
        try {
            response = client.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        } catch (IOException e) {
            // 网络层失败：域名解析不了、连不上、TLS 握手失败，都落在这里
            throw new LlmException("无法连接模型服务（" + hostOf(url) + "）：" + describeIo(e), e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new LlmException("调用模型服务被中断", e);
        }

        int status = response.statusCode();
        String body = response.body();
        if (status / 100 != 2) {
            throw new LlmException(describeHttpError(status, body), status, truncate(body));
        }
        try {
            return objectMapper.readTree(body);
        } catch (IOException e) {
            throw new LlmException("模型服务返回的不是合法 JSON：" + truncate(body), status, truncate(body));
        }
    }

    // ==================================================================================
    // SSE 流式请求（对话用）
    // ==================================================================================

    /**
     * POST 一个 JSON，按 SSE 逐帧回调 data 内容。
     *
     * 【为什么这里不设请求超时】
     *   JDK HttpClient 的 request.timeout 覆盖「收到完整响应」这一段，
     *   流式回答可能持续几十秒，设小了会在回答中途被掐断且报错很费解。
     *   所以这里不设超时，由外层（Servlet 异步超时 spring.mvc.async.request-timeout，
     *   配的 180 秒）兜住最坏情况。也就是说：卡死最多卡 3 分钟，不会永久挂住线程。
     *
     * @param onData 每收到一个 data 帧回调一次（已去掉 "data: " 前缀，已跳过 [DONE]）
     */
    public void streamSse(String url, String apiKey, Object payload, Consumer<String> onData) {
        HttpRequest request = buildRequest(url, apiKey, payload, 0, "text/event-stream");
        HttpResponse<InputStream> response;
        try {
            response = client.send(request, HttpResponse.BodyHandlers.ofInputStream());
        } catch (IOException e) {
            throw new LlmException("无法连接模型服务（" + hostOf(url) + "）：" + describeIo(e), e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new LlmException("调用模型服务被中断", e);
        }

        int status = response.statusCode();
        if (status / 100 != 2) {
            // 出错时上游返回的是普通 JSON 而不是 SSE，必须先把流读掉再报错，
            // 否则连接不会释放，攒多了会把 HttpClient 的连接池占满
            String body = readFully(response.body());
            throw new LlmException(describeHttpError(status, body), status, truncate(body));
        }

        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(response.body(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                // 空行是 SSE 的帧分隔符，跳过
                if (line.isEmpty()) {
                    continue;
                }
                // 形如 ": keep-alive" 的注释帧、以及 event:/id: 这些字段本场景都用不上
                if (!line.startsWith("data:")) {
                    continue;
                }
                String data = line.substring("data:".length()).trim();
                if (data.isEmpty()) {
                    continue;
                }
                if ("[DONE]".equals(data)) {
                    return;
                }
                onData.accept(data);
            }
        } catch (IOException e) {
            throw new LlmException("读取流式响应时连接中断：" + e.getMessage(), e);
        }
    }

    // ==================================================================================
    // 内部工具
    // ==================================================================================

    private HttpRequest buildRequest(String url, String apiKey, Object payload,
                                     int timeoutSeconds, String accept) {
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(url))
                .header("Content-Type", "application/json; charset=utf-8")
                .header("Accept", accept)
                .POST(HttpRequest.BodyPublishers.ofString(writeJson(payload), StandardCharsets.UTF_8));
        if (apiKey != null && !apiKey.isBlank()) {
            builder.header("Authorization", "Bearer " + apiKey.trim());
        }
        if (timeoutSeconds > 0) {
            builder.timeout(Duration.ofSeconds(timeoutSeconds));
        }
        return builder.build();
    }

    private String writeJson(Object payload) {
        try {
            return objectMapper.writeValueAsString(payload);
        } catch (IOException e) {
            // 请求体是我们自己拼的 Map，理论上不会序列化失败；真失败就是代码问题
            throw new LlmException("构造模型请求体失败：" + e.getMessage(), e);
        }
    }

    /**
     * 把上游的 HTTP 错误翻译成人能看懂的中文。
     *
     * 这段存在的意义：DeepSeek / 硅基流动 的报错都是英文，
     * 而且 401 既可能是「密钥错了」也可能是「密钥没传」，
     * 运营人员在管理端点一下「测试连接」就看到准确原因，比翻日志快得多。
     */
    private String describeHttpError(int status, String body) {
        String detail = extractErrorMessage(body);
        String base = switch (status) {
            case 400 -> "模型服务拒绝了请求（参数不合法）";
            case 401 -> "模型服务鉴权失败：API Key 无效或未配置";
            case 402 -> "模型服务账户余额不足";
            case 403 -> "模型服务拒绝访问：该 Key 没有调用此模型的权限";
            case 404 -> "模型服务地址或模型名不存在，请检查 base-url 与 model";
            case 429 -> "模型服务限流：请求过于频繁，请稍后重试";
            case 500, 502, 503, 504 -> "模型服务暂时不可用（上游故障）";
            default -> "调用模型服务失败（HTTP " + status + "）";
        };
        return detail.isEmpty() ? base : base + "：" + detail;
    }

    /** 从 OpenAI 风格错误体 {"error":{"message":"..."}} 里抠出 message；抠不到就截一段原文 */
    private String extractErrorMessage(String body) {
        if (body == null || body.isBlank()) {
            return "";
        }
        try {
            JsonNode root = objectMapper.readTree(body);
            JsonNode error = root.path("error");
            if (!error.isMissingNode()) {
                // 有的厂商 error 是字符串，有的是对象
                if (error.isTextual()) {
                    return error.asText();
                }
                String message = error.path("message").asText("");
                if (!message.isEmpty()) {
                    return message;
                }
            }
            String message = root.path("message").asText("");
            if (!message.isEmpty()) {
                return message;
            }
        } catch (IOException ignored) {
            // 不是 JSON，走下面的截断返回
        }
        return truncate(body);
    }

    private static String readFully(InputStream in) {
        try (InputStream stream = in) {
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            return "";
        }
    }

    /**
     * 把 IO 异常翻译成一句能看懂的话。
     *
     * 为什么不能直接用 e.getMessage()：
     *   java.net.ConnectException / NoRouteToHostException 这类异常的 message 经常是 null，
     *   直接拼进日志会得到「无法连接模型服务（api.deepseek.com）：null」，
     *   等于什么都没说。这里用「异常类名 + 中文解释」兜住，最差也能看出是哪一类故障。
     */
    private static String describeIo(IOException e) {
        String detail = e.getMessage();
        if (detail != null && !detail.isBlank()) {
            return detail;
        }
        String type = e.getClass().getSimpleName();
        return switch (type) {
            case "ConnectException" -> "连接被拒绝（端口未监听，或地址/协议写错）";
            case "UnknownHostException" -> "域名无法解析（检查 base-url 拼写或 DNS）";
            case "NoRouteToHostException" -> "网络不可达（检查网络或代理设置）";
            case "HttpTimeoutException" -> "请求超时（检查网络速度或调大 timeout-seconds）";
            case "SSLHandshakeException", "SSLException" -> "TLS 握手失败（可能是代理劫持了 HTTPS）";
            default -> type;
        };
    }

    private static String truncate(String text) {
        if (text == null) {
            return "";
        }
        String oneLine = text.replaceAll("\\s+", " ").trim();
        return oneLine.length() <= 300 ? oneLine : oneLine.substring(0, 300) + "...";
    }

    private static String hostOf(String url) {
        try {
            String host = URI.create(url).getHost();
            return host == null ? url : host;
        } catch (RuntimeException e) {
            return url;
        }
    }
}
