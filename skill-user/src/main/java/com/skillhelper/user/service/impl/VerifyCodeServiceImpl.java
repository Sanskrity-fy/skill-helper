package com.skillhelper.user.service.impl;

import com.skillhelper.common.exception.BizException;
import com.skillhelper.common.result.ResultCode;
import com.skillhelper.user.config.VerifyCodeProperties;
import com.skillhelper.user.enums.ContactChannel;
import com.skillhelper.user.enums.VerifyScene;
import com.skillhelper.user.notify.CodeNotifier;
import com.skillhelper.user.notify.DevCodeNotifier;
import com.skillhelper.user.notify.SmtpCodeNotifier;
import com.skillhelper.user.service.VerifyCodeService;
import com.skillhelper.user.utils.ContactMask;
import com.skillhelper.user.vo.SendVerifyCodeVo;
import jakarta.mail.AuthenticationFailedException;
import lombok.extern.slf4j.Slf4j;
import org.eclipse.angus.mail.smtp.SMTPSendFailedException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import java.util.regex.Pattern;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName VerifyCodeServiceImpl.java
 */

/**
 * 验证码服务的实现。
 *
 * =====================================================================================
 * 一、为什么存 Redis 而不是数据库
 * =====================================================================================
 * 验证码是「几分钟后就该消失」的临时数据：自带 TTL 的 Redis 天然合适，
 * 而数据库要为它建表、加清理任务、还要处理过期行的堆积。
 * 唯一需要注意的是 Redis 不可用时会彻底不可用 —— 所以这里【不做降级】：
 * Redis 连不上就明确报「验证码服务暂时不可用」，绝不退化成「不校验直接放行」。
 *
 * =====================================================================================
 * 二、key 的设计
 * =====================================================================================
 *   verify:code:{场景}:{通道}:{目标}   验证码本体 + 已输错次数（TTL = 有效期）
 *   verify:cd:{场景}:{通道}:{目标}     冷却标记（TTL = 重发间隔）
 *   verify:q:{通道}:{目标}             该目标今日已发送次数
 *   verify:q:ip:{IP}                   该 IP 今日已发送次数
 *
 * 为什么场景要进 key：同一个邮箱在「注册」和「找回密码」下会各拿一个码。
 * 如果共用 key，注册得到的码就能通过找回密码的校验 —— 等于一个小号凭证
 * 直接升级成「改任意账号密码」的凭证。按场景隔离是最省事也最可靠的解法。
 *
 * 为什么冷却用独立 key 而不是从验证码的 TTL 推算：
 *   用户输错 5 次后验证码会被立即作废，此时若靠 TTL 推算冷却，
 *   就变成「作废即可马上重发」，攻击者可无限刷新重试次数。
 *   冷却与验证码寿命解耦之后，重发频率只由冷却 key 决定。
 *
 * =====================================================================================
 * 三、发送失败必须回滚
 * =====================================================================================
 * 顺序是「先写入 Redis → 再投递 → 投递失败则删除」。
 * 反过来（先发后写）会有竞态：邮件比 Redis 写入先到达，用户看到码立刻填，
 * 此时库里还没有，校验必然失败 —— 而且这种失败极难复现。
 */
@Slf4j
@Service
public class VerifyCodeServiceImpl implements VerifyCodeService {

    private static final String KEY_CODE = "verify:code:%s:%s:%s";
    private static final String KEY_COOLDOWN = "verify:cd:%s:%s:%s";
    private static final String KEY_DAILY_TARGET = "verify:q:%s:%s";
    private static final String KEY_DAILY_IP = "verify:q:ip:%s";

    /** code|attempts 的分隔符 */
    private static final String SEP = "|";

    private static final Pattern PHONE_PATTERN = Pattern.compile("^1[3-9]\\d{9}$");
    private static final Pattern EMAIL_PATTERN =
            Pattern.compile("^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$");

    /** 验证码是要塞进鉴权流程的凭证，必须用密码学安全的随机源，不能用 Random */
    private static final SecureRandom RANDOM = new SecureRandom();

    private final StringRedisTemplate redis;
    private final VerifyCodeProperties properties;
    private final SmtpCodeNotifier smtpCodeNotifier;
    private final DevCodeNotifier devCodeNotifier;

    public VerifyCodeServiceImpl(StringRedisTemplate redis,
                                 VerifyCodeProperties properties,
                                 SmtpCodeNotifier smtpCodeNotifier,
                                 DevCodeNotifier devCodeNotifier) {
        this.redis = redis;
        this.properties = properties;
        this.smtpCodeNotifier = smtpCodeNotifier;
        this.devCodeNotifier = devCodeNotifier;
    }

    // ==================================================================================
    // 发送
    // ==================================================================================

    @Override
    public SendVerifyCodeVo send(VerifyScene scene, ContactChannel channel, String target, String ip) {
        String normalized = normalize(channel, target);
        validateTarget(channel, normalized);

        String codeKey = key(KEY_CODE, scene, channel, normalized);
        String cooldownKey = key(KEY_COOLDOWN, scene, channel, normalized);
        String dailyTargetKey = String.format(KEY_DAILY_TARGET, channel.getKey(), normalized);
        String dailyIpKey = ip == null || ip.isBlank() ? null : String.format(KEY_DAILY_IP, ip);

        // ---------- 限流 ----------
        boolean cooling = redisOp(() -> Boolean.TRUE.equals(redis.hasKey(cooldownKey)));
        if (cooling) {
            Long remain = redisOp(() -> redis.getExpire(cooldownKey, TimeUnit.SECONDS));
            String extra = remain != null && remain > 0 ? "（还需等待 " + remain + " 秒）" : "";
            throw new BizException(ResultCode.VERIFY_CODE_TOO_FREQUENT.getCode(),
                    ResultCode.VERIFY_CODE_TOO_FREQUENT.getMsg() + extra);
        }
        long sentToTarget = redisOp(() -> toLong(redis.opsForValue().get(dailyTargetKey)));
        if (sentToTarget >= safeInt(properties.getDailyLimitPerTarget(), 10)) {
            throw new BizException(ResultCode.VERIFY_DAILY_LIMIT);
        }
        if (dailyIpKey != null) {
            long sentToIp = redisOp(() -> toLong(redis.opsForValue().get(dailyIpKey)));
            if (sentToIp >= safeInt(properties.getDailyLimitPerIp(), 30)) {
                throw new BizException(ResultCode.VERIFY_DAILY_LIMIT.getCode(),
                        "当前网络今日获取验证码次数已达上限，请明天再试或联系管理员");
            }
        }

        // ---------- 生成并写入 ----------
        String code = generateCode();
        int ttl = safeInt(properties.getTtlSeconds(), 300);
        redisOp(() -> {
            redis.opsForValue().set(codeKey, code + SEP + 0, Duration.ofSeconds(ttl));
            return null;
        });

        // ---------- 投递 ----------
        CodeNotifier notifier = resolveNotifier(channel);
        try {
            notifier.send(normalized, code, scene, ttl);
        } catch (Exception e) {
            // 投递失败必须把码删掉：否则这个码还能被用，而用户永远收不到
            redisOp(() -> {
                redis.delete(codeKey);
                return null;
            });
            log.error("验证码投递失败: scene={}, channel={}, target={}, notifier={}",
                    scene.getKey(), channel.getKey(), ContactMask.of(channel, normalized), notifier.name(), e);
            throw new BizException(ResultCode.VERIFY_SEND_FAILED.getCode(),
                    "验证码发送失败：" + shortMessage(e));
        }

        // ---------- 写冷却与计数 ----------
        int cooldown = safeInt(properties.getResendIntervalSeconds(), 60);
        long secondsToMidnight = secondsToMidnight();
        redisOp(() -> {
            redis.opsForValue().set(cooldownKey, "1", Duration.ofSeconds(cooldown));
            redis.opsForValue().increment(dailyTargetKey);
            // 计数 key 每天零点自然过期，不需要额外的清理任务
            redis.expire(dailyTargetKey, Duration.ofSeconds(secondsToMidnight));
            if (dailyIpKey != null) {
                redis.opsForValue().increment(dailyIpKey);
                redis.expire(dailyIpKey, Duration.ofSeconds(secondsToMidnight));
            }
            return null;
        });

        // ---------- 组装返回 ----------
        SendVerifyCodeVo vo = new SendVerifyCodeVo();
        vo.setChannel(channel.getKey());
        vo.setTargetMasked(ContactMask.of(channel, normalized));
        vo.setCooldownSeconds(cooldown);
        vo.setExpireSeconds(ttl);

        boolean echo = Boolean.TRUE.equals(properties.getEchoCode());
        if (echo) {
            vo.setDebugCode(code);
            vo.setNotice("【开发模式】验证码未真正发送给用户，已直接回显：" + code
                    + "（仅本地演示，部署前请关闭 echo-code）");
        } else if (channel == ContactChannel.EMAIL) {
            vo.setNotice("验证码已发送至 " + vo.getTargetMasked() + "，请查收邮件（含垃圾箱）");
        } else {
            vo.setNotice("验证码已发送至 " + vo.getTargetMasked());
        }

        log.info("验证码已发送: scene={}, channel={}, target={}, notifier={}, echo={}",
                scene.getKey(), channel.getKey(), vo.getTargetMasked(), notifier.name(), echo);
        return vo;
    }

    // ==================================================================================
    // 校验
    // ==================================================================================

    @Override
    public void verifyAndConsume(VerifyScene scene, ContactChannel channel, String target, String code) {
        String normalized = normalize(channel, target);
        if (code == null || code.isBlank()) {
            throw new BizException(ResultCode.VERIFY_CODE_ERROR.getCode(), "请输入验证码");
        }
        String codeKey = key(KEY_CODE, scene, channel, normalized);

        String stored = redisOp(() -> redis.opsForValue().get(codeKey));
        if (stored == null) {
            throw new BizException(ResultCode.VERIFY_CODE_ERROR);
        }

        String expectCode;
        int attempts;
        int sep = stored.indexOf(SEP);
        if (sep < 0) {
            expectCode = stored;
            attempts = 0;
        } else {
            expectCode = stored.substring(0, sep);
            attempts = (int) toLong(stored.substring(sep + 1));
        }

        if (!expectCode.equals(code.trim())) {
            // 用新变量而不是 attempts++：lambda 只能捕获「effectively final」的变量，
            // 自增过的 attempts 不满足条件（编译直接报错）。写成新变量既满足要求，
            // 也顺手把「本次是第几次错误」这件事表达清楚。
            int newAttempts = attempts + 1;
            int maxAttempts = safeInt(properties.getMaxAttempts(), 5);
            if (newAttempts >= maxAttempts) {
                // 达到上限立刻作废：6 位数字只有一百万种，不限次数等于没设验证码
                redisOp(() -> {
                    redis.delete(codeKey);
                    return null;
                });
                log.warn("验证码输错次数超限，已作废: scene={}, target={}",
                        scene.getKey(), ContactMask.of(channel, normalized));
                throw new BizException(ResultCode.VERIFY_CODE_ERROR.getCode(),
                        "验证码错误次数过多，请重新获取");
            }
            // 保留原剩余有效期，只更新错误次数
            Long remain = redisOp(() -> redis.getExpire(codeKey, TimeUnit.SECONDS));
            redisOp(() -> {
                redis.opsForValue().set(codeKey, expectCode + SEP + newAttempts,
                        Duration.ofSeconds(remain == null || remain <= 0
                                ? safeInt(properties.getTtlSeconds(), 300) : remain));
                return null;
            });
            throw new BizException(ResultCode.VERIFY_CODE_ERROR.getCode(),
                    "验证码错误，还可以再试 " + (maxAttempts - newAttempts) + " 次");
        }

        // 校验通过即作废：一次性消费，避免同一个码被重放
        redisOp(() -> {
            redis.delete(codeKey);
            return null;
        });
        log.info("验证码校验通过: scene={}, target={}", scene.getKey(), ContactMask.of(channel, normalized));
    }

    // ==================================================================================
    // 内部
    // ==================================================================================

    /**
     * 选择实际使用的发送器。
     *
     * 邮箱：配好了 SMTP 就用真实投递；没配 SMTP 时，只有在开着 echo 的本地环境才
     *      退化成「只打日志 + 页面回显」，否则明确报错 —— 不能让人以为邮件发出去了。
     * 手机号：目前只有开发模式实现（短信需要企业资质，见 ContactChannel 的注释）。
     */
    private CodeNotifier resolveNotifier(ContactChannel channel) {
        if (channel == ContactChannel.EMAIL) {
            if (smtpCodeNotifier.available()) {
                return smtpCodeNotifier;
            }
            if (Boolean.TRUE.equals(properties.getEchoCode())) {
                log.warn("SMTP 未配置，邮箱验证码降级为开发模式（验证码只回显给前端）");
                return devCodeNotifier;
            }
            throw new BizException(ResultCode.VERIFY_SEND_FAILED.getCode(),
                    "邮件服务未配置，暂时无法发送邮箱验证码，请改用手机号或联系管理员");
        }
        return devCodeNotifier;
    }

    /** 手机号去空格、邮箱去空格并转小写（邮箱域名不区分大小写，统一小写避免同一邮箱算成两个目标） */
    private String normalize(ContactChannel channel, String target) {
        String value = target == null ? "" : target.trim();
        return channel == ContactChannel.EMAIL ? value.toLowerCase(Locale.ROOT) : value;
    }

    private void validateTarget(ContactChannel channel, String target) {
        if (target.isBlank()) {
            throw new BizException(ResultCode.VERIFY_PARAM_ERROR.getCode(),
                    "请填写接收验证码的" + channel.getDesc());
        }
        boolean ok = channel == ContactChannel.EMAIL
                ? EMAIL_PATTERN.matcher(target).matches()
                : PHONE_PATTERN.matcher(target).matches();
        if (!ok) {
            throw new BizException(ResultCode.VERIFY_PARAM_ERROR.getCode(),
                    channel.getDesc() + "格式不正确");
        }
    }

    private String generateCode() {
        boolean echo = Boolean.TRUE.equals(properties.getEchoCode());
        String fixed = properties.getFixedCode();
        // 固定码只在回显模式下生效：双重把关，避免生产环境被误配成一个固定验证码
        if (echo && fixed != null && !fixed.isBlank()) {
            return fixed.trim();
        }
        int length = Math.min(Math.max(safeInt(properties.getLength(), 6), 4), 10);
        StringBuilder sb = new StringBuilder(length);
        for (int i = 0; i < length; i++) {
            sb.append(RANDOM.nextInt(10));
        }
        return sb.toString();
    }

    private static String key(String template, VerifyScene scene, ContactChannel channel, String target) {
        return String.format(template, scene.getKey(), channel.getKey(), target);
    }

    /** 距离今天 24:00 还有多少秒，用于让每日计数在零点自然归零 */
    private static long secondsToMidnight() {
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime midnight = now.toLocalDate().plusDays(1).atStartOfDay();
        long seconds = Duration.between(now, midnight).getSeconds();
        return Math.max(seconds, 1L);
    }

    private static int safeInt(Integer value, int fallback) {
        return value == null || value <= 0 ? fallback : value;
    }

    private static long toLong(String value) {
        if (value == null || value.isBlank()) {
            return 0L;
        }
        try {
            return Long.parseLong(value.trim());
        } catch (NumberFormatException e) {
            return 0L;
        }
    }

    /**
     * 把 Redis 异常包装成能看懂的提示。
     *
     * 这里刻意【不做】「Redis 挂了就跳过校验」的降级：
     * 那等于把验证码变成可选的，安全性直接归零。
     * 宁可让注册暂时不可用，也不能让一个错误的验证码通过。
     */
    private <T> T redisOp(Supplier<T> action) {
        try {
            return action.get();
        } catch (BizException e) {
            throw e;
        } catch (Exception e) {
            log.error("验证码存储不可用（Redis 异常）", e);
            throw new BizException(ResultCode.FAIL.getCode(),
                    "验证码服务暂时不可用（Redis 连接失败），请稍后再试");
        }
    }

    private static String shortMessage(Exception e) {
        // SMTP 的原始报错是英文 + 一长串协议码，直接甩给用户完全没法处理，这里翻译常见几种。
        // 550：QQ/163 在「收件地址不存在、该号码没开通邮箱」时都返回它
        if (e instanceof SMTPSendFailedException && String.valueOf(e.getMessage()).contains("550")) {
            return "收件邮箱不存在或被拒收，请检查邮箱地址是否填写正确（QQ 号需已开通 QQ 邮箱）";
        }
        if (e instanceof AuthenticationFailedException
                || String.valueOf(e.getMessage()).contains("535")) {
            return "发件邮箱认证失败，请检查账号与授权码是否有效";
        }

        String message = e.getMessage();
        if (message == null || message.isBlank()) {
            return e.getClass().getSimpleName();
        }
        String oneLine = message.replaceAll("\\s+", " ").trim();
        return oneLine.length() <= 120 ? oneLine : oneLine.substring(0, 120) + "...";
    }
}
