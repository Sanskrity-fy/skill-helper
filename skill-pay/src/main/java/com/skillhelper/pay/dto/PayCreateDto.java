package com.skillhelper.pay.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName PayCreateDto.java
 */
/**
 * 发起支付入参。
 *
 * 只有订单号，没有金额 —— 金额一律由订单服务给出，
 * 否则「前端传 0.01」就能把 999 的服务买走。
 */
@Data
public class PayCreateDto {

    @NotBlank(message = "订单号不能为空")
    private String orderNo;
}
