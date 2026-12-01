package com.skillhelper.user.notify;

import com.skillhelper.user.enums.ContactChannel;
import com.skillhelper.user.enums.VerifyScene;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName DevCodeNotifier.java
 */

/**
 * 开发模式「发送器」：不真的发信，只把验证码写日志。
 *
 * 它有两种被使用的场景，性质完全不同，代码注释里必须分清：
 *
 * 1)【手机号的唯一实现】—— 这是设计如此，不是偷懒。
 *    真实短信需要企业实名 + 签名报备 + 模板审核，个人毕设项目拿不到资质。
 *    等将来接上阿里云短信，新增一个 supports()==PHONE 的实现类即可，
 *    本类会自动退居为「没有短信实现时的兜底」。
 *
 * 2)【邮箱的后备实现】—— 只有在「没配 SMTP」且「开了 echo-code」时才走这里。
 *    目的是让本地开发不配邮件服务器也能把注册/找回密码流程跑通。
 *    如果没开 echo-code，邮箱通道会明确报「邮件服务未配置」，而不是走这里假装成功 ——
 *    那样用户会一直等一封永远不会来的邮件。
 *
 * 安全性由 VerifyCodeProperties.echoCode 把关：
 *   日志在服务端，只有能看服务器的人看得到，本身不构成泄露；
 *   真正危险的是「把验证码回传给前端」，那件事在 VerifyCodeService 里由 echoCode 控制。
 */
@Slf4j
@Component
public class DevCodeNotifier implements CodeNotifier {

    @Override
    public ContactChannel supports() {
        // null = 兜底：任何通道在没有更合适的实现时都可以用它
        return null;
    }

    @Override
    public boolean available() {
        // 兜底实现永远可用：它不依赖任何外部服务
        return true;
    }

    @Override
    public void send(String target, String code, VerifyScene scene, int ttlSeconds) {
        int minutes = Math.max(1, ttlSeconds / 60);
        log.warn("""
                
                ==================== 验证码（开发模式，未真正发送） ====================
                  场景：{}
                  通道：模拟发送，目标：{}
                  验证码：{}
                  有效期：{} 分钟
                  说明：短信通道需要企业资质，本项目未接入；此码仅供本地联调与答辩演示。
                       若已在 application-dev-secret.yml 打开 echo-code，页面会直接显示该码。
                ======================================================================""",
                scene.getDesc(), target, code, minutes);
    }
}
