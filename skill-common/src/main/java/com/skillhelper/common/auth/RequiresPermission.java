package com.skillhelper.common.auth;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName RequiresPermission.java
 */
/**
 * 标注接口所需权限码，由 {@link AuthInterceptor} 校验。
 *
 * 用法：
 *   &#64;RequiresPermission("order:pay")            // 需要「支付」权限
 *   &#64;RequiresPermission({"order:pay","order:accept"}) // 满足其一即可
 *   &#64;RequiresPermission(value={"a","b"}, requireAll=true) // 必须同时满足
 *
 * 可标在方法上，也可标在 Controller 类上（类级对全部方法生效）。
 * 标注了本注解的接口如果拿不到用户身份，会直接返回 401 未登录。
 * 未标注的接口不校验登录状态（公开接口）。
 */
@Target({ElementType.METHOD, ElementType.TYPE})
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface RequiresPermission {

    /** 所需权限码，例如 order:pay；满足其中任意一个即放行（requireAll=true 时需全部满足） */
    String[] value();

    /** true=必须同时拥有 value 中全部权限；false（默认）=拥有任意一个即可 */
    boolean requireAll() default false;
}
