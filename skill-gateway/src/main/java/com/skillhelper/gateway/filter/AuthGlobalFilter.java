package com.skillhelper.gateway.filter;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.skillhelper.common.auth.AuthConstants;
import com.skillhelper.common.auth.JwtUtil;
import com.skillhelper.common.result.Result;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.util.AntPathMatcher;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName AuthGlobalFilter.java
 */
/**
 * 网关统一认证过滤器。
 *
 * 职责边界（刻意只做认证，不做鉴权）：
 * - 本过滤器：校验 JWT 是否合法 → 把 userId 以 X-User-Id 透传给下游服务。
 * - 下游服务：用 AuthInterceptor + @RequiresPermission 做细粒度鉴权。
 *
 * 为什么鉴权不放网关：网关是 WebFlux，用不了 Servlet 的 HandlerInterceptor，
 * 只能靠「URL → 权限」映射表拦截，新增接口容易漏配；而且权限变更要改网关配置。
 * 放在业务服务里，注解紧挨着接口，类型安全、改起来直观。
 *
 * 为什么必须用 GlobalFilter 而不是 OncePerRequestFilter：
 * OncePerRequestFilter 是 Servlet API，网关的 pom 特意排除了 spring-boot-starter-web，
 * classpath 上没有 Servlet，写了会在启动期直接报 NoClassDefFoundError。
 */
@Slf4j
@Component
public class AuthGlobalFilter implements GlobalFilter, Ordered {

    private static final AntPathMatcher PATH_MATCHER = new AntPathMatcher();

    private static final String MSG_UNAUTHORIZED = "未登录或登录已过期";

    private final JwtUtil jwtUtil;
    private final ObjectMapper objectMapper;

    /** 免登录白名单，Ant 风格，逗号分隔 */
    @Value("${auth.whitelist:/user/login,/user/register}")
    private List<String> whitelist;

    /**
     * 允许从 query 参数取 token 的路径，Ant 风格，逗号分隔。
     *
     * 【为什么需要这个】
     * 浏览器的长连接 API 都无法自定义请求头：
     *   - `new EventSource(url)`（SSE）没有 headers 参数；
     *   - `new WebSocket(url)` 同样不能带 Authorization。
     * 这两者只能把 token 放进 URL（?token=xxx）。
     *
     * 【为什么必须限定路径，不能全局放开】
     * URL 会进访问日志、浏览器历史、Referer 头。
     * 如果所有接口都接受 query token，一次「复制链接分享」就等于泄露了登录态。
     * 所以只对本配置列出的少数只读长连接端点开启。
     *
     * 默认值就是当前唯一需要它的路径；将来加 WebSocket 时在这里追加 /ws/**。
     */
    @Value("${auth.query-token-paths:/service/consult/sse}")
    private List<String> queryTokenPaths;

    public AuthGlobalFilter(JwtUtil jwtUtil, ObjectMapper objectMapper) {
        this.jwtUtil = jwtUtil;
        this.objectMapper = objectMapper;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        String path = exchange.getRequest().getURI().getPath();

        // CORS 预检不带 Authorization 头，放行，否则浏览器跨域直接失败
        if (HttpMethod.OPTIONS.equals(exchange.getRequest().getMethod())) {
            return chain.filter(stripIdentityHeaders(exchange));
        }

        // 白名单放行（但依然要剥掉伪造的身份头）
        if (isWhitelisted(path)) {
            return chain.filter(stripIdentityHeaders(exchange));
        }

        String token = JwtUtil.stripBearer(
                exchange.getRequest().getHeaders().getFirst(AuthConstants.AUTH_HEADER));
        // 长连接（SSE / WebSocket）无法自定义请求头，允许在指定路径上从 query 取 token。
        // 这条兜底只对 auth.query-token-paths 里列出的端点生效，不是全局放开。
        if (token == null && isQueryTokenAllowed(path)) {
            token = readQueryToken(exchange.getRequest());
            if (token != null) {
                log.info("从 query 参数取 token（长连接路径）: {} {}", exchange.getRequest().getMethod(), path);
            }
        }
        if (token == null) {
            log.warn("请求未携带 token: {} {}", exchange.getRequest().getMethod(), path);
            return unauthorized(exchange);
        }

        Long userId = jwtUtil.getUserId(token);
        if (userId == null) {
            log.warn("token 非法或已过期: {} {}", exchange.getRequest().getMethod(), path);
            return unauthorized(exchange);
        }
        String username = jwtUtil.getUsername(token);

        // 关键：先 remove 再 set。
        // 若直接 set，客户端自带的 X-User-Id 可能被保留（取决于实现），等于允许伪造身份。
        ServerHttpRequest mutated = exchange.getRequest().mutate()
                .headers(headers -> {
                    headers.remove(AuthConstants.HEADER_USER_ID);
                    headers.remove(AuthConstants.HEADER_USERNAME);
                    headers.set(AuthConstants.HEADER_USER_ID, String.valueOf(userId));
                    if (username != null) {
                        headers.set(AuthConstants.HEADER_USERNAME, username);
                    }
                })
                .build();

        return chain.filter(exchange.mutate().request(mutated).build());
    }

    /** 放行的请求也要剥掉客户端伪造的身份头，防止白名单接口被用来冒充身份 */
    private ServerWebExchange stripIdentityHeaders(ServerWebExchange exchange) {
        ServerHttpRequest mutated = exchange.getRequest().mutate()
                .headers(headers -> {
                    headers.remove(AuthConstants.HEADER_USER_ID);
                    headers.remove(AuthConstants.HEADER_USERNAME);
                })
                .build();
        return exchange.mutate().request(mutated).build();
    }

    private boolean isWhitelisted(String path) {
        if (whitelist == null) {
            return false;
        }
        return whitelist.stream()
                .filter(pattern -> pattern != null && !pattern.isBlank())
                .map(String::trim)
                .anyMatch(pattern -> PATH_MATCHER.match(pattern, path));
    }

    /**
     * 从 query 参数读 token。
     *
     * 【为什么不能复用 JwtUtil.stripBearer】
     * stripBearer 的语义是「从 'Bearer xxx' 里剥出 xxx」，
     * 输入没有 Bearer 前缀时它**返回 null**。
     * 而浏览器的 EventSource / WebSocket 传的是裸 token：
     *     /service/consult/sse?token=eyJhbGciOi...
     * 如果这里也套 stripBearer，裸 token 会被判成 null，
     * 表现就是「明明 URL 里带了 token，网关还报『请求未携带 token』」。
     * （这个 bug 在联调时实际踩到过：日志里三种请求全都被判成未携带。）
     *
     * 所以 query 场景直接取原值；顺手兼容一下「有人手动写成 Bearer xxx」的情况。
     */
    private String readQueryToken(ServerHttpRequest request) {
        String raw = request.getQueryParams().getFirst("token");
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String t = raw.trim();
        // 手动粘贴时可能带上前缀，宽容处理，但绝不因为"没有前缀"就丢掉
        if (t.regionMatches(true, 0, AuthConstants.BEARER_PREFIX, 0, AuthConstants.BEARER_PREFIX.length())) {
            t = t.substring(AuthConstants.BEARER_PREFIX.length()).trim();
        }
        return t.isEmpty() ? null : t;
    }

    /**
     * 该路径是否允许从 query 取 token。
     *
     * 用 AntPathMatcher 而不是 equals：将来加 WebSocket 时可能写成 /ws/**，
     * 那样一条配置就能覆盖一个子树的端点。
     */
    private boolean isQueryTokenAllowed(String path) {
        if (queryTokenPaths == null || queryTokenPaths.isEmpty()) {
            return false;
        }
        return queryTokenPaths.stream()
                .filter(pattern -> pattern != null && !pattern.isBlank())
                .map(String::trim)
                .anyMatch(pattern -> PATH_MATCHER.match(pattern, path));
    }

    /** 返回统一的 Result 信封，而不是 Servlet 时代的 500 错误页 */
    private Mono<Void> unauthorized(ServerWebExchange exchange) {
        ServerHttpResponse response = exchange.getResponse();
        response.setStatusCode(HttpStatus.UNAUTHORIZED);
        response.getHeaders().setContentType(MediaType.APPLICATION_JSON);

        byte[] body;
        try {
            body = objectMapper.writeValueAsBytes(Result.fail(401, MSG_UNAUTHORIZED));
        } catch (Exception e) {
            // 序列化兜底：msg 是固定常量，无需转义
            body = ("{\"code\":401,\"msg\":\"" + MSG_UNAUTHORIZED + "\",\"data\":null}")
                    .getBytes(StandardCharsets.UTF_8);
        }
        DataBuffer buffer = response.bufferFactory().wrap(body);
        return response.writeWith(Mono.just(buffer));
    }

    @Override
    public int getOrder() {
        // 数值越小越先执行，确保认证发生在路由转发之前
        return -100;
    }
}
