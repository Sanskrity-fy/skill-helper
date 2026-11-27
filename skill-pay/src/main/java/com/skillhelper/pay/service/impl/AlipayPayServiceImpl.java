package com.skillhelper.pay.service.impl;

import com.alipay.api.AlipayApiException;
import com.alipay.api.AlipayClient;
import com.alipay.api.internal.util.AlipaySignature;
import com.alipay.api.request.AlipayTradePagePayRequest;
import com.alipay.api.request.AlipayTradeQueryRequest;
import com.alipay.api.response.AlipayTradePagePayResponse;
import com.alipay.api.response.AlipayTradeQueryResponse;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.skillhelper.common.auth.UserContext;
import com.skillhelper.common.exception.BizException;
import com.skillhelper.common.mq.PayMqConstants;
import com.skillhelper.common.mq.PayResultMessage;
import com.skillhelper.common.order.OrderPayInfoVo;
import com.skillhelper.common.result.Result;
import com.skillhelper.common.result.ResultCode;
import com.skillhelper.pay.client.OrderPayClient;
import com.skillhelper.pay.config.AlipayProperties;
import com.skillhelper.pay.entity.TPayRecord;
import com.skillhelper.pay.mapper.TPayRecordMapper;
import com.skillhelper.pay.service.AlipayPayService;
import com.skillhelper.pay.vo.PayCreateVo;
import com.skillhelper.pay.vo.PayQueryVo;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName AlipayPayServiceImpl.java
 */
@Slf4j
@Service
public class AlipayPayServiceImpl implements AlipayPayService {

    /** 支付宝交易状态（文档里的固定字符串） */
    private static final String TRADE_SUCCESS = "TRADE_SUCCESS";
    private static final String TRADE_FINISHED = "TRADE_FINISHED";
    private static final String TRADE_CLOSED = "TRADE_CLOSED";
    private static final String WAIT_BUYER_PAY = "WAIT_BUYER_PAY";

    /**
     * 允许发起/重复发起支付的订单状态，直接复用 common 的枚举定义：
     * WAIT_PAY（待支付）/ PAYING（支付中）/ PAY_FAIL（支付失败，允许重试）。
     *
     * 之所以不在这里再写一份 List.of("WAIT_PAY", ...)：
     * 订单状态已经从数字码改成枚举名，这个白名单是「跨服务契约」，
     * 两边各写一份迟早漂移 —— 典型事故是 order 侧新增了可支付状态、pay 侧没跟上。
     */
    private static final java.util.List<String> PAYABLE_ORDER_STATUSES =
            com.skillhelper.common.Enum.OrderStatusEnum.payableCodes();

    private static final String PRODUCT_CODE = "FAST_INSTANT_TRADE_PAY";

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Resource
    private AlipayProperties alipayProperties;
    @Resource
    private AlipayClient alipayClient;
    @Resource
    private TPayRecordMapper payRecordMapper;
    @Resource
    private OrderPayClient orderPayClient;
    @Resource
    private RabbitTemplate rabbitTemplate;

    // ------------------------------------------------------------------
    // 发起支付
    // ------------------------------------------------------------------

    @Override
    public PayCreateVo createPay(String orderNo) {
        Long userId = currentUserId();
        if (orderNo == null || orderNo.isBlank()) {
            throw new BizException(ResultCode.PARAM_ERROR.getCode(), "订单号不能为空");
        }
        requireAlipayReady();

        // 1. 订单归属与状态：金额只认订单服务给的
        OrderPayInfoVo order = fetchOrder(orderNo);
        if (!userId.equals(order.getBuyerUserId())) {
            throw new BizException(ResultCode.FORBIDDEN.getCode(), "只能为自己的订单付款");
        }
        if (order.getOrderStatus() == null || !PAYABLE_ORDER_STATUSES.contains(order.getOrderStatus())) {
            throw new BizException(ResultCode.PARAM_ERROR.getCode(),
                    "当前订单状态不能支付（订单状态="
                            + com.skillhelper.common.Enum.OrderStatusEnum.descOf(order.getOrderStatus()) + "）");
        }

        // 2. 订单标为「支付中」：失败就中断，避免"用户付了钱但订单还显示待支付"
        markPaying(orderNo);

        // 3. 一次支付尝试一个 out_trade_no：支付宝对同一个 out_trade_no 只受理一笔交易，
        //    重试时换新的，才不会撞上上一笔已关闭的交易
        String outTradeNo = orderNo + "_" + System.currentTimeMillis();
        TPayRecord record = new TPayRecord();
        record.setOrderNo(orderNo);
        record.setOutTradeNo(outTradeNo);
        record.setPayAmount(order.getPayAmount());
        record.setPayStatus(0);
        record.setPayType(1);
        record.setIsDeleted(0);
        record.setCreateTime(LocalDateTime.now());
        record.setUpdateTime(LocalDateTime.now());
        payRecordMapper.insert(record);

        // 4. 组装支付宝 PC 网页支付请求
        String subject = order.getSubject() == null || order.getSubject().isBlank()
                ? alipayProperties.getSubjectPrefix() + "：" + orderNo
                : order.getSubject();

        AlipayTradePagePayRequest request = new AlipayTradePagePayRequest();
        request.setNotifyUrl(alipayProperties.getNotifyUrl());
        request.setReturnUrl(alipayProperties.getReturnUrl());
        request.setBizContent(buildPagePayBizContent(outTradeNo, order.getPayAmount(), subject));

        PayCreateVo vo = new PayCreateVo();
        vo.setOrderNo(orderNo);
        vo.setOutTradeNo(outTradeNo);
        vo.setPayAmount(order.getPayAmount());
        vo.setSubject(subject);

        // 5. 两种形态都给（POST 表单 + GET 链接），前端取一个用即可
        try {
            // pageExecute 只在本地拼装请求，不会真的访问支付宝网关
            vo.setFormHtml(alipayClient.pageExecute(request).getBody());
        } catch (AlipayApiException e) {
            log.warn("生成支付宝 POST 表单失败: {}", e.getMessage());
        }
        try {
            vo.setPayUrl(alipayClient.pageExecute(request, "GET").getBody());
        } catch (AlipayApiException e) {
            log.warn("生成支付宝 GET 链接失败: {}", e.getMessage());
        }
        if ((vo.getFormHtml() == null || vo.getFormHtml().isBlank())
                && (vo.getPayUrl() == null || vo.getPayUrl().isBlank())) {
            throw new BizException(ResultCode.FAIL.getCode(), "生成支付宝支付页失败，请检查支付宝配置");
        }

        log.info("发起支付宝支付: orderNo={}, outTradeNo={}, amount={}",
                orderNo, outTradeNo, order.getPayAmount().toPlainString());
        return vo;
    }

    // ------------------------------------------------------------------
    // 异步通知
    // ------------------------------------------------------------------

    @Override
    public String handleNotify(Map<String, String> params) {
        if (params == null || params.isEmpty()) {
            return "fail";
        }
        if (!alipayProperties.isReady()) {
            log.error("收到支付宝通知但本地未配置支付宝密钥，无法验签");
            return "fail";
        }

        // 1. 验签：不验签等于任何人都能伪造"支付成功"把订单点成已支付
        try {
            boolean verified = AlipaySignature.rsaCheckV1(params, alipayProperties.getAlipayPublicKey(),
                    "UTF-8", alipayProperties.getSignType());
            if (!verified) {
                log.warn("支付宝通知验签失败: outTradeNo={}", params.get("out_trade_no"));
                return "fail";
            }
        } catch (AlipayApiException e) {
            log.error("支付宝通知验签异常: {}", e.getMessage());
            return "fail";
        }

        // 2. 校验 app_id，防止别的应用的通知打进来
        if (!Objects.equals(alipayProperties.getAppId(), params.get("app_id"))) {
            log.warn("支付宝通知 app_id 不匹配: {}", params.get("app_id"));
            return "fail";
        }

        String outTradeNo = params.get("out_trade_no");
        String tradeNo = params.get("trade_no");
        String tradeStatus = params.get("trade_status");
        String totalAmount = params.get("total_amount");

        TPayRecord record = payRecordMapper.selectByOutTradeNo(outTradeNo);
        if (record == null) {
            log.warn("支付宝通知对应的支付流水不存在: outTradeNo={}", outTradeNo);
            return "fail";
        }
        checkAmount(record, totalAmount);

        if (TRADE_SUCCESS.equals(tradeStatus) || TRADE_FINISHED.equals(tradeStatus)) {
            markRecordPaid(record, tradeNo, toJson(params));
            publishResult(record, tradeNo, tradeStatus, toJson(params), true);
        } else if (TRADE_CLOSED.equals(tradeStatus)) {
            payRecordMapper.markFail(outTradeNo, toJson(params));
            publishResult(record, tradeNo, tradeStatus, toJson(params), false);
        } else {
            // WAIT_BUYER_PAY 等中间态：不回 success 也无所谓，但回 success 更省重试
            log.info("支付宝通知中间状态，忽略: outTradeNo={}, tradeStatus={}", outTradeNo, tradeStatus);
        }
        return "success";
    }

    // ------------------------------------------------------------------
    // 主动查询
    // ------------------------------------------------------------------

    @Override
    public PayQueryVo queryPay(String orderNo, String outTradeNo) {
        Long userId = currentUserId();
        requireAlipayReady();

        TPayRecord record;
        if (outTradeNo != null && !outTradeNo.isBlank()) {
            record = payRecordMapper.selectByOutTradeNo(outTradeNo);
        } else if (orderNo != null && !orderNo.isBlank()) {
            record = payRecordMapper.selectLatestByOrderNo(orderNo);
        } else {
            throw new BizException(ResultCode.PARAM_ERROR.getCode(), "orderNo 和 outTradeNo 至少传一个");
        }
        if (record == null) {
            throw new BizException(ResultCode.NOT_FOUND.getCode(),
                    "没有找到支付记录，请先在订单列表里点「去支付」");
        }

        // 归属校验：不能让 A 查询 B 的支付结果
        OrderPayInfoVo order = fetchOrder(record.getOrderNo());
        if (!userId.equals(order.getBuyerUserId())) {
            throw new BizException(ResultCode.FORBIDDEN.getCode(), "只能查询自己的支付结果");
        }

        String tradeStatus = null;
        // 只有还没成功的流水才值得去问支付宝（已成功的直接返回缓存结果，省一次远程调用）
        if (record.getPayStatus() == null || record.getPayStatus() == 0) {
            AlipayTradeQueryRequest request = new AlipayTradeQueryRequest();
            request.setBizContent(buildQueryBizContent(record.getOutTradeNo()));
            try {
                AlipayTradeQueryResponse response = alipayClient.execute(request);
                if (response.isSuccess()) {
                    tradeStatus = response.getTradeStatus();
                    if (TRADE_SUCCESS.equals(tradeStatus) || TRADE_FINISHED.equals(tradeStatus)) {
                        String tradeNo = response.getTradeNo();
                        String raw = summarizeQuery(response);
                        markRecordPaid(record, tradeNo, raw);
                        publishResult(record, tradeNo, tradeStatus, raw, true);
                    }
                } else {
                    // 典型：ACQ.TRADE_NOT_EXIST（用户还没在支付宝完成付款）
                    tradeStatus = response.getSubCode();
                    log.info("支付宝查询未成功: outTradeNo={}, subCode={}, subMsg={}",
                            record.getOutTradeNo(), response.getSubCode(), response.getSubMsg());
                }
            } catch (AlipayApiException e) {
                log.warn("支付宝查询异常: outTradeNo={}, err={}", record.getOutTradeNo(), e.getMessage());
                tradeStatus = "QUERY_ERROR";
            }
        }

        // 重新读一次，拿到 markPaid 之后的最新状态
        TPayRecord latest = payRecordMapper.selectByOutTradeNo(record.getOutTradeNo());
        PayQueryVo vo = new PayQueryVo();
        vo.setOrderNo(record.getOrderNo());
        vo.setOutTradeNo(record.getOutTradeNo());
        vo.setTradeNo(latest == null ? record.getTradeNo() : latest.getTradeNo());
        vo.setPayAmount(record.getPayAmount());
        Integer payStatus = latest == null ? record.getPayStatus() : latest.getPayStatus();
        vo.setPayStatus(payStatus);
        vo.setPayStatusDesc(payStatusDesc(payStatus));
        vo.setTradeStatus(tradeStatus == null ? (payStatus != null && payStatus == 1 ? TRADE_SUCCESS : WAIT_BUYER_PAY) : tradeStatus);
        vo.setPaid(payStatus != null && payStatus == 1);
        return vo;
    }

    // ------------------------------------------------------------------
    // 内部工具
    // ------------------------------------------------------------------

    private Long currentUserId() {
        Long userId = UserContext.getUserId();
        if (userId == null) {
            throw new BizException(ResultCode.IDENTITY_MISSING);
        }
        return userId;
    }

    @Override
    public boolean isAlipayReady() {
        return alipayProperties.isReady();
    }

    @Override
    public void mockPay(String orderNo) {
        Long userId = currentUserId();
        if (orderNo == null || orderNo.isBlank()) {
            throw new BizException(ResultCode.PARAM_ERROR.getCode(), "订单号不能为空");
        }

        // 1. 订单归属与状态：与真实支付完全一致的校验，金额只认订单服务
        OrderPayInfoVo order = fetchOrder(orderNo);
        if (!userId.equals(order.getBuyerUserId())) {
            throw new BizException(ResultCode.FORBIDDEN.getCode(), "只能为自己的订单付款");
        }
        if (order.getOrderStatus() == null || !PAYABLE_ORDER_STATUSES.contains(order.getOrderStatus())) {
            throw new BizException(ResultCode.PARAM_ERROR.getCode(),
                    "当前订单状态不能支付（订单状态="
                            + com.skillhelper.common.Enum.OrderStatusEnum.descOf(order.getOrderStatus()) + "）");
        }

        // 2. 订单标为「支付中」（order 内部接口，幂等）
        markPaying(orderNo);

        // 3. 落一条支付流水。pay_type=2 表示模拟支付，与支付宝沙箱(1)区分开，
        //    这样对账时能一眼看出哪些是真实渠道、哪些是本地演示
        String tradeNo = "MOCK" + System.currentTimeMillis();
        String outTradeNo = orderNo + "_MOCK_" + System.currentTimeMillis();
        TPayRecord record = new TPayRecord();
        record.setOrderNo(orderNo);
        record.setOutTradeNo(outTradeNo);
        record.setTradeNo(tradeNo);
        record.setPayAmount(order.getPayAmount());
        record.setPayStatus(0);
        record.setPayType(2);
        record.setIsDeleted(0);
        record.setCreateTime(LocalDateTime.now());
        record.setUpdateTime(LocalDateTime.now());
        payRecordMapper.insert(record);

        // 4. 流水置为成功（条件更新，重复调用只会成功一次）
        markRecordPaid(record, tradeNo, "模拟支付：未接入真实支付渠道");

        // 5. 投递支付结果：订单变成 PAID，并写 t_order_log 流水
        publishResult(record, tradeNo, TRADE_SUCCESS,
                "模拟支付（本地演示，任务书约定支付为模拟实现）", true);

        log.info("模拟支付完成: orderNo={}, amount={}, tradeNo={}",
                orderNo, order.getPayAmount(), tradeNo);
    }

    private void requireAlipayReady() {
        if (!alipayProperties.isReady()) {
            throw new BizException(ResultCode.PARAM_ERROR.getCode(),
                    "支付宝沙箱未配置：请在 application-dev-secret.yml 的 alipay 节点补齐 " +
                            "app-id / private-key / alipay-public-key");
        }
    }

    /** 远程查订单；order 服务不可用要给明确提示，不能让支付直接 500 */
    private OrderPayInfoVo fetchOrder(String orderNo) {
        Result<OrderPayInfoVo> result;
        try {
            result = orderPayClient.getPayInfo(orderNo);
        } catch (Exception e) {
            throw new BizException(ResultCode.FAIL.getCode(),
                    "无法读取订单信息（skill-order 不可用），请稍后重试");
        }
        if (result == null || result.getData() == null) {
            throw new BizException(ResultCode.NOT_FOUND.getCode(),
                    result == null ? "订单不存在" : result.getMsg());
        }
        return result.getData();
    }

    private void markPaying(String orderNo) {
        try {
            Result<Void> result = orderPayClient.markPaying(orderNo);
            if (result != null && result.getCode() != null && result.getCode() != 200) {
                throw new BizException(result.getCode(), result.getMsg());
            }
        } catch (BizException e) {
            throw e;
        } catch (Exception e) {
            throw new BizException(ResultCode.FAIL.getCode(),
                    "无法把订单标记为支付中（skill-order 不可用），请稍后重试");
        }
    }

    /** 条件更新：只有「待支付」的流水会被改成成功；已成功则直接跳过 */
    private void markRecordPaid(TPayRecord record, String tradeNo, String raw) {
        int rows = payRecordMapper.markPaid(record.getOutTradeNo(), tradeNo, raw);
        if (rows == 0) {
            log.info("支付流水已处理过（重复通知/重复查询），忽略: outTradeNo={}", record.getOutTradeNo());
        }
    }

    /**
     * 投递支付结果。
     *
     * 正常路径：发 MQ，由 skill-order 消费（用户要求的异步改状态）。
     * 降级路径：MQ 不可用（比如本地没装 RabbitMQ）时直接调 order 的同步兜底接口，
     * 顺序反过来会丢状态 —— 支付宝已经扣了钱，订单却永远停在支付中。
     */
    private void publishResult(TPayRecord record, String tradeNo, String tradeStatus,
                               String raw, boolean success) {
        PayResultMessage message = new PayResultMessage();
        message.setOrderNo(record.getOrderNo());
        message.setOutTradeNo(record.getOutTradeNo());
        message.setTradeNo(tradeNo);
        message.setPayAmount(record.getPayAmount());
        message.setPayStatus(success ? 1 : 2);
        message.setTradeStatus(tradeStatus);
        message.setRaw(raw);

        String routingKey = success ? PayMqConstants.PAY_SUCCESS_ROUTING_KEY
                : PayMqConstants.PAY_FAIL_ROUTING_KEY;
        try {
            rabbitTemplate.convertAndSend(PayMqConstants.PAY_EXCHANGE, routingKey, message);
            log.info("支付结果已投递 MQ: orderNo={}, routingKey={}", record.getOrderNo(), routingKey);
        } catch (Exception e) {
            log.warn("MQ 投递失败，降级为同步通知 order 服务: orderNo={}, err={}",
                    record.getOrderNo(), e.getMessage());
            try {
                orderPayClient.syncPayResult(message);
                log.info("支付结果已同步通知 order 服务: orderNo={}", record.getOrderNo());
            } catch (Exception ex) {
                log.error("同步通知 order 服务也失败，订单状态可能滞后，需人工核对: orderNo={}",
                        record.getOrderNo(), ex);
            }
        }
    }

    /** 金额核对：不一致只告警不拦截，避免因为分/元单位差异把正常支付卡死 */
    private void checkAmount(TPayRecord record, String totalAmount) {
        if (totalAmount == null || record.getPayAmount() == null) {
            return;
        }
        try {
            BigDecimal paid = new BigDecimal(totalAmount);
            if (paid.compareTo(record.getPayAmount()) != 0) {
                log.warn("支付宝通知金额与支付流水不一致: outTradeNo={}, 通知={}, 流水={}",
                        record.getOutTradeNo(), totalAmount, record.getPayAmount().toPlainString());
            }
        } catch (NumberFormatException e) {
            log.warn("支付宝通知金额无法解析: {}", totalAmount);
        }
    }

    private String buildPagePayBizContent(String outTradeNo, BigDecimal amount, String subject) {
        Map<String, Object> biz = new LinkedHashMap<>();
        biz.put("out_trade_no", outTradeNo);
        // 支付宝要求 amount 是字符串且两位小数
        biz.put("total_amount", amount.setScale(2, java.math.RoundingMode.HALF_UP).toPlainString());
        biz.put("subject", subject);
        biz.put("product_code", PRODUCT_CODE);
        biz.put("timeout_express", "15m");
        return toJson(biz);
    }

    private String buildQueryBizContent(String outTradeNo) {
        Map<String, Object> biz = new LinkedHashMap<>();
        biz.put("out_trade_no", outTradeNo);
        return toJson(biz);
    }

    private String summarizeQuery(AlipayTradeQueryResponse response) {
        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("source", "trade.query");
        summary.put("out_trade_no", response.getOutTradeNo());
        summary.put("trade_no", response.getTradeNo());
        summary.put("trade_status", response.getTradeStatus());
        summary.put("total_amount", response.getTotalAmount());
        return toJson(summary);
    }

    private String toJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception e) {
            return String.valueOf(value);
        }
    }

    private String payStatusDesc(Integer payStatus) {
        if (payStatus == null) {
            return "未知";
        }
        return switch (payStatus) {
            case 0 -> "待支付";
            case 1 -> "支付成功";
            case 2 -> "支付失败";
            default -> "未知";
        };
    }
}
