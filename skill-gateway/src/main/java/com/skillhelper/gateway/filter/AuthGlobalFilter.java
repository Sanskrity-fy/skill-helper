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
