package com.skillhelper.order.service.impl;

import com.skillhelper.common.Enum.OrderStatusEnum;
import com.skillhelper.common.auth.UserContext;
import com.skillhelper.common.exception.BizException;
import com.skillhelper.common.mq.PayResultMessage;
import com.skillhelper.common.order.OrderPayInfoVo;
import com.skillhelper.common.result.Result;
import com.skillhelper.common.result.ResultCode;
import com.skillhelper.common.skill.SkillSnapshotVo;
import com.skillhelper.order.client.SkillClient;
import com.skillhelper.order.dto.OrderCreateDto;
import com.skillhelper.order.entity.TOrder;
import com.skillhelper.order.entity.TOrderItem;
import com.skillhelper.order.entity.TOrderLog;
import com.skillhelper.order.mapper.TOrderItemMapper;
import com.skillhelper.order.mapper.TOrderLogMapper;
import com.skillhelper.order.mapper.TOrderMapper;
import com.skillhelper.order.service.OrderService;
import com.skillhelper.order.vo.OrderItemVo;
import com.skillhelper.order.vo.OrderLogVo;
import com.skillhelper.order.vo.OrderVo;
import com.skillhelper.order.vo.PageVo;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ThreadLocalRandom;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName OrderServiceImpl.java
 */
@Slf4j
@Service
public class OrderServiceImpl implements OrderService {

    /** 技能状态：1 上架（只有上架的技能能下单） */
    private static final int SKILL_STATUS_ON = 1;

    private static final long DEFAULT_PAGE_NUM = 1L;
    private static final long DEFAULT_PAGE_SIZE = 10L;
    private static final long MAX_PAGE_SIZE = 50L;

    /** 订单号：时间戳 + 6 位随机数（t_order.order_no 有唯一索引，撞了会插入失败重试即可） */
    private static final DateTimeFormatter ORDER_NO_FMT = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");

    /** 允许发起/重复发起支付的订单状态 */
    private static final List<Integer> PAYABLE_STATUSES = List.of(
            OrderStatusEnum.WAIT_PAY.getCode(),
            OrderStatusEnum.PAYING.getCode(),
            OrderStatusEnum.PAY_FAIL.getCode());

    @Resource
    private TOrderMapper orderMapper;
    @Resource
    private TOrderItemMapper orderItemMapper;
    @Resource
    private TOrderLogMapper orderLogMapper;
    @Resource
    private SkillClient skillClient;

    // ------------------------------------------------------------------
    // 下单
    // ------------------------------------------------------------------

    @Override
    @Transactional(rollbackFor = Exception.class)
    public String createOrder(OrderCreateDto dto) {
        Long buyerUserId = currentUserId();

        // 1. 合并重复 skillId（同一个技能点两次就累加份数，而不是生成两行明细）
        Map<Long, Integer> merged = new LinkedHashMap<>();
        for (OrderCreateDto.OrderItemDto item : dto.getItems()) {
            if (item == null || item.getSkillId() == null || item.getNum() == null) {
                throw new BizException(ResultCode.PARAM_ERROR.getCode(), "技能id和购买数量都不能为空");
            }
            if (item.getNum() < 1 || item.getNum() > 99) {
                throw new BizException(ResultCode.PARAM_ERROR.getCode(), "购买数量必须在 1~99 之间");
            }
            merged.merge(item.getSkillId(), item.getNum(), Integer::sum);
        }
        if (merged.isEmpty()) {
            throw new BizException(ResultCode.PARAM_ERROR.getCode(), "请至少选择一个技能");
        }

        // 2. 逐个查技能快照：价格、状态、卖家都以服务端为准
        List<TOrderItem> items = new ArrayList<>(merged.size());
        BigDecimal total = BigDecimal.ZERO;
        Long sellerUserId = null;
        for (Map.Entry<Long, Integer> entry : merged.entrySet()) {
            SkillSnapshotVo skill = fetchSkill(entry.getKey());
            if (!Objects.equals(skill.getStatus(), SKILL_STATUS_ON)) {
                throw new BizException(ResultCode.PARAM_ERROR.getCode(),
                        "技能「" + skill.getSkillTitle() + "」未上架，不能下单");
            }
            if (skill.getPrice() == null) {
                throw new BizException(ResultCode.PARAM_ERROR.getCode(), "技能价格异常，暂不能下单");
            }
            if (sellerUserId == null) {
                sellerUserId = skill.getSellerUserId();
            } else if (!sellerUserId.equals(skill.getSellerUserId())) {
                // t_order 只有一列 seller_user_id，跨卖家只能拆成多个订单
                throw new BizException(ResultCode.PARAM_ERROR.getCode(),
                        "一个订单只能购买同一个服务商的技能，请分开下单");
            }

            int num = entry.getValue();
            BigDecimal subtotal = skill.getPrice().multiply(BigDecimal.valueOf(num))
                    .setScale(2, RoundingMode.HALF_UP);
            total = total.add(subtotal);

            TOrderItem item = new TOrderItem();
            item.setSkillId(skill.getId());
            item.setSkillTitle(skill.getSkillTitle());
            item.setSkillPrice(skill.getPrice());
            item.setNum(num);
            item.setIsDeleted(0);
            item.setCreateTime(LocalDateTime.now());
            items.add(item);
        }
        if (sellerUserId == null) {
            throw new BizException(ResultCode.PARAM_ERROR.getCode(), "无法确定服务商，请重试");
        }
        // 自己买自己的技能没有意义，还会让后续"确认完成/收款"这类逻辑变得含糊
        if (sellerUserId.equals(buyerUserId)) {
            throw new BizException(ResultCode.PARAM_ERROR.getCode(), "不能购买自己发布的技能");
        }

        // 3. 落库：订单 -> 明细 -> 状态流水
        LocalDateTime now = LocalDateTime.now();
        TOrder order = new TOrder();
        order.setOrderNo(generateOrderNo());
        order.setBuyerUserId(buyerUserId);
        order.setSellerUserId(sellerUserId);
        order.setTotalAmount(total);
        order.setPayAmount(total);
        order.setOrderStatus(OrderStatusEnum.WAIT_PAY.getCode());
        order.setRemark(dto.getRemark());
        order.setIsDeleted(0);
        order.setCreateTime(now);
        order.setUpdateTime(now);
        orderMapper.insert(order);

        for (TOrderItem item : items) {
            item.setOrderId(order.getId());
            item.setOrderNo(order.getOrderNo());
            orderItemMapper.insert(item);
        }

        writeLog(order, null, OrderStatusEnum.WAIT_PAY.getCode(),
                "创建订单，共 " + items.size() + " 项，合计 ¥" + total.toPlainString(),
                String.valueOf(buyerUserId));

        log.info("订单创建成功: orderNo={}, buyer={}, seller={}, amount={}",
                order.getOrderNo(), buyerUserId, sellerUserId, total.toPlainString());
        return order.getOrderNo();
    }

    // ------------------------------------------------------------------
    // 查询
    // ------------------------------------------------------------------

    @Override
    public PageVo<OrderVo> getMyOrders(Long pageNum, Long pageSize, Integer status) {
        Long buyerUserId = currentUserId();
        long num = (pageNum == null || pageNum < 1) ? DEFAULT_PAGE_NUM : pageNum;
        long size = (pageSize == null || pageSize < 1) ? DEFAULT_PAGE_SIZE : Math.min(pageSize, MAX_PAGE_SIZE);
        long offset = (num - 1) * size;

        List<TOrder> orders = orderMapper.selectPageByBuyer(buyerUserId, status, offset, size);
        if (orders == null) {
            orders = List.of();
        }

        // 一次查出本页所有明细，避免 N+1
        Map<Long, List<TOrderItem>> itemsByOrder = new HashMap<>();
        if (!orders.isEmpty()) {
            List<Long> orderIds = orders.stream().map(TOrder::getId).toList();
            List<TOrderItem> allItems = orderItemMapper.selectByOrderIds(orderIds);
            if (allItems != null) {
                for (TOrderItem item : allItems) {
                    itemsByOrder.computeIfAbsent(item.getOrderId(), k -> new ArrayList<>()).add(item);
                }
            }
        }

        List<OrderVo> records = new ArrayList<>(orders.size());
        for (TOrder order : orders) {
            records.add(toVo(order, itemsByOrder.getOrDefault(order.getId(), List.of()), null));
        }

        PageVo<OrderVo> pageVo = new PageVo<>();
        pageVo.setRecords(records);
        pageVo.setTotal(orderMapper.selectCountByBuyer(buyerUserId, status));
        pageVo.setPageNum(num);
        pageVo.setPageSize(size);
        return pageVo;
    }

    @Override
    public OrderVo getMyOrderDetail(String orderNo) {
        Long userId = currentUserId();
        TOrder order = orderMapper.selectByOrderNo(orderNo);
        if (order == null) {
            throw new BizException(ResultCode.NOT_FOUND.getCode(), "订单不存在");
        }
        // 买家看自己的订单，卖家看卖给自己的订单，其他人一律 403
        boolean isBuyer = userId.equals(order.getBuyerUserId());
        boolean isSeller = userId.equals(order.getSellerUserId());
        if (!isBuyer && !isSeller) {
            throw new BizException(ResultCode.FORBIDDEN.getCode(), "无权查看该订单");
        }
        List<TOrderItem> items = orderItemMapper.selectByOrderId(order.getId());
        return toVo(order, items == null ? List.of() : items, loadLogs(order.getId()));
    }

    // ------------------------------------------------------------------
    // 状态流转
    // ------------------------------------------------------------------

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void finishOrder(String orderNo) {
        Long buyerUserId = currentUserId();

        // 只有买家本人能确认完成（卖家不能替买家点完成，否则等于自说自话地结单）
        TOrder order = orderMapper.selectByOrderNoAndBuyer(orderNo, buyerUserId);
        if (order == null) {
            throw new BizException(ResultCode.NOT_FOUND.getCode(), "订单不存在或不属于你");
        }

        int rows = orderMapper.updateToFinished(orderNo,
                List.of(OrderStatusEnum.PAID.getCode()),
                LocalDateTime.now());
        if (rows == 0) {
            OrderStatusEnum current = OrderStatusEnum.getByCode(order.getOrderStatus());
            throw new BizException(ResultCode.PARAM_ERROR.getCode(),
                    "只有「已支付」的订单才能确认完成，当前状态：" +
                            (current == null ? order.getOrderStatus() : current.getDesc()));
        }

        writeLog(order, OrderStatusEnum.PAID.getCode(), OrderStatusEnum.TRADE_FINISHED.getCode(),
                "买家确认完成", String.valueOf(buyerUserId));
        log.info("订单确认完成: orderNo={}", orderNo);
    }

    @Override
    public OrderPayInfoVo getPayInfo(String orderNo) {
        TOrder order = orderMapper.selectByOrderNo(orderNo);
        if (order == null) {
            throw new BizException(ResultCode.NOT_FOUND.getCode(), "订单不存在");
        }
        OrderPayInfoVo vo = new OrderPayInfoVo();
        vo.setOrderNo(order.getOrderNo());
        vo.setBuyerUserId(order.getBuyerUserId());
        vo.setSellerUserId(order.getSellerUserId());
        vo.setPayAmount(order.getPayAmount());
        vo.setOrderStatus(order.getOrderStatus());
        vo.setSubject(buildSubject(order));
        return vo;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void markPaying(String orderNo) {
        TOrder order = orderMapper.selectByOrderNo(orderNo);
        if (order == null) {
            throw new BizException(ResultCode.NOT_FOUND.getCode(), "订单不存在");
        }
        if (!PAYABLE_STATUSES.contains(order.getOrderStatus())) {
            OrderStatusEnum current = OrderStatusEnum.getByCode(order.getOrderStatus());
            throw new BizException(ResultCode.PARAM_ERROR.getCode(),
                    "当前状态不能发起支付：" + (current == null ? order.getOrderStatus() : current.getDesc()));
        }
        int rows = orderMapper.updateStatus(orderNo, PAYABLE_STATUSES,
                OrderStatusEnum.PAYING.getCode());
        if (rows > 0) {
            writeLog(order, order.getOrderStatus(), OrderStatusEnum.PAYING.getCode(),
                    "发起支付宝支付", String.valueOf(order.getBuyerUserId()));
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void onPayResult(PayResultMessage message) {
        if (message == null || message.getOrderNo() == null) {
            log.warn("收到空的支付结果消息，已忽略");
            return;
        }
        TOrder order = orderMapper.selectByOrderNo(message.getOrderNo());
        if (order == null) {
            log.warn("支付结果对应的订单不存在: orderNo={}", message.getOrderNo());
            return;
        }

        boolean success = Integer.valueOf(1).equals(message.getPayStatus());
        Integer fromStatus = order.getOrderStatus();

        if (success) {
            // 已支付/交易完成时条件更新会返回 0 行 -> 说明是重复消息，直接忽略（幂等）
            int rows = orderMapper.updateToPaid(message.getOrderNo(),
                    PAYABLE_STATUSES, LocalDateTime.now());
            if (rows == 0) {
                log.info("支付成功消息重复投递，忽略: orderNo={}, 当前状态={}",
                        message.getOrderNo(), fromStatus);
                return;
            }
            writeLog(order, fromStatus, OrderStatusEnum.PAID.getCode(),
                    "支付宝支付成功，交易号=" + message.getTradeNo(), "alipay-mq");
            log.info("订单已支付: orderNo={}, tradeNo={}, amount={}",
                    message.getOrderNo(), message.getTradeNo(), message.getPayAmount());
        } else {
            int rows = orderMapper.updateStatus(message.getOrderNo(),
                    List.of(OrderStatusEnum.WAIT_PAY.getCode(), OrderStatusEnum.PAYING.getCode()),
                    OrderStatusEnum.PAY_FAIL.getCode());
            if (rows == 0) {
                log.info("支付失败消息重复投递或状态已变，忽略: orderNo={}, 当前状态={}",
                        message.getOrderNo(), fromStatus);
                return;
            }
            writeLog(order, fromStatus, OrderStatusEnum.PAY_FAIL.getCode(),
                    "支付宝支付失败/trade_status=" + message.getTradeStatus(), "alipay-mq");
            log.warn("订单支付失败: orderNo={}, tradeStatus={}", message.getOrderNo(), message.getTradeStatus());
        }
    }

    // ------------------------------------------------------------------
    // 内部工具
    // ------------------------------------------------------------------

    /** 登录身份：网关透传的 X-User-Id -> UserContext */
    private Long currentUserId() {
        Long userId = UserContext.getUserId();
        if (userId == null) {
            throw new BizException(ResultCode.IDENTITY_MISSING);
        }
        return userId;
    }

    /** 查技能快照；skill-service 挂了要给明确提示，不能让下单变成 500 */
    private SkillSnapshotVo fetchSkill(Long skillId) {
        Result<SkillSnapshotVo> result;
        try {
            result = skillClient.getSnapshot(skillId);
        } catch (Exception e) {
            throw new BizException(ResultCode.FAIL.getCode(),
                    "无法校验技能信息（skill-service 不可用），请稍后重试");
        }
        if (result == null || result.getData() == null) {
            String msg = result == null ? "技能信息为空" : result.getMsg();
            throw new BizException(ResultCode.PARAM_ERROR.getCode(),
                    msg == null ? "技能不存在或已下架" : msg);
        }
        return result.getData();
    }

    private String generateOrderNo() {
        return ORDER_NO_FMT.format(LocalDateTime.now())
                + String.format("%06d", ThreadLocalRandom.current().nextInt(1_000_000));
    }

    /** 支付宝 subject：用第一个技能标题 + 总数，太长会被支付宝截断，这儿先自己压到 100 字内 */
    private String buildSubject(TOrder order) {
        List<TOrderItem> items = orderItemMapper.selectByOrderId(order.getId());
        String name = (items == null || items.isEmpty() || items.get(0).getSkillTitle() == null)
                ? "技能服务" : items.get(0).getSkillTitle();
        if (items != null && items.size() > 1) {
            name = name + " 等 " + items.size() + " 项";
        }
        String subject = "技能订单：" + name;
        return subject.length() > 100 ? subject.substring(0, 100) : subject;
    }

    private List<OrderLogVo> loadLogs(Long orderId) {
        List<TOrderLog> logs = orderLogMapper.selectByOrderId(orderId);
        if (logs == null) {
            return List.of();
        }
        List<OrderLogVo> result = new ArrayList<>(logs.size());
        for (TOrderLog log : logs) {
            OrderLogVo vo = new OrderLogVo();
            vo.setBeforeStatus(log.getBeforeStatus());
            vo.setAfterStatus(log.getAfterStatus());
            vo.setOperateDesc(log.getOperateDesc());
            vo.setOperator(log.getOperator());
            vo.setCreateTime(log.getCreateTime());
            result.add(vo);
        }
        return result;
    }

    private void writeLog(TOrder order, Integer beforeStatus, Integer afterStatus,
                          String desc, String operator) {
        TOrderLog log = new TOrderLog();
        log.setOrderId(order.getId());
        log.setOrderNo(order.getOrderNo());
        log.setBeforeStatus(beforeStatus);
        log.setAfterStatus(afterStatus);
        log.setOperateDesc(desc);
        log.setOperator(operator);
        log.setCreateTime(LocalDateTime.now());
        orderLogMapper.insert(log);
    }

    private OrderVo toVo(TOrder order, List<TOrderItem> items, List<OrderLogVo> logs) {
        OrderVo vo = new OrderVo();
        vo.setOrderNo(order.getOrderNo());
        vo.setBuyerUserId(order.getBuyerUserId());
        vo.setSellerUserId(order.getSellerUserId());
        vo.setTotalAmount(order.getTotalAmount());
        vo.setPayAmount(order.getPayAmount());
        vo.setOrderStatus(order.getOrderStatus());
        OrderStatusEnum statusEnum = OrderStatusEnum.getByCode(order.getOrderStatus());
        vo.setStatusDesc(statusEnum == null ? "未知状态" : statusEnum.getDesc());
        vo.setPayTime(order.getPayTime());
        vo.setFinishTime(order.getFinishTime());
        vo.setCancelTime(order.getCancelTime());
        vo.setRemark(order.getRemark());
        vo.setCreateTime(order.getCreateTime());
        vo.setUpdateTime(order.getUpdateTime());
        vo.setLogs(logs);

        List<OrderItemVo> itemVos = new ArrayList<>(items.size());
        for (TOrderItem item : items) {
            OrderItemVo itemVo = new OrderItemVo();
            itemVo.setSkillId(item.getSkillId());
            itemVo.setSkillTitle(item.getSkillTitle());
            itemVo.setSkillPrice(item.getSkillPrice());
            itemVo.setNum(item.getNum());
            if (item.getSkillPrice() != null && item.getNum() != null) {
                itemVo.setSubtotal(item.getSkillPrice().multiply(BigDecimal.valueOf(item.getNum()))
                        .setScale(2, RoundingMode.HALF_UP));
            }
            itemVos.add(itemVo);
        }
        vo.setItems(itemVos);
        return vo;
    }
}
