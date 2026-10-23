package com.skillhelper.pay.service;

import com.skillhelper.pay.vo.PayCreateVo;
import com.skillhelper.pay.vo.PayQueryVo;

import java.util.Map;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName AlipayPayService.java
 */
/**
 * 支付宝沙箱支付。
 *
 * 完整链路：
 * <pre>
 *   1. 买家点「去支付」 -> createPay：校验订单归属 + 金额，落 t_pay_record，返回支付宝支付页
 *   2. 浏览器跳支付宝沙箱完成付款
 *   3. 两条回执路径（任一条先到都能把订单改对，且都幂等）：
 *      a. 异步通知 /pay/alipay/notify（支付宝 -> 我方服务器，需要公网可达）
 *      b. 主动查询 queryPay（买家从前端支付结果页回来时触发，调 alipay.trade.query）
 *   4. 两条路径都只做两件事：改 t_pay_record + 投递 MQ
 *   5. skill-order 消费 MQ 把订单改成「已支付」
 * </pre>
 *
 * 为什么订单状态的修改不在这里做：pay 服务不写 order_db，
 * 订单状态只能由订单服务自己改（消费 MQ 或同步兜底接口）。
 */
public interface AlipayPayService {

    /** 发起支付：返回支付宝表单/跳转链接 */
    PayCreateVo createPay(String orderNo);

    /**
     * 处理支付宝异步通知（form 参数）。
     * @return "success" 表示已处理（支付宝不再重试）；"fail" 表示验签或参数不通过
     */
    String handleNotify(Map<String, String> params);

    /**
     * 主动查询支付结果（支付宝通知收不到时的补偿手段）。
     *
     * @param orderNo    订单号（二选一）
     * @param outTradeNo 支付流水号（二选一，优先级更高）
     */
    PayQueryVo queryPay(String orderNo, String outTradeNo);
}
