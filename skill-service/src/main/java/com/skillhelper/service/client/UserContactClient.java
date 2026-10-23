package com.skillhelper.service.client;

import com.skillhelper.common.contact.UserContactVo;
import com.skillhelper.common.result.Result;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.List;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName UserContactClient.java
 */
/**
 * 调用 skill-user 的内部接口批量查卖家手机号 / 默认地址。
 *
 * 与 UserAuthClient 用同一个 url 开关（skillhelper.user-service-url）：
 * 空串 = 走 Nacos 服务发现；填 http://127.0.0.1:8081 = 本地直连。
 *
 * 这里直接 @Resource 注入即可，不需要像 RemotePermissionProvider 那样用 ObjectProvider：
 * 那个循环依赖是「Feign → WebMvc → AuthWebMvcConfigurer → PermissionProvider」造成的，
 * 本类只被普通 Service 注入，不参与那条链。
 *
 * contextId 必须显式写：本类与 UserAuthClient 同指向 skill-user，
 * Feign 默认拿 service name 当上下文 id，两个客户端会同名冲突并导致启动失败
 * （The bean 'skill-user.FeignClientSpecification' could not be registered）。
 */
@FeignClient(name = "skill-user", contextId = "userContactClient",
        path = "/internal/contact", url = "${skillhelper.user-service-url:}")
public interface UserContactClient {

    /** 批量查：?ids=1,2,3 */
    @GetMapping("/batch")
    Result<List<UserContactVo>> listContacts(@RequestParam("ids") List<Long> ids);
}
