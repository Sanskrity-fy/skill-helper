package com.skillhelper.user.dto;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName UpdateProfileDto.java
 */
/**
 * 个人资料维护入参（个人中心）。
 *
 * 字段语义刻意分成两种，前端可以只提交改动的那几个：
 *   null  -> 不修改这个字段
 *   ""    -> 清空这个字段（落库为 null）
 *
 * 【为什么不做「整体覆盖」】
 *   整体覆盖要求前端每次把全部字段回传，漏传一个就会把该字段抹掉；
 *   而资料页有很多入口（工作台弹窗、未来的独立资料页），
 *   漏传是迟早的事，且这种 bug 表现为「用户的真实姓名莫名其妙被清空了」，
 *   排查起来非常费劲。用「null 表示不改」把风险降到最低。
 *
 * 账号（username）不在这里：账号是登录凭据，改它等于换身份，
 * 真要支持应该单开一个「修改账号」流程并做二次验证，不该混进资料维护。
 */
@Data
public class UpdateProfileDto {

    @Size(max = 30, message = "真实姓名不能超过 30 个字符")
    private String realName;

    @Size(max = 50, message = "昵称不能超过 50 个字符")
    private String nickname;

    /** 手机号：null 不改，"" 清空，非空则校验格式并要求全局唯一 */
    @Pattern(regexp = "^$|^1[3-9]\\d{9}$", message = "手机号格式不正确")
    private String phone;

    /** 邮箱：null 不改，"" 清空，非空则校验格式并要求全局唯一 */
    @Pattern(regexp = "^$|^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$",
            message = "邮箱格式不正确")
    @Size(max = 100, message = "邮箱长度不能超过 100 个字符")
    private String email;
}
