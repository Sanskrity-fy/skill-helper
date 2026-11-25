package com.skillhelper.user.utils;

import javax.imageio.ImageIO;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.security.SecureRandom;
import java.util.Base64;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName CaptchaImageUtil.java
 */
/**
 * 图形验证码绘制工具（纯 JDK Java2D，不引第三方依赖）。
 *
 * 【为什么不用 hutool-captcha / kaptcha】
 *   它们当然更省事，但会多引一个第三方包 —— 本项目之前已经被
 *   「离线仓库缺 groovy 4.0.21」坑过一次。验证码的绘制逻辑本身只有几十行，
 *   用 JDK 自带的 Java2D 写死，既没有依赖风险，也能在论文里讲清楚实现细节
 *   （字号/旋转/干扰线/噪点各是什么作用）。
 *
 * 【为什么字符集去掉了 0O1IL】
 *   这 5 个字符在多数无衬线字体里高度相似，用户肉眼分不清「是输了 0 还是 O」，
 *   会白白增加「明明输对了却提示错误」的挫败感。去掉之后有效字符 32 个，
 *   4 位组合刚好 32^4 ≈ 105 万种，对图形验证码的防护强度足够。
 *
 * 【无头环境】
 *   Spring Boot 默认 java.awt.headless=true，AWT 的窗口类不可用，
 *   但 BufferedImage + Graphics2D 的离屏绘制在 headless 下完全正常 —— 这是服务端
 *   生成图片的标准做法，不需要额外配置。
 */
public final class CaptchaImageUtil {

    private CaptchaImageUtil() {
    }

    /** 去掉了 0 O 1 I L 这五个易混字符 */
    private static final String CHARS = "23456789ABCDEFGHJKLMNPQRSTUVWXYZ";

    private static final int WIDTH = 120;
    private static final int HEIGHT = 40;

    /** 验证码字符个数 */
    public static final int CODE_LENGTH = 4;

    private static final SecureRandom RANDOM = new SecureRandom();

    /**
     * 生成随机验证码（大写）。
     *
     * 用 SecureRandom 而不是 Random：Random 的种子可预测，
     * 攻击者拿到连续若干次验证码后能推算出后续结果，图形验证码就形同虚设。
     */
    public static String randomCode() {
        StringBuilder sb = new StringBuilder(CODE_LENGTH);
        for (int i = 0; i < CODE_LENGTH; i++) {
            sb.append(CHARS.charAt(RANDOM.nextInt(CHARS.length())));
        }
        return sb.toString();
    }

    /**
     * 把验证码画成 PNG，返回可直接放进 &lt;img src="..."&gt; 的 data URI。
     *
     * 为什么返回 base64 而不是写文件/返回二进制流：
     *   图片只有几 KB，塞进 JSON 里前端一句 &lt;img :src="vo.image"&gt; 就能用，
     *   不需要额外的静态资源映射、也不需要处理图片缓存与清理。
     *
     * @param code 要绘制的验证码文本
     * @return data:image/png;base64,...
     */
    public static String renderDataUri(String code) {
        BufferedImage image = new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,
                    RenderingHints.VALUE_TEXT_ANTIALIAS_ON);

            // 1. 浅色背景：不用纯白，纯白底上的深色噪点对比过强，反而干扰识别
            g.setColor(new Color(244, 246, 251));
            g.fillRect(0, 0, WIDTH, HEIGHT);

            // 2. 干扰线：8 条细线，颜色贴近背景，目的是打断字符轮廓而不至于看不清
            g.setStroke(new BasicStroke(1.2f));
            for (int i = 0; i < 8; i++) {
                g.setColor(randomColor(170, 220));
                g.drawLine(RANDOM.nextInt(WIDTH), RANDOM.nextInt(HEIGHT),
                        RANDOM.nextInt(WIDTH), RANDOM.nextInt(HEIGHT));
            }

            // 3. 噪点：40 个随机像素点
            for (int i = 0; i < 40; i++) {
                g.setColor(randomColor(150, 220));
                g.fillRect(RANDOM.nextInt(WIDTH), RANDOM.nextInt(HEIGHT), 2, 2);
            }

            // 4. 字符：每个字独立旋转 + 独立颜色 + 独立基线偏移
            //    逐字变换是防机器识别的关键 —— 整行等距排列的字符极易被模板匹配切分
            int step = WIDTH / (code.length() + 1);
            for (int i = 0; i < code.length(); i++) {
                AffineTransform saved = g.getTransform();

                double angle = (RANDOM.nextDouble() - 0.5) * 0.5; // ±0.25 弧度 ≈ ±14°
                int x = step * (i + 1) - 8;
                int y = HEIGHT / 2 + 8 + RANDOM.nextInt(7) - 3;

                g.rotate(angle, x, y);
                g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 26 + RANDOM.nextInt(4)));
                g.setColor(randomColor(20, 120));
                g.drawString(String.valueOf(code.charAt(i)), x, y);

                g.setTransform(saved);
            }
        } finally {
            // Graphics2D 持有本地资源，必须 dispose，否则高频刷验证码会持续吃内存
            g.dispose();
        }

        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            ImageIO.write(image, "png", out);
            return "data:image/png;base64," + Base64.getEncoder().encodeToString(out.toByteArray());
        } catch (IOException e) {
            // 内存里画图不会真的发生 IO 异常，这里只做兜底
            throw new IllegalStateException("验证码图片生成失败", e);
        }
    }

    private static Color randomColor(int min, int max) {
        int range = max - min;
        return new Color(min + RANDOM.nextInt(range),
                min + RANDOM.nextInt(range),
                min + RANDOM.nextInt(range));
    }
}
