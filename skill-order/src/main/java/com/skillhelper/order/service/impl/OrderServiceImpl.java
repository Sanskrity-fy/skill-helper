package com.skillhelper.order.service.impl;

import com.skillhelper.common.Enum.FulfillStatusEnum;
import com.skillhelper.common.Enum.OrderStatusEnum;
import com.skillhelper.common.auth.UserContext;
import com.skillhelper.common.comment.EvaluateCheckVo;
import com.skillhelper.common.contact.UserContactVo;
import com.skillhelper.common.exception.BizException;
import com.skillhelper.common.mq.PayResultMessage;
import com.skillhelper.common.order.OrderPayInfoVo;
import com.skillhelper.common.result.Result;
import com.skillhelper.common.result.ResultCode;
import com.skillhelper.common.skill.SkillSnapshotVo;
import com.skillhelper.order.client.SkillClient;
import com.skillhelper.order.client.UserContactClient;
import com.skillhelper.order.dto.OrderCreateDto;
import com.skillhelper.order.entity.TOrder;
import com.skillhelper.order.entity.TOrderAddress;
import com.skillhelper.order.entity.TOrderItem;
import com.skillhelper.order.entity.TOrderLog;
import com.skillhelper.order.geo.DistanceService;
import com.skillhelper.order.mapper.TOrderAddressMapper;
import com.skillhelper.order.mapper.TOrderItemMapper;
import com.skillhelper.order.mapper.TOrderLogMapper;
import com.skillhelper.order.mapper.TOrderMapper;
import com.skillhelper.order.service.OrderService;
import com.skillhelper.order.vo.OrderAddressVo;
import com.skillhelper.order.vo.OrderItemVo;
import com.skillhelper.order.vo.OrderLogVo;
import com.skillhelper.order.vo.OrderVo;
import com.skillhelper.order.vo.PageVo;
import com.skillhelper.order.vo.SubOrderVo;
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
import java.util.stream.Collectors;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName OrderServiceImpl.java
 */
/**
 * 订单交易实现（一单多卖家 / 父单管钱 + 子单管履约）。
 *
 * 三条贯穿全类的不变量：
 *
 * 1. **金额只由服务端算**。DTO 里没有价格字段，价格一律来自 skill-service 的技能快照，
 *    小计 = 快照价 × 数量并【落库】到 t_order_item.subtotal，父单总额 = 各小计之和。
 *
 * 2. **身份只来自 token**。买家 = UserContext 里的 userId；卖家 = 每个技能的归属。
 *    地址也只接受 addressId，由服务端按 (买家, addressId) 取权威数据，
 *    不接受客户端提交的地址文本（否则改个请求体就能伪造收货地址）。
 *
 * 3. **状态流转一律条件更新**。影响 0 行 = 状态已变（重复消息/重复点击/并发），
 *    据此判定而不是盲目覆盖，所以支付宝重复通知、用户连点两次都是安全的。
 */
@Slf4j
@Service
public class OrderServiceImpl implements OrderService {

    /** 技能状态：1 上架（只有上架的技能能下单） */
    private static final int SKILL_STATUS_ON = 1;

    /** 地址快照类型：1 买家收货地址 / 2 卖家服务地址 */
    private static final int ADDR_TYPE_BUYER = 1;
    private static final int ADDR_TYPE_SELLER = 2;

    private static final long DEFAULT_PAGE_NUM = 1L;
    private static final long DEFAULT_PAGE_SIZE = 10L;
    private static final long MAX_PAGE_SIZE = 50L;

    /** 订单号：时间戳 + 6 位随机数（t_order.order_no 有唯一索引，撞了会插入失败重试即可） */
    private static final DateTimeFormatter ORDER_NO_FMT = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");

    /** 子单号分隔符：{orderNo}-S{序号}，从 1 开始 */
    private static final String SUB_ORDER_SEP = "-S";

    @Resource
    private TOrderMapper orderMapper;
    @Resource
    private TOrderItemMapper orderItemMapper;
    @Resource
    private TOrderLogMapper orderLogMapper;
    @Resource
    private TOrderAddressMapper orderAddressMapper;
    @Resource
    private SkillClient skillClient;
    @Resource
    private UserContactClient userContactClient;
    @Resource
    private DistanceService distanceService;

    // ------------------------------------------------------------------
    // 下单
    // ------------------------------------------------------------------

    @Override
    @Transactional(rollbackFor = Exception.class)
    public String createOrder(OrderCreateDto dto) {
        Long buyerUserId = currentUserId();

        // 1. 合并重复 skillId（同一个技能点两次就累加份数，而不是生成两行明细）
        Map<Long, Integer> merged = mergeItems(dto);

        // 2. 买家收货地址：只认 addressId，服务端向 skill-user 取权威数据
        UserContactVo buyerAddress = loadBuyerAddress(buyerUserId, dto.getAddressId());

        // 3. 逐个查技能快照，按卖家分组（一单可多卖家，这正是本次重构解开的限制）
        Map<Long, List<ItemDraft>> itemsBySeller = new LinkedHashMap<>();
        BigDecimal totalAmount = BigDecimal.ZERO;
        for (Map.Entry<Long, Integer> entry : merged.entrySet()) {
            SkillSnapshotVo skill = fetchSkill(entry.getKey());
            if (!Objects.equals(skill.getStatus(), SKILL_STATUS_ON)) {
                throw new BizException(ResultCode.PARAM_ERROR.getCode(),
                        "技能「" + skill.getSkillTitle() + "」未上架，不能下单");
            }
            if (skill.getPrice() == null) {
                throw new BizException(ResultCode.PARAM_ERROR.getCode(), "技能价格异常，暂不能下单");
            }
            Long sellerUserId = skill.getSellerUserId();
            if (sellerUserId == null) {
                throw new BizException(ResultCode.PARAM_ERROR.getCode(),
                        "技能「" + skill.getSkillTitle() + "」缺少服务商信息，暂不能下单");
            }
            // 自己买自己的技能没有意义，还会让后续"确认完成/收款"这类逻辑变得含糊
            if (sellerUserId.equals(buyerUserId)) {
                throw new BizException(ResultCode.PARAM_ERROR.getCode(), "不能购买自己发布的技能");
            }

            int num = entry.getValue();
            BigDecimal subtotal = skill.getPrice()
                    .multiply(BigDecimal.valueOf(num))
                    .setScale(2, RoundingMode.HALF_UP);
            totalAmount = totalAmount.add(subtotal);

            itemsBySeller.computeIfAbsent(sellerUserId, k -> new ArrayList<>())
                    .add(new ItemDraft(skill, num, subtotal));
        }
        if (itemsBySeller.isEmpty()) {
            throw new BizException(ResultCode.PARAM_ERROR.getCode(), "请至少选择一个技能");
        }

        // 4. 卖家服务地址 + 距离（距离算不出来不影响下单，只是该字段为 null）
        List<Long> sellerIds = new ArrayList<>(itemsBySeller.keySet());
        Map<Long, UserContactVo> sellerContacts = loadSellerContacts(sellerIds);
        Map<Long, Integer> distanceBySeller = new HashMap<>();
        Integer nearestDistance = null;
        for (Long sellerUserId : sellerIds) {
            Integer distance = distanceToSeller(buyerAddress, sellerContacts.get(sellerUserId));
            if (distance == null) {
                continue;
            }
            distanceBySeller.put(sellerUserId, distance);
            if (nearestDistance == null || distance < nearestDistance) {
                nearestDistance = distance;
            }
        }

        // 5. 落库：父单 -> 地址快照 -> 明细（按卖家切子单）-> 状态流水
        LocalDateTime now = LocalDateTime.now();
        TOrder order = new TOrder();
        order.setOrderNo(generateOrderNo());
        order.setBuyerUserId(buyerUserId);
        order.setSellerCount(sellerIds.size());
        order.setTotalAmount(totalAmount);
        order.setPayAmount(totalAmount);
        order.setSellerDistanceM(nearestDistance);
        order.setOrderStatus(OrderStatusEnum.WAIT_PAY.getCode());
        order.setRemark(dto.getRemark());
        order.setIsDeleted(0);
        order.setCreateTime(now);
        order.setUpdateTime(now);
        orderMapper.insert(order);

        orderAddressMapper.insert(buildBuyerAddressRow(order, buyerAddress, now));

        int sellerIndex = 1;
        for (Map.Entry<Long, List<ItemDraft>> entry : itemsBySeller.entrySet()) {
            Long sellerUserId = entry.getKey();
            String subOrderNo = buildSubOrderNo(order.getOrderNo(), sellerIndex++);

            for (ItemDraft draft : entry.getValue()) {
                TOrderItem item = new TOrderItem();
                item.setOrderId(order.getId());
                item.setOrderNo(order.getOrderNo());
                item.setSellerUserId(sellerUserId);
                item.setSubOrderNo(subOrderNo);
                item.setSkillId(draft.skill().getId());
                // 类目快照：之后「按类目看成交趋势」就变成 order_db 内的单表 SUM，
                // 不用跨库 JOIN skill_db，也不会因为类目改名让历史统计漂移
                item.setCategoryId(draft.skill().getCategoryId());
                item.setCategoryName(draft.skill().getCategoryName());
                item.setSkillTitle(draft.skill().getSkillTitle());
                item.setSkillPrice(draft.skill().getPrice());
                item.setNum(draft.num());
                item.setSubtotal(draft.subtotal());
                item.setDiscountAmount(BigDecimal.ZERO);
                // 下单即「待接单」，与是否已付款无关（未付款时卖家侧查不到这张单）
                item.setFulfillStatus(FulfillStatusEnum.WAIT_ACCEPT.getCode());
                item.setIsDeleted(0);
                item.setCreateTime(now);
                orderItemMapper.insert(item);
            }

            TOrderAddress sellerAddressRow = buildSellerAddressRow(order, sellerUserId, subOrderNo,
                    sellerContacts.get(sellerUserId), distanceBySeller.get(sellerUserId), now);
            if (sellerAddressRow != null) {
                orderAddressMapper.insert(sellerAddressRow);
            }
        }

        writeLog(order, null, OrderStatusEnum.WAIT_PAY.getCode(),
                "创建订单：共 " + merged.size() + " 项，" + sellerIds.size() + " 个服务商，合计 ¥"
                        + totalAmount.toPlainString(),
                String.valueOf(buyerUserId));

        log.info("订单创建成功: orderNo={}, buyer={}, sellers={}, amount={}, nearestDistance={}",
                order.getOrderNo(), buyerUserId, sellerIds.size(),
                totalAmount.toPlainString(), nearestDistance);
        return order.getOrderNo();
    }

    // ------------------------------------------------------------------
    // 查询
    // ------------------------------------------------------------------

    @Override
    public PageVo<OrderVo> getMyOrders(Long pageNum, Long pageSize, String status) {
        Long buyerUserId = currentUserId();
        long num = (pageNum == null || pageNum < 1) ? DEFAULT_PAGE_NUM : pageNum;
        long size = (pageSize == null || pageSize < 1) ? DEFAULT_PAGE_SIZE : Math.min(pageSize, MAX_PAGE_SIZE);
        long offset = (num - 1) * size;
        String statusCode = normalizeOrderStatus(status);

        List<TOrder> orders = orderMapper.selectPageByBuyer(buyerUserId, statusCode, offset, size);
        Long total = orderMapper.selectCountByBuyer(buyerUserId, statusCode);

        PageVo<OrderVo> pageVo = new PageVo<>();
        pageVo.setPageNum(num);
        pageVo.setPageSize(size);
        pageVo.setTotal(total == null ? 0L : total);

        if (orders == null || orders.isEmpty()) {
            pageVo.setRecords(List.of());
            return pageVo;
        }

        // 两次批量查询替代 N+1：一页 10 个订单只查 2 次，而不是 20 次
        List<Long> orderIds = orders.stream().map(TOrder::getId).toList();
        List<String> orderNos = orders.stream().map(TOrder::getOrderNo).toList();

        Map<Long, List<TOrderItem>> itemsByOrderId = groupItemsByOrderId(
                orderItemMapper.selectByOrderIds(orderIds));
        Map<String, List<TOrderAddress>> addressByOrderNo = groupAddressByOrderNo(
                orderAddressMapper.selectByOrderNos(orderNos));

        List<OrderVo> records = new ArrayList<>(orders.size());
        for (TOrder order : orders) {
            // 列表不带状态流水（一页十几个订单各查一次日志就变成 N+1 了）
            records.add(toVo(order,
                    itemsByOrderId.getOrDefault(order.getId(), List.of()),
                    addressByOrderNo.getOrDefault(order.getOrderNo(), List.of()),
                    null,
                    true));
        }
        pageVo.setRecords(records);
        return pageVo;
    }

    @Override
    public OrderVo getMyOrderDetail(String orderNo) {
        Long userId = currentUserId();
        if (isBlank(orderNo)) {
            throw new BizException(ResultCode.PARAM_ERROR.getCode(), "订单号不能为空");
        }
        TOrder order = orderMapper.selectByOrderNo(orderNo);
        if (order == null) {
            throw new BizException(ResultCode.NOT_FOUND.getCode(), "订单不存在");
        }

        List<TOrderItem> items = orderItemMapper.selectByOrderId(order.getId());
        if (items == null) {
            items = List.of();
        }

        // 卖家不再挂在父单上，所以「是不是卖家」要看这个人是不是该订单【任一明细】的卖家
        boolean isBuyer = userId.equals(order.getBuyerUserId());
        boolean isSeller = items.stream().anyMatch(i -> userId.equals(i.getSellerUserId()));
        if (!isBuyer && !isSeller) {
            throw new BizException(ResultCode.FORBIDDEN.getCode(), "无权查看该订单");
        }

        List<TOrderAddress> addresses = orderAddressMapper.selectByOrderId(order.getId());
        // 只有买家视角看得到完整收货地址；卖家视角会被模糊化（详见 toAddressVo）
        return toVo(order, items,
                addresses == null ? List.of() : addresses,
                loadLogs(order.getId()),
                isBuyer);
    }

    @Override
    public PageVo<SubOrderVo> getMySoldSubOrders(Long pageNum, Long pageSize, String fulfillStatus) {
        Long sellerUserId = currentUserId();
        long num = (pageNum == null || pageNum < 1) ? DEFAULT_PAGE_NUM : pageNum;
        long size = (pageSize == null || pageSize < 1) ? DEFAULT_PAGE_SIZE : Math.min(pageSize, MAX_PAGE_SIZE);
        long offset = (num - 1) * size;
        String statusCode = normalizeFulfillStatus(fulfillStatus);

        PageVo<SubOrderVo> pageVo = new PageVo<>();
        pageVo.setPageNum(num);
        pageVo.setPageSize(size);

        List<SubOrderVo> rows = orderItemMapper.selectSellerSubOrderPage(sellerUserId, statusCode, offset, size);
        Long total = orderItemMapper.selectSellerSubOrderCount(sellerUserId, statusCode);
        pageVo.setTotal(total == null ? 0L : total);
        if (rows == null || rows.isEmpty()) {
            pageVo.setRecords(List.of());
            return pageVo;
        }

        List<String> subOrderNos = rows.stream().map(SubOrderVo::getSubOrderNo).toList();
        List<String> orderNos = rows.stream().map(SubOrderVo::getOrderNo).distinct().toList();

        Map<String, List<TOrderItem>> itemsBySubOrderNo = orderItemMapper.selectBySubOrderNos(subOrderNos)
                .stream()
                .filter(i -> i.getSubOrderNo() != null)
                .collect(Collectors.groupingBy(TOrderItem::getSubOrderNo,
                        LinkedHashMap::new, Collectors.toList()));
        Map<String, List<TOrderAddress>> addressByOrderNo = groupAddressByOrderNo(
                orderAddressMapper.selectByOrderNos(orderNos));

        for (SubOrderVo row : rows) {
            fillSubOrder(row,
                    itemsBySubOrderNo.getOrDefault(row.getSubOrderNo(), List.of()),
                    addressByOrderNo.getOrDefault(row.getOrderNo(), List.of()),
                    // 卖家看买家地址要模糊化：只给到区县 + 约 1km 精度的点位
                    false);
        }
        pageVo.setRecords(rows);
        return pageVo;
    }

    // ------------------------------------------------------------------
    // 状态流转
    // ------------------------------------------------------------------

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void finishOrder(String orderNo) {
        Long buyerUserId = currentUserId();
        if (isBlank(orderNo)) {
            throw new BizException(ResultCode.PARAM_ERROR.getCode(), "订单号不能为空");
        }
        // 只有买家本人能确认完成（卖家不能替买家点完成，否则等于自说自话地结单）
        TOrder order = orderMapper.selectByOrderNoAndBuyer(orderNo, buyerUserId);
        if (order == null) {
            throw new BizException(ResultCode.NOT_FOUND.getCode(), "订单不存在或不属于你");
        }
        if (!OrderStatusEnum.PAID.getCode().equals(order.getOrderStatus())) {
            throw new BizException(ResultCode.PARAM_ERROR.getCode(),
                    "只有「已支付」的订单才能确认完成，当前状态："
                            + OrderStatusEnum.descOf(order.getOrderStatus()));
        }

        int rows = orderItemMapper.updateFulfillStatusByOrderNo(orderNo,
                FulfillStatusEnum.finishableCodes(), FulfillStatusEnum.FINISHED.getCode());
        if (rows == 0) {
            // 所有子单本来就已完成：把父单补齐（历史数据或上次中途失败），不报错
            tryFinishParent(order);
            log.info("整单确认完成无待处理明细，已尝试同步父单状态: orderNo={}", orderNo);
            return;
        }

        writeLog(order, OrderStatusEnum.PAID.getCode(), OrderStatusEnum.PAID.getCode(),
                "买家确认完成全部 " + rows + " 项明细", String.valueOf(buyerUserId));
        tryFinishParent(order);
        log.info("订单确认完成（整单）: orderNo={}, items={}", orderNo, rows);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void finishSubOrder(String subOrderNo) {
        Long buyerUserId = currentUserId();
        if (isBlank(subOrderNo)) {
            throw new BizException(ResultCode.PARAM_ERROR.getCode(), "子订单号不能为空");
        }
        List<TOrderItem> items = orderItemMapper.selectBySubOrderNo(subOrderNo);
        if (items == null || items.isEmpty()) {
            throw new BizException(ResultCode.NOT_FOUND.getCode(), "子订单不存在或已删除");
        }
        String orderNo = items.get(0).getOrderNo();
        TOrder order = orderMapper.selectByOrderNoAndBuyer(orderNo, buyerUserId);
        if (order == null) {
            throw new BizException(ResultCode.NOT_FOUND.getCode(), "订单不存在或不属于你");
        }
        if (!OrderStatusEnum.PAID.getCode().equals(order.getOrderStatus())) {
            throw new BizException(ResultCode.PARAM_ERROR.getCode(),
                    "只有「已支付」的订单才能确认完成，当前状态："
                            + OrderStatusEnum.descOf(order.getOrderStatus()));
        }

        int rows = orderItemMapper.updateFulfillStatusBySubOrderNo(subOrderNo,
                FulfillStatusEnum.finishableCodes(), FulfillStatusEnum.FINISHED.getCode());
        if (rows == 0) {
            throw new BizException(ResultCode.PARAM_ERROR.getCode(),
                    "该子订单已确认完成或已退款，请勿重复操作");
        }

        writeLog(order, OrderStatusEnum.PAID.getCode(), OrderStatusEnum.PAID.getCode(),
                "买家确认子单 " + subOrderNo + " 完成（" + rows + " 项）", String.valueOf(buyerUserId));
        tryFinishParent(order);
        log.info("子订单确认完成: subOrderNo={}, items={}", subOrderNo, rows);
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
        vo.setSellerCount(order.getSellerCount());
        vo.setPayAmount(order.getPayAmount());
        vo.setOrderStatus(order.getOrderStatus());
        vo.setSubject(buildSubject(order, orderItemMapper.selectByOrderId(order.getId())));
        return vo;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void markPaying(String orderNo) {
        TOrder order = orderMapper.selectByOrderNo(orderNo);
        if (order == null) {
            throw new BizException(ResultCode.NOT_FOUND.getCode(), "订单不存在");
        }
        List<String> payable = OrderStatusEnum.payableCodes();
        if (!payable.contains(order.getOrderStatus())) {
            throw new BizException(ResultCode.PARAM_ERROR.getCode(),
                    "当前状态不能发起支付：" + OrderStatusEnum.descOf(order.getOrderStatus()));
        }
        int rows = orderMapper.updateStatus(orderNo, payable, OrderStatusEnum.PAYING.getCode());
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
        String fromStatus = order.getOrderStatus();

        if (success) {
            // 已支付/交易完成时条件更新会返回 0 行 -> 说明是重复消息，直接忽略（幂等）
            int rows = orderMapper.updateToPaid(message.getOrderNo(),
                    OrderStatusEnum.payableCodes(), LocalDateTime.now());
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
    // 内部接口：评价资格校验
    // ------------------------------------------------------------------

    /**
     * 评价资格校验（skill-service 调用）。
     *
     * 【为什么由订单一侧给结论，而不是让 skill-service 自己判断】
     * 判断「能不能评价」需要的三个事实全在 order_db：
     *   1. 这个订单是不是 buyerUserId 的（t_order.buyer_user_id）；
     *   2. 这个服务商在不在订单里（t_order_item.seller_user_id）；
     *   3. 这个服务商的子单是否已 FINISHED（买家确认收货）。
     * skill-service 要么跨库查（禁止），要么相信前端传的「我已完成」（可伪造）。
     *
     * 【为什么返回值是「快照」而不只是布尔值】
     * 评价落库需要 skillId / subOrderNo / orderNo。如果让前端传，
     * 买家就能把评价挂到没买过的技能上，或者把差评挂到别的服务商头上。
     * 所以这三个值一律由这里按 (orderNo, sellerUserId) 查明细带出，
     * skill-service 直接用它落库，不采信请求体。
     *
     * 三种失败情形都返回 allowed=false + reason，而不是抛异常：
     * 调用方（skill-service）需要把原因展示给用户，
     * 抛异常会让 Feign 侧只拿到一个笼统的 500。
     */
    @Override
    public EvaluateCheckVo evaluateCheck(String orderNo, Long buyerUserId, Long sellerUserId) {
        EvaluateCheckVo vo = new EvaluateCheckVo();
        vo.setAllowed(false);
        vo.setOrderNo(orderNo);
        vo.setBuyerUserId(buyerUserId);
        vo.setSellerUserId(sellerUserId);

        if (isBlank(orderNo) || buyerUserId == null || sellerUserId == null) {
            vo.setReason("参数不完整，无法校验评价资格");
            return vo;
        }

        TOrder order = orderMapper.selectByOrderNo(orderNo);
        if (order == null) {
            vo.setReason("订单不存在或已删除");
            return vo;
        }
        vo.setOrderId(order.getId());
        vo.setOrderStatus(order.getOrderStatus());

        // 1. 必须是该订单的买家
        if (!buyerUserId.equals(order.getBuyerUserId())) {
            vo.setReason("只有该订单的买家才能评价");
            return vo;
        }

        // 2. 该服务商必须在这个订单里
        List<TOrderItem> items = orderItemMapper.selectByOrderNoAndSeller(orderNo, sellerUserId);
        if (items == null || items.isEmpty()) {
            vo.setReason("该服务商不在这个订单中");
            return vo;
        }

        TOrderItem first = items.get(0);
        vo.setSubOrderNo(first.getSubOrderNo());
        vo.setSkillId(first.getSkillId());
        vo.setSkillTitle(first.getSkillTitle());
        vo.setSkillPrice(first.getSkillPrice());
        vo.setFulfillStatus(first.getFulfillStatus());
        vo.setItemCount(items.size());

        // 3. 子单必须已完成（买家确认收货）
        //    同一个卖家的多条明细共享一个 sub_order_no，状态是按子单整批改的，
        //    所以取第一条的状态就代表整个子单；但仍然逐条检查一遍，
        //    避免历史脏数据里出现「同子单状态不一致」时的误判。
        boolean allFinished = items.stream()
                .allMatch(i -> FulfillStatusEnum.FINISHED.getCode().equals(i.getFulfillStatus()));
        if (!allFinished) {
            vo.setReason("服务尚未完成确认，请先确认收货后再评价");
            return vo;
        }

        // 4. 父单必须已支付（理论上 FINISHED 必然已支付，这里做防御性校验）
        if (!OrderStatusEnum.PAID.getCode().equals(order.getOrderStatus())
                && !OrderStatusEnum.FINISHED.getCode().equals(order.getOrderStatus())) {
            vo.setReason("订单当前状态不支持评价：" + OrderStatusEnum.descOf(order.getOrderStatus()));
            return vo;
        }

        vo.setAllowed(true);
        vo.setReason(null);
        return vo;
    }

    // ------------------------------------------------------------------
    // 下单内部步骤
    // ------------------------------------------------------------------

    /** 合并重复 skillId 并做数量校验 */
    private Map<Long, Integer> mergeItems(OrderCreateDto dto) {
        if (dto == null || dto.getItems() == null || dto.getItems().isEmpty()) {
            throw new BizException(ResultCode.PARAM_ERROR.getCode(), "请至少选择一个技能");
        }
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
        // 合并之后可能超过 99（同一个技能点了两次 60 份），这里再兜一次
        for (Map.Entry<Long, Integer> entry : merged.entrySet()) {
            if (entry.getValue() > 99) {
                throw new BizException(ResultCode.PARAM_ERROR.getCode(), "单个技能一次最多购买 99 份");
            }
        }
        return merged;
    }

    /** 买家收货地址：只信服务端按 (userId, addressId) 查出来的那一份 */
    private UserContactVo loadBuyerAddress(Long buyerUserId, Long addressId) {
        if (addressId == null) {
            throw new BizException(ResultCode.PARAM_ERROR.getCode(), "请选择收货地址");
        }
        Result<UserContactVo> result;
        try {
            result = userContactClient.getUserAddress(buyerUserId, addressId);
        } catch (Exception e) {
            throw new BizException(ResultCode.FAIL.getCode(),
                    "无法读取收货地址（skill-user 不可用），请稍后重试");
        }
        if (result == null || result.getData() == null) {
            throw new BizException(ResultCode.PARAM_ERROR.getCode(),
                    "收货地址不存在或不属于你，请重新选择");
        }
        UserContactVo address = result.getData();
        if (isBlank(address.getContactName()) || isBlank(address.getDetailAddress())) {
            throw new BizException(ResultCode.PARAM_ERROR.getCode(),
                    "收货地址信息不完整，请到地址页补全后重试");
        }
        return address;
    }

    /** 卖家默认地址：失败只降级（订单照下，只是没有卖家地址与距离） */
    private Map<Long, UserContactVo> loadSellerContacts(List<Long> sellerIds) {
        if (sellerIds == null || sellerIds.isEmpty()) {
            return Map.of();
        }
        try {
            Result<List<UserContactVo>> result = userContactClient.listContacts(sellerIds);
            if (result == null || result.getData() == null) {
                log.warn("查询卖家默认地址为空: sellerIds={}", sellerIds);
                return Map.of();
            }
            return result.getData().stream()
                    .filter(c -> c.getUserId() != null)
                    .collect(Collectors.toMap(UserContactVo::getUserId, c -> c, (a, b) -> a));
        } catch (Exception e) {
            log.warn("调用 skill-user 查询卖家地址失败，本单不记录卖家地址与距离: {}", e.getMessage());
            return Map.of();
        }
    }

    /** 距离：任一坐标缺失就返回 null（前端显示「距离暂不可用」），绝不让下单失败 */
    private Integer distanceToSeller(UserContactVo buyerAddress, UserContactVo sellerContact) {
        if (buyerAddress == null || sellerContact == null) {
            return null;
        }
        return distanceService.distanceMeters(
                buyerAddress.getLng(), buyerAddress.getLat(),
                sellerContact.getLng(), sellerContact.getLat());
    }

    private TOrderAddress buildBuyerAddressRow(TOrder order, UserContactVo address, LocalDateTime now) {
        TOrderAddress row = new TOrderAddress();
        row.setOrderId(order.getId());
        row.setOrderNo(order.getOrderNo());
        row.setAddrType(ADDR_TYPE_BUYER);
        row.setSellerUserId(null);
        row.setSubOrderNo(null);
        row.setContactName(address.getContactName());
        row.setContactPhone(defaultIfBlank(address.getContactPhone(), address.getPhone(), ""));
        row.setProvince(defaultIfBlank(address.getProvince(), "", ""));
        row.setCity(defaultIfBlank(address.getCity(), "", ""));
        row.setDistrict(defaultIfBlank(address.getDistrict(), "", ""));
        row.setDetailAddress(address.getDetailAddress());
        row.setLng(address.getLng());
        row.setLat(address.getLat());
        row.setDistanceM(null);
        row.setCreateTime(now);
        return row;
    }

    /**
     * 卖家服务地址快照。
     *
     * 卖家没填地址时返回 null —— 不写这一行，详情页显示「服务商未提供服务地址」。
     * 之所以不因为卖家缺地址就拒绝下单：技能交易有很多纯线上交付的场景，没有服务地很正常。
     */
    private TOrderAddress buildSellerAddressRow(TOrder order, Long sellerUserId, String subOrderNo,
                                                UserContactVo contact, Integer distanceM,
                                                LocalDateTime now) {
        if (contact == null || isBlank(contact.getDetailAddress())) {
            return null;
        }
        TOrderAddress row = new TOrderAddress();
        row.setOrderId(order.getId());
        row.setOrderNo(order.getOrderNo());
        row.setAddrType(ADDR_TYPE_SELLER);
        row.setSellerUserId(sellerUserId);
        row.setSubOrderNo(subOrderNo);
        row.setContactName(defaultIfBlank(contact.getContactName(), contact.getUsername(), "服务商"));
        row.setContactPhone(defaultIfBlank(contact.getContactPhone(), contact.getPhone(), ""));
        row.setProvince(defaultIfBlank(contact.getProvince(), "", ""));
        row.setCity(defaultIfBlank(contact.getCity(), "", ""));
        row.setDistrict(defaultIfBlank(contact.getDistrict(), "", ""));
        row.setDetailAddress(contact.getDetailAddress());
        row.setLng(contact.getLng());
        row.setLat(contact.getLat());
        row.setDistanceM(distanceM);
        row.setCreateTime(now);
        return row;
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

    // ------------------------------------------------------------------
    // 父单收口
    // ------------------------------------------------------------------

    /**
     * 所有子单都完成时把父单流转到 FINISHED。
     *
     * 这是「派生状态」的唯一写入点：父单不直接接受外部调用改成 FINISHED，
     * 只能由子单完成情况推导出来，避免出现「父单说完成了、子单还在待接单」的矛盾数据。
     */
    private void tryFinishParent(TOrder order) {
        if (!OrderStatusEnum.PAID.getCode().equals(order.getOrderStatus())) {
            return;
        }
        Long unfinished = orderItemMapper.countNotInFulfillStatus(order.getOrderNo(),
                FulfillStatusEnum.FINISHED.getCode());
        if (unfinished != null && unfinished > 0) {
            return;
        }
        int rows = orderMapper.updateToFinished(order.getOrderNo(),
                List.of(OrderStatusEnum.PAID.getCode()), LocalDateTime.now());
        if (rows > 0) {
            writeLog(order, OrderStatusEnum.PAID.getCode(), OrderStatusEnum.FINISHED.getCode(),
                    "所有子单已完成，整单交易完成", "system");
            log.info("订单交易完成: orderNo={}", order.getOrderNo());
        }
    }

    // ------------------------------------------------------------------
    // VO 组装
    // ------------------------------------------------------------------

    private OrderVo toVo(TOrder order, List<TOrderItem> items, List<TOrderAddress> addresses,
                         List<OrderLogVo> logs, boolean buyerView) {
        OrderVo vo = new OrderVo();
        vo.setOrderNo(order.getOrderNo());
        vo.setBuyerUserId(order.getBuyerUserId());
        vo.setSellerCount(order.getSellerCount());
        vo.setTotalAmount(order.getTotalAmount());
        vo.setPayAmount(order.getPayAmount());
        vo.setSellerDistanceM(order.getSellerDistanceM());
        vo.setOrderStatus(order.getOrderStatus());
        vo.setStatusDesc(OrderStatusEnum.descOf(order.getOrderStatus()));
        vo.setPayTime(order.getPayTime());
        vo.setFinishTime(order.getFinishTime());
        vo.setCancelTime(order.getCancelTime());
        vo.setRemark(order.getRemark());
        vo.setCreateTime(order.getCreateTime());
        vo.setUpdateTime(order.getUpdateTime());
        vo.setSubject(buildSubject(order, items));
        vo.setLogs(logs);
        vo.setPayable(OrderStatusEnum.payableCodes().contains(order.getOrderStatus()));
        vo.setFinishable(isFinishable(order, items));

        List<OrderItemVo> itemVos = toItemVos(items);
        vo.setItems(itemVos);

        // 买家地址：买家视角完整，卖家视角模糊化
        OrderAddressVo buyerAddress = null;
        for (TOrderAddress row : addresses) {
            if (Objects.equals(row.getAddrType(), ADDR_TYPE_BUYER)) {
                buyerAddress = toAddressVo(row, buyerView);
                break;
            }
        }
        vo.setBuyerAddress(buyerAddress);

        vo.setSubOrders(buildSubOrders(order, items, addresses, buyerView));
        return vo;
    }

    /** 按 subOrderNo 把明细聚成子单 */
    private List<SubOrderVo> buildSubOrders(TOrder order, List<TOrderItem> items,
                                            List<TOrderAddress> addresses, boolean buyerView) {
        Map<String, List<TOrderItem>> grouped = new LinkedHashMap<>();
        for (TOrderItem item : items) {
            // 历史数据可能没有 subOrderNo（迁移未跑），用 orderNo 兜底成一个子单，避免前端整片空白
            String key = item.getSubOrderNo() == null
                    ? order.getOrderNo() + SUB_ORDER_SEP + "1"
                    : item.getSubOrderNo();
            grouped.computeIfAbsent(key, k -> new ArrayList<>()).add(item);
        }

        List<SubOrderVo> subOrders = new ArrayList<>(grouped.size());
        for (Map.Entry<String, List<TOrderItem>> entry : grouped.entrySet()) {
            SubOrderVo sub = new SubOrderVo();
            sub.setSubOrderNo(entry.getKey());
            sub.setOrderNo(order.getOrderNo());
            sub.setOrderStatus(order.getOrderStatus());
            sub.setOrderStatusDesc(OrderStatusEnum.descOf(order.getOrderStatus()));
            sub.setCreateTime(order.getCreateTime());
            fillSubOrder(sub, entry.getValue(), addresses, buyerView);
            subOrders.add(sub);
        }
        return subOrders;
    }

    /**
     * 用明细 + 地址快照填充一个子单。
     *
     * @param buyerView 查看者是否是买家。不是买家（即卖家视角）时，买家收货地址会被模糊化。
     */
    private void fillSubOrder(SubOrderVo sub, List<TOrderItem> items,
                              List<TOrderAddress> addresses, boolean buyerView) {
        List<OrderItemVo> itemVos = toItemVos(items);
        sub.setItems(itemVos);
        sub.setItemCount(itemVos.size());

        BigDecimal subtotal = BigDecimal.ZERO;
        for (TOrderItem item : items) {
            if (item.getSubtotal() != null) {
                subtotal = subtotal.add(item.getSubtotal());
            }
        }
        sub.setSubtotal(subtotal);

        // 同一子单下所有明细的履约状态一定相同（改状态是按子单整批改的），取第一条即可
        String fulfillStatus = items.isEmpty() ? null : items.get(0).getFulfillStatus();
        sub.setFulfillStatus(fulfillStatus);
        sub.setFulfillStatusDesc(FulfillStatusEnum.descOf(fulfillStatus));
        sub.setSellerUserId(items.isEmpty() ? null : items.get(0).getSellerUserId());
        if (!items.isEmpty() && items.get(0).getCreateTime() != null) {
            sub.setCreateTime(items.get(0).getCreateTime());
        }

        for (TOrderAddress row : addresses) {
            if (Objects.equals(row.getAddrType(), ADDR_TYPE_SELLER)
                    && Objects.equals(row.getSubOrderNo(), sub.getSubOrderNo())) {
                sub.setSellerAddress(toAddressVo(row, true));
                sub.setDistanceM(row.getDistanceM());
            }
            if (Objects.equals(row.getAddrType(), ADDR_TYPE_BUYER)) {
                // 卖家视角必须模糊化：能判断距离，但看不到门牌号
                sub.setBuyerAddress(toAddressVo(row, buyerView));
            }
        }
    }

    private List<OrderItemVo> toItemVos(List<TOrderItem> items) {
        List<OrderItemVo> list = new ArrayList<>(items.size());
        for (TOrderItem item : items) {
            OrderItemVo vo = new OrderItemVo();
            vo.setSkillId(item.getSkillId());
            vo.setSkillTitle(item.getSkillTitle());
            vo.setSkillPrice(item.getSkillPrice());
            vo.setNum(item.getNum());
            vo.setSubtotal(item.getSubtotal());
            vo.setDiscountAmount(item.getDiscountAmount());
            vo.setSellerUserId(item.getSellerUserId());
            vo.setSubOrderNo(item.getSubOrderNo());
            vo.setFulfillStatus(item.getFulfillStatus());
            vo.setFulfillStatusDesc(FulfillStatusEnum.descOf(item.getFulfillStatus()));
            list.add(vo);
        }
        return list;
    }

    /**
     * 地址快照 -> VO。
     *
     * @param full 是否返回完整地址。false 时做模糊化，用于「卖家查看买家地址」：
     *             详细地址隐去、姓名与手机号打码、坐标保留到 2 位小数（约 1km 精度）。
     *             目的是让卖家能判断「多远」，但不能直接拿到买家的精确住址。
     */
    private OrderAddressVo toAddressVo(TOrderAddress row, boolean full) {
        if (row == null) {
            return null;
        }
        OrderAddressVo vo = new OrderAddressVo();
        vo.setAddrType(row.getAddrType());
        vo.setSellerUserId(row.getSellerUserId());
        vo.setSubOrderNo(row.getSubOrderNo());
        vo.setContactName(row.getContactName());
        vo.setContactPhone(row.getContactPhone());
        vo.setProvince(row.getProvince());
        vo.setCity(row.getCity());
        vo.setDistrict(row.getDistrict());
        vo.setDetailAddress(row.getDetailAddress());
        vo.setLng(row.getLng());
        vo.setLat(row.getLat());
        vo.setDistanceM(row.getDistanceM());
        vo.setMasked(!full);

        if (full) {
            vo.setAddressText(joinAddress(row.getProvince(), row.getCity(),
                    row.getDistrict(), row.getDetailAddress()));
        } else {
            vo.setContactName(maskName(row.getContactName()));
            vo.setContactPhone(maskPhone(row.getContactPhone()));
            vo.setDetailAddress("（详细地址在接单后可见）");
            // 坐标降到 2 位小数 ≈ 1km：足够判断距离，不足以定位到门牌
            vo.setLng(row.getLng() == null ? null : row.getLng().setScale(2, RoundingMode.HALF_UP));
            vo.setLat(row.getLat() == null ? null : row.getLat().setScale(2, RoundingMode.HALF_UP));
            vo.setAddressText(joinAddress(row.getProvince(), row.getCity(), row.getDistrict(), null));
        }
        return vo;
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
            vo.setBeforeStatusDesc(log.getBeforeStatus() == null
                    ? null : OrderStatusEnum.descOf(log.getBeforeStatus()));
            vo.setAfterStatus(log.getAfterStatus());
            vo.setAfterStatusDesc(log.getAfterStatus() == null
                    ? null : OrderStatusEnum.descOf(log.getAfterStatus()));
            vo.setOperateDesc(log.getOperateDesc());
            vo.setOperator(log.getOperator());
            vo.setCreateTime(log.getCreateTime());
            result.add(vo);
        }
        return result;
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

    /** 前端传的状态名做白名单校验：未知状态直接报错，避免拼错状态导致"查不到"被误解成"没数据" */
    private String normalizeOrderStatus(String status) {
        if (isBlank(status)) {
            return null;
        }
        OrderStatusEnum statusEnum = OrderStatusEnum.getByCode(status);
        if (statusEnum == null) {
            throw new BizException(ResultCode.PARAM_ERROR.getCode(),
                    "订单状态不合法：" + status + "，可选值见 OrderStatusEnum");
        }
        return statusEnum.getCode();
    }

    private String normalizeFulfillStatus(String fulfillStatus) {
        if (isBlank(fulfillStatus)) {
            return null;
        }
        FulfillStatusEnum statusEnum = FulfillStatusEnum.getByCode(fulfillStatus);
        if (statusEnum == null) {
            throw new BizException(ResultCode.PARAM_ERROR.getCode(),
                    "履约状态不合法：" + fulfillStatus + "，可选值见 FulfillStatusEnum");
        }
        return statusEnum.getCode();
    }

    private boolean isFinishable(TOrder order, List<TOrderItem> items) {
        if (!OrderStatusEnum.PAID.getCode().equals(order.getOrderStatus())) {
            return false;
        }
        List<String> finishable = FulfillStatusEnum.finishableCodes();
        return items.stream().anyMatch(i -> finishable.contains(i.getFulfillStatus()));
    }

    private String generateOrderNo() {
        return ORDER_NO_FMT.format(LocalDateTime.now())
                + String.format("%06d", ThreadLocalRandom.current().nextInt(1_000_000));
    }

    private String buildSubOrderNo(String orderNo, int index) {
        return orderNo + SUB_ORDER_SEP + index;
    }

    /** 支付宝 subject：用第一个技能标题 + 总数，太长会被支付宝截断，这儿先自己压到 100 字内 */
    private String buildSubject(TOrder order, List<TOrderItem> items) {
        String name = (items == null || items.isEmpty() || items.get(0).getSkillTitle() == null)
                ? "技能服务" : items.get(0).getSkillTitle();
        if (items != null && items.size() > 1) {
            name = name + " 等 " + items.size() + " 项";
        }
        String subject = "技能订单：" + name;
        return subject.length() > 100 ? subject.substring(0, 100) : subject;
    }

    private Map<Long, List<TOrderItem>> groupItemsByOrderId(List<TOrderItem> items) {
        if (items == null || items.isEmpty()) {
            return Map.of();
        }
        Map<Long, List<TOrderItem>> grouped = new HashMap<>();
        for (TOrderItem item : items) {
            if (item.getOrderId() == null) {
                continue;
            }
            grouped.computeIfAbsent(item.getOrderId(), k -> new ArrayList<>()).add(item);
        }
        return grouped;
    }

    private Map<String, List<TOrderAddress>> groupAddressByOrderNo(List<TOrderAddress> addresses) {
        if (addresses == null || addresses.isEmpty()) {
            return Map.of();
        }
        Map<String, List<TOrderAddress>> grouped = new HashMap<>();
        for (TOrderAddress address : addresses) {
            if (address.getOrderNo() == null) {
                continue;
            }
            grouped.computeIfAbsent(address.getOrderNo(), k -> new ArrayList<>()).add(address);
        }
        return grouped;
    }

    private void writeLog(TOrder order, String beforeStatus, String afterStatus,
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

    /** 省 市 区 详细地址；全空返回 null */
    private static String joinAddress(String province, String city, String district, String detail) {
        StringBuilder sb = new StringBuilder();
        for (String part : new String[]{province, city, district, detail}) {
            if (part == null || part.isBlank()) {
                continue;
            }
            if (sb.length() > 0) {
                sb.append(' ');
            }
            sb.append(part.trim());
        }
        return sb.length() == 0 ? null : sb.toString();
    }

    /** 只保留姓 + 星号，如「张*」 */
    private static String maskName(String name) {
        if (isBlank(name)) {
            return name;
        }
        String trimmed = name.trim();
        return trimmed.charAt(0) + "*";
    }

    /** 手机号打码：138****1234 */
    private static String maskPhone(String phone) {
        if (isBlank(phone) || phone.length() < 7) {
            return phone;
        }
        return phone.substring(0, 3) + "****" + phone.substring(phone.length() - 4);
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private static String defaultIfBlank(String value, String fallback, String defaultValue) {
        if (!isBlank(value)) {
            return value;
        }
        if (!isBlank(fallback)) {
            return fallback;
        }
        return defaultValue;
    }

    /**
     * 下单过程中的明细草稿：技能快照 + 数量 + 已算好的小计。
     *
     * 用 record 而不是可变对象：这三个值一旦算出来就不该再被改动，
     * 金额计算全程不可变，少一类改错金额的可能。
     */
    private record ItemDraft(SkillSnapshotVo skill, int num, BigDecimal subtotal) {
    }
}
