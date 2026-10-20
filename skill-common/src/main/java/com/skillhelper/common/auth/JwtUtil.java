package com.skillhelper.common.auth;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import lombok.extern.slf4j.Slf4j;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName JwtUtil.java
 */
/**
 * JWT 签发与解析工具（jjwt 0.12.5 API）。
 *
 * 注意 0.12.x 与网上大量 0.9.x 教程的写法不兼容：
 *   旧: Jwts.builder().setSubject(..).signWith(SignatureAlgorithm.HS256, str)
 *   新: Jwts.builder().subject(..).signWith(SecretKey)
 *   旧: Jwts.parser().setSigningKey(..).parseClaimsJws(t).getBody()
 *   新: Jwts.parser().verifyWith(key).build().parseSignedClaims(t).getPayload()
 *
 * token 里只放 userId 和 username，不放角色/权限：
 * 权限每次由服务端查库（带缓存），这样改权限能立即生效，不必等 token 过期。
 *
 * 本类不标注 @Component —— skill-common 不在任何服务的组件扫描路径下，
 * 由 JwtAutoConfiguration 注册成 Bean。
 */
@Slf4j
public class JwtUtil {

    /** HS256 最小密钥长度：256 bit = 32 字节 */
    private static final int MIN_SECRET_BYTES = 32;

    private final SecretKey key;
    private final long expireMillis;
    private final String issuer;

    public JwtUtil(JwtProperties properties) {
        String secret = properties.getSecret();
        int len = secret == null ? 0 : secret.getBytes(StandardCharsets.UTF_8).length;
        if (len < MIN_SECRET_BYTES) {
            // 提前给出可读报错，否则 jjwt 抛的 WeakKeyException 很难定位
            throw new IllegalStateException(
                    "jwt.secret 长度不足：HS256 要求至少 " + MIN_SECRET_BYTES + " 字节，当前 " + len + " 字节");
        }
        this.key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        this.expireMillis = properties.getExpireMinutes() * 60_000L;
        this.issuer = properties.getIssuer();
    }

    /** 签发 token，subject 为 userId */
    public String createToken(Long userId, String username) {
        Date now = new Date();
        return Jwts.builder()
                .subject(String.valueOf(userId))
                .claim("username", username)
                .issuer(issuer)
                .issuedAt(now)
                .expiration(new Date(now.getTime() + expireMillis))
                .signWith(key)
                .compact();
    }

    /** 解析 token，签名不对或已过期都返回 null（调用方只需判空） */
    public Claims parse(String token) {
        if (token == null || token.isBlank()) {
            return null;
        }
        try {
            return Jwts.parser()
                    .verifyWith(key)
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();
        } catch (JwtException | IllegalArgumentException e) {
            log.warn("JWT 校验失败: {}", e.getMessage());
            return null;
        }
    }

    /** 取 userId，失败返回 null */
    public Long getUserId(String token) {
        Claims claims = parse(token);
        if (claims == null) {
            return null;
        }
        try {
            return Long.valueOf(claims.getSubject());
        } catch (NumberFormatException e) {
            log.warn("JWT subject 不是合法用户ID: {}", claims.getSubject());
            return null;
        }
    }

    /** 取 username，失败返回 null */
    public String getUsername(String token) {
        Claims claims = parse(token);
        return claims == null ? null : claims.get("username", String.class);
    }

    /** 从 "Bearer xxx" 中剥出 token，不符合格式返回 null */
    public static String stripBearer(String header) {
        if (header == null || header.isBlank()) {
            return null;
        }
        String h = header.trim();
        if (h.regionMatches(true, 0, AuthConstants.BEARER_PREFIX, 0, AuthConstants.BEARER_PREFIX.length())) {
            return h.substring(AuthConstants.BEARER_PREFIX.length()).trim();
        }
        return null;
    }
}
