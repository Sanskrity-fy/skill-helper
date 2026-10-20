package com.skillhelper.user.dto;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;
/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @create 2026-10-12 09:42
 * @project skill-helper
 * @fileName LoginDto.java
 */

@Data
public class LoginDto {

    @NotBlank(message = "账号不能为空")
    private String username;

    @NotBlank(message = "密码不能为空")
    private String password;
}