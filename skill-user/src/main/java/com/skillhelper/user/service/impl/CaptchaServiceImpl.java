package com.skillhelper.user.service.impl;

import com.skillhelper.common.exception.BizException;
import com.skillhelper.common.result.ResultCode;
import com.skillhelper.user.service.CaptchaService;
import com.skillhelper.user.utils.CaptchaImageUtil;
import com.skillhelper.user.vo.CaptchaVo;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.UUID;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName CaptchaServiceImpl.java
 */
/**
 * 图形验证码实现（答案存在 Redis）。
 *
 * Redis 用 ObjectProvider 注入，和 DbPermissionProvider 保持同一套写法：
 * 拿不到 bean 时降级而不是启动失败。
 */
@Service
public class CaptchaServiceImpl implements CaptchaService {

    private static final Logger log = LoggerFactory.getLogger(CaptchaServiceImpl.class);

    /** Redis key 前缀：和权限缓存 auth:* 分开命名空间，方便单独清理 */
    private static final String KEY_PREFIX = "captcha:";

    /** 有效期 5 分钟：够用户慢慢输，又不至于让一张图片长期可被复用 */
    private static final Duration TTL = Duration.ofMinutes(5);

    private final ObjectProvider<StringRedisTemplate> redisProvider;

    public CaptchaServiceImpl(ObjectProvider<StringRedisTemplate> redisProvider) {
        this.redisProvider = redisProvider;
    }

    @Override
    public CaptchaVo generate() {
        String code = CaptchaImageUtil.randomCode();
        String captchaId = UUID.randomUUID().toString().replace("-", "");

        StringRedisTemplate redis = redisProvider.getIfAvailable();
        if (redis == null) {
            // 没有 Redis 时不能让登录彻底不可用：
            // 这里把答案放进 captchaId 的兜底通道是不安全的，所以干脆不存，
            // 后续 verifyAndConsume 会因为 Redis 为空而放行（fail-soft），并打 WARN。
            log.warn("Redis 不可用，图形验证码降级为不校验（仅建议在本地开发环境出现）");
        } else {
            redis.opsForValue().set(KEY_PREFIX + captchaId, code, TTL);
        }

        CaptchaVo vo = new CaptchaVo();
        vo.setCaptchaId(captchaId);
        vo.setImage(CaptchaImageUtil.renderDataUri(code));
        vo.setExpireSeconds(TTL.getSeconds());
        return vo;
    }

    @Override
    public void verifyAndConsume(String captchaId, String captchaCode) {
        if (captchaId == null || captchaId.isBlank()
                || captchaCode == null || captchaCode.isBlank()) {
            throw new BizException(ResultCode.CAPTCHA_ERROR.getCode(), "请输入图形验证码");
        }

        StringRedisTemplate redis = redisProvider.getIfAvailable();
        if (redis == null) {
            // fail-soft：Redis 挂掉时验证码无法校验，宁可放行登录也不让全站登不进来。
            // 代价是这段时间没有验证码防护 —— 生产环境应改为 fail-closed 并告警。
            log.warn("Redis 不可用，跳过图形验证码校验: captchaId={}", captchaId);
            return;
        }

        String key = KEY_PREFIX + captchaId;
        String expected = redis.opsForValue().get(key);

        // 一次性消费：无论对错都先删，杜绝「同一张图反复撞库」
        redis.delete(key);

        if (expected == null) {
            throw new BizException(ResultCode.CAPTCHA_ERROR.getCode(), "图形验证码已过期，请刷新后重试");
        }
        // 忽略大小写：图片用的是全大写字符集，用户输小写不该被拒
        if (!expected.equalsIgnoreCase(captchaCode.trim())) {
            throw new BizException(ResultCode.CAPTCHA_ERROR.getCode(), "图形验证码错误");
        }
    }
}
