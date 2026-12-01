package com.skillhelper.user.notify;

import com.skillhelper.user.config.MailProperties;
import com.skillhelper.user.enums.ContactChannel;
import com.skillhelper.user.enums.VerifyScene;
import jakarta.mail.Authenticator;
import jakarta.mail.Message;
import jakarta.mail.PasswordAuthentication;
import jakarta.mail.Session;
import jakarta.mail.Transport;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.Properties;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName SmtpCodeNotifier.java
 */

/**
 * 邮箱验证码发送（真实 SMTP 投递）。
 *
 * 直接用 jakarta.mail 的 Session + Transport，不走 Spring 的 JavaMailSender ——
 * 那个类在 spring-context-support 里，而本项目本地仓库凑不齐 Boot 3.2.5 对应的版本
 * （见 skill-user/pom.xml 的注释）。原生 API 反而更短、依赖更少。
 *
 * 两个容易踩的点：
 *   1. 认证用的是「SMTP 授权码」而不是邮箱登录密码，用密码会得到 535 认证失败；
 *   2. 465 走 SSL（ssl.enable）、587 走 STARTTLS（starttls.enable），
 *      两个同时开会握手失败。这里按端口自动推导，避免人工配错。
 */
@Slf4j
@Component
public class SmtpCodeNotifier implements CodeNotifier {

    private final MailProperties properties;

    public SmtpCodeNotifier(MailProperties properties) {
        this.properties = properties;
    }

    @Override
    public ContactChannel supports() {
        return ContactChannel.EMAIL;
    }

    @Override
    public boolean available() {
        return properties.ready();
    }

    @Override
    public void send(String target, String code, VerifyScene scene, int ttlSeconds) throws Exception {
        Session session = Session.getInstance(buildProperties(), new Authenticator() {
            @Override
            protected PasswordAuthentication getPasswordAuthentication() {
                return new PasswordAuthentication(properties.getUsername(), properties.getPassword());
            }
        });

        MimeMessage message = new MimeMessage(session);
        message.setFrom(new InternetAddress(properties.effectiveFrom(),
                properties.getFromName(), StandardCharsets.UTF_8.name()));
        // strict=true：拒绝 "a@b.com\r\nBcc: xxx" 这类带换行的地址。
        // target 对注册场景来说是用户输入，不做严格解析就是邮件头注入漏洞。
        message.setRecipient(Message.RecipientType.TO, new InternetAddress(target, true));
        message.setSubject(subjectOf(scene), StandardCharsets.UTF_8.name());
        message.setText(bodyOf(code, scene, ttlSeconds), StandardCharsets.UTF_8.name(), "plain");
        message.setSentDate(new Date());

        Transport.send(message);
        log.info("验证码邮件已投递: scene={}, target={}", scene.getKey(), mask(target));
    }

    // ------------------------------------------------------------------
    // 内部
    // ------------------------------------------------------------------

    private Properties buildProperties() {
        Properties props = new Properties();
        props.put("mail.transport.protocol", "smtp");
        props.put("mail.smtp.host", properties.getHost());
        props.put("mail.smtp.port", String.valueOf(properties.getPort()));
        props.put("mail.smtp.auth", "true");

        // 超时必须显式设：默认值是「无限等待」，
        // 一旦 SMTP 服务端卡住，注册接口会跟着挂住，前端只会看到一直转圈
        int timeout = properties.getTimeoutMs() == null ? 10000 : properties.getTimeoutMs();
        props.put("mail.smtp.connectiontimeout", String.valueOf(timeout));
        props.put("mail.smtp.timeout", String.valueOf(timeout));
        props.put("mail.smtp.writetimeout", String.valueOf(timeout));

        // 按端口推导加密方式，避免人工把 ssl 和 starttls 都打开
        boolean starttls = Boolean.TRUE.equals(properties.getStarttlsEnabled());
        boolean ssl = Boolean.TRUE.equals(properties.getSslEnabled()) && !starttls;
        if (ssl) {
            props.put("mail.smtp.ssl.enable", "true");
            // 校验服务器证书域名，否则中间人可以伪造 SMTP 服务器骗走授权码
            props.put("mail.smtp.ssl.checkserveridentity", "true");
        }
        if (starttls) {
            props.put("mail.smtp.starttls.enable", "true");
            props.put("mail.smtp.starttls.required", "true");
            props.put("mail.smtp.ssl.checkserveridentity", "true");
        }
        return props;
    }

    private String subjectOf(VerifyScene scene) {
        return "【技能接单交易平台】" + scene.getDesc() + "验证码";
    }

    /**
     * 纯文本正文而不是 HTML。
     *
     * 理由：纯文本没有转义问题、不会被各大邮箱判成营销邮件、也不会因为
     * 客户端屏蔽图片而显示成一片空白。验证码邮件的信息量本来就适合纯文本。
     */
    private String bodyOf(String code, VerifyScene scene, int ttlSeconds) {
        int minutes = Math.max(1, ttlSeconds / 60);
        return "您好：\n\n"
                + "您正在进行「" + scene.getDesc() + "」操作，验证码是：\n\n"
                + "    " + code + "\n\n"
                + "该验证码 " + minutes + " 分钟内有效，请勿转发给他人。\n"
                + "如果这不是您本人的操作，请忽略本邮件，您的账号不会有任何变化。\n\n"
                + "—— 技能接单交易平台（本邮件由系统自动发送，请勿直接回复）";
    }

    /** 日志里不打完整邮箱：审计需要能定位到人，但不需要把联系方式留在日志文件里 */
    static String mask(String target) {
        if (target == null || target.isBlank()) {
            return "";
        }
        int at = target.indexOf('@');
        if (at > 0) {
            String name = target.substring(0, at);
            String domain = target.substring(at);
            if (name.length() <= 2) {
                return name.charAt(0) + "***" + domain;
            }
            return name.charAt(0) + "***" + name.charAt(name.length() - 1) + domain;
        }
        if (target.length() >= 11) {
            return target.substring(0, 3) + "****" + target.substring(target.length() - 4);
        }
        return "***";
    }
}
