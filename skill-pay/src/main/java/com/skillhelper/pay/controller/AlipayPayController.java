package com.skillhelper.pay.controller;

import com.skillhelper.common.result.Result;
import com.skillhelper.pay.dto.PayCreateDto;
import com.skillhelper.pay.dto.PayQueryDto;
import com.skillhelper.pay.service.AlipayPayService;
import com.skillhelper.pay.vo.PayCreateVo;
import com.skillhelper.pay.vo.PayQueryVo;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName AlipayPayController.java
 */
/**
 * 支付宝沙箱支付接口。
 *
 * 路径带 /pay 前缀：网关注册了 /pay/** 到 skill-pay。
 *
 * 唯一不需要 token 的是 /pay/alipay/notify —— 它是支付宝服务器回调的，
 * 不可能带我们的 JWT，所以必须放进网关注册的白名单；
 * 安全性靠「验签 + app_id 校验」保证，而不是靠登录态。
 */
@Slf4j
@RestController
@RequestMapping("/pay/alipay")
public class AlipayPayController {

    @Resource
    private AlipayPayService alipayPayService;

    /**
     * 支付宝沙箱是否已配置完整（免权限、需登录）。
     *
     * 前端在订单页据此决定要不要显示「支付宝沙箱支付」入口：
     * 沙箱密钥失效 / 没配时只留「模拟支付」，避免用户点了才发现报错。
     */
    @GetMapping("/ready")
    public Result<Boolean> ready() {
        return Result.success(alipayPayService.isAlipayReady());
    }

    /**
     * 发起支付：body = { orderNo }
     *
     * 返回支付宝表单 formHtml 与跳转链接 payUrl，前端二选一使用。
     */
    @PostMapping("/create")
    public Result<PayCreateVo> create(@RequestBody @Valid PayCreateDto dto) {
        return Result.success(alipayPayService.createPay(dto.getOrderNo()));
    }

    /**
     * 支付宝异步通知（form-urlencoded，由支付宝服务器 POST 过来）。
     *
     * 返回值必须是纯文本 "success"：支付宝只认这个标记，回别的会按自己的策略重试。
     * 所以这里【不能】返回 Result 信封，也不能让异常冒泡成 JSON。
     */
    @PostMapping("/notify")
    public String notify(HttpServletRequest request) {
        Map<String, String> params = new LinkedHashMap<>();
        request.getParameterMap().forEach((key, values) -> {
            if (values != null && values.length > 0) {
                params.put(key, values[0]);
            }
        });
        try {
            String result = alipayPayService.handleNotify(params);
            log.info("支付宝异步通知处理完成: outTradeNo={}, tradeStatus={}, result={}",
                    params.get("out_trade_no"), params.get("trade_status"), result);
            return result;
        } catch (Exception e) {
            log.error("支付宝异步通知处理异常: outTradeNo={}", params.get("out_trade_no"), e);
            return "fail";
        }
    }

    /**
     * 主动查询支付结果：body = { orderNo } 或 { outTradeNo }
     *
     * 用途：本地开发时支付宝的异步通知到不了（notify_url 不可公网访问），
     * 买家从支付宝返回前端页面后由前端调一次，服务端去问支付宝「这笔到底付没付」。
     * 生产上这也是对账/补偿的常用手段。
     */
    @PostMapping("/query")
    public Result<PayQueryVo> query(@RequestBody PayQueryDto dto) {
        return Result.success(alipayPayService.queryPay(dto.getOrderNo(), dto.getOutTradeNo()));
    }
}
