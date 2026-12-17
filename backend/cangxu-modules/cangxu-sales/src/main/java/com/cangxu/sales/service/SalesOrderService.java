package com.cangxu.sales.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.cangxu.core.constant.CangXuConstants;
import com.cangxu.core.exception.CangXuErrorCode;
import com.cangxu.core.idempotency.DeadlockRetryHelper;
import com.cangxu.core.idempotency.IdempotencyHelper;
import com.cangxu.core.idempotency.OrderNoGenerator;
import com.cangxu.core.security.WarehouseScopeGuard;
import com.cangxu.inventory.domain.cmd.SalesStockCmd;
import com.cangxu.inventory.service.InventoryCommandService;
import com.cangxu.master.domain.CxCustomer;
import com.cangxu.master.domain.CxSku;
import com.cangxu.master.domain.CxWarehouse;
import com.cangxu.master.mapper.CxCustomerMapper;
import com.cangxu.master.mapper.CxSkuMapper;
import com.cangxu.master.mapper.CxWarehouseMapper;
import com.cangxu.sales.domain.CxSalesDelivery;
import com.cangxu.sales.domain.CxSalesDeliveryItem;
import com.cangxu.sales.domain.CxSalesItem;
import com.cangxu.sales.domain.CxSalesOrder;
import com.cangxu.sales.domain.bo.SalesOrderSaveBo;
import com.cangxu.sales.domain.enums.SalesOrderStatus;
import com.cangxu.sales.domain.vo.SalesDeliveryDetailVo;
import com.cangxu.sales.domain.vo.SalesOrderDetailVo;
import com.cangxu.sales.mapper.CxSalesDeliveryItemMapper;
import com.cangxu.sales.mapper.CxSalesDeliveryMapper;
import com.cangxu.sales.mapper.CxSalesItemMapper;
import com.cangxu.sales.mapper.CxSalesOrderMapper;
import lombok.RequiredArgsConstructor;
import org.dromara.common.core.domain.PageResult;
import org.dromara.common.core.exception.ServiceException;
import org.dromara.common.core.utils.StringUtils;
import org.dromara.common.mybatis.core.page.PageQuery;
import org.dromara.common.satoken.utils.LoginHelper;
import org.dromara.system.api.model.LoginUser;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class SalesOrderService {

    private static final String ACTION_APPROVE = "SALES_APPROVE";
    private static final String ACTION_CANCEL = "SALES_CANCEL";
    private static final String ACTION_DELIVER = "SALES_DELIVER";

    private final CxSalesOrderMapper orderMapper;
    private final CxSalesItemMapper itemMapper;
    private final CxSalesDeliveryMapper deliveryMapper;
    private final CxSalesDeliveryItemMapper deliveryItemMapper;
    private final CxWarehouseMapper warehouseMapper;
    private final CxCustomerMapper customerMapper;
    private final CxSkuMapper skuMapper;
    private final WarehouseScopeGuard warehouseScopeGuard;
    private final InventoryCommandService inventoryCommandService;
    private final IdempotencyHelper idempotencyHelper;
    private final DeadlockRetryHelper deadlockRetryHelper;
    private final TransactionTemplate transactionTemplate;

    public PageResult<SalesOrderDetailVo> queryOrderPage(Long warehouseId, String status, String orderNo, PageQuery pageQuery) {
        if (warehouseId != null) {
            warehouseScopeGuard.checkWarehouseAccess(warehouseId);
        }
        Set<Long> allowedWhIds = warehouseScopeGuard.getAuthorizedWarehouseIds();
        if (allowedWhIds != null && allowedWhIds.isEmpty()) {
            return PageResult.build(Collections.emptyList(), 0);
        }
        LambdaQueryWrapper<CxSalesOrder> qw = new LambdaQueryWrapper<CxSalesOrder>()
            .eq(warehouseId != null, CxSalesOrder::getWarehouseId, warehouseId)
            .in(warehouseId == null && allowedWhIds != null, CxSalesOrder::getWarehouseId, allowedWhIds)
            .eq(StringUtils.isNotBlank(status), CxSalesOrder::getStatus, status)
            .like(StringUtils.isNotBlank(orderNo), CxSalesOrder::getOrderNo, orderNo)
            .orderByDesc(CxSalesOrder::getId);

        Page<CxSalesOrder> page = orderMapper.selectPage(pageQuery.build(), qw);
        List<CxSalesOrder> records = page.getRecords();
        if (records.isEmpty()) {
            return PageResult.build(Collections.emptyList(), page.getTotal());
        }
        Set<Long> whIds = records.stream().map(CxSalesOrder::getWarehouseId).collect(Collectors.toSet());
        Map<Long, CxWarehouse> whMap = warehouseMapper.selectBatchIds(whIds).stream()
            .collect(Collectors.toMap(CxWarehouse::getId, Function.identity()));

        List<SalesOrderDetailVo> vos = records.stream().map(o -> toOrderVo(o, whMap.get(o.getWarehouseId()), null, null)).toList();
        return PageResult.build(vos, page.getTotal());
    }

    public SalesOrderDetailVo getOrderDetail(Long id) {
        CxSalesOrder order = orderMapper.selectById(id);
        if (order == null) {
            throw new ServiceException("销售订单不存在");
        }
        warehouseScopeGuard.checkWarehouseAccess(order.getWarehouseId());
        CxWarehouse wh = warehouseMapper.selectById(order.getWarehouseId());
        List<CxSalesItem> items = itemMapper.selectList(
            new LambdaQueryWrapper<CxSalesItem>().eq(CxSalesItem::getOrderId, id).orderByAsc(CxSalesItem::getLineNo)
        );
        CxSalesDelivery delivery = deliveryMapper.selectOne(
            new LambdaQueryWrapper<CxSalesDelivery>().eq(CxSalesDelivery::getSalesOrderId, id)
        );
        SalesDeliveryDetailVo deliveryVo = delivery == null ? null : getDeliveryDetail(delivery.getId());
        return toOrderVo(order, wh, items, deliveryVo);
    }

    public PageResult<SalesDeliveryDetailVo> queryDeliveryPage(Long warehouseId, String deliveryNo, String salesOrderNo, PageQuery pageQuery) {
        if (warehouseId != null) {
            warehouseScopeGuard.checkWarehouseAccess(warehouseId);
        }
        Set<Long> allowedWhIds = warehouseScopeGuard.getAuthorizedWarehouseIds();
        if (allowedWhIds != null && allowedWhIds.isEmpty()) {
            return PageResult.build(Collections.emptyList(), 0);
        }
        LambdaQueryWrapper<CxSalesDelivery> qw = new LambdaQueryWrapper<CxSalesDelivery>()
            .eq(warehouseId != null, CxSalesDelivery::getWarehouseId, warehouseId)
            .in(warehouseId == null && allowedWhIds != null, CxSalesDelivery::getWarehouseId, allowedWhIds)
            .like(StringUtils.isNotBlank(deliveryNo), CxSalesDelivery::getDeliveryNo, deliveryNo)
            .like(StringUtils.isNotBlank(salesOrderNo), CxSalesDelivery::getSalesOrderNo, salesOrderNo)
            .orderByDesc(CxSalesDelivery::getId);

        Page<CxSalesDelivery> page = deliveryMapper.selectPage(pageQuery.build(), qw);
        List<CxSalesDelivery> records = page.getRecords();
        if (records.isEmpty()) {
            return PageResult.build(Collections.emptyList(), page.getTotal());
        }
        Set<Long> whIds = records.stream().map(CxSalesDelivery::getWarehouseId).collect(Collectors.toSet());
        Map<Long, CxWarehouse> whMap = warehouseMapper.selectBatchIds(whIds).stream()
            .collect(Collectors.toMap(CxWarehouse::getId, Function.identity()));
        Set<Long> cusIds = records.stream().map(CxSalesDelivery::getCustomerId).collect(Collectors.toSet());
        Map<Long, CxCustomer> cusMap = customerMapper.selectBatchIds(cusIds).stream()
            .collect(Collectors.toMap(CxCustomer::getId, Function.identity()));

        List<SalesDeliveryDetailVo> vos = records.stream()
            .map(d -> toDeliveryVo(d, whMap.get(d.getWarehouseId()), cusMap.get(d.getCustomerId()), null))
            .toList();
        return PageResult.build(vos, page.getTotal());
    }

    public SalesDeliveryDetailVo getDeliveryDetail(Long id) {
        CxSalesDelivery delivery = deliveryMapper.selectById(id);
        if (delivery == null) {
            throw new ServiceException("销售出库单不存在");
        }
        warehouseScopeGuard.checkWarehouseAccess(delivery.getWarehouseId());
        CxWarehouse wh = warehouseMapper.selectById(delivery.getWarehouseId());
        CxCustomer cus = customerMapper.selectById(delivery.getCustomerId());
        List<CxSalesDeliveryItem> items = deliveryItemMapper.selectList(
            new LambdaQueryWrapper<CxSalesDeliveryItem>().eq(CxSalesDeliveryItem::getDeliveryId, id).orderByAsc(CxSalesDeliveryItem::getId)
        );
        return toDeliveryVo(delivery, wh, cus, items);
    }

    @Transactional(rollbackFor = Exception.class)
    public Long saveDraft(SalesOrderSaveBo bo) {
        warehouseScopeGuard.checkWarehouseAccess(bo.getWarehouseId());

        CxWarehouse wh = warehouseMapper.selectById(bo.getWarehouseId());
        if (wh == null || !CangXuConstants.STATUS_ENABLED.equals(wh.getStatus())) {
            throw new ServiceException("目标仓库不存在或已停用");
        }
        CxCustomer customer = customerMapper.selectById(bo.getCustomerId());
        if (customer == null || !CangXuConstants.STATUS_ENABLED.equals(customer.getStatus())) {
            throw new ServiceException("客户不存在或已停用");
        }

        Set<Long> seenSkuIds = new HashSet<>();
        for (SalesOrderSaveBo.ItemBo item : bo.getItems()) {
            if (!seenSkuIds.add(item.getSkuId())) {
                throw new ServiceException("同一销售订单中不能包含重复的 SKU");
            }
        }
        Map<Long, CxSku> skuMap = skuMapper.selectBatchIds(seenSkuIds).stream()
            .collect(Collectors.toMap(CxSku::getId, Function.identity()));
        if (skuMap.size() != seenSkuIds.size()) {
            throw new ServiceException("销售明细包含不存在的 SKU");
        }
        for (CxSku sku : skuMap.values()) {
            if (!CangXuConstants.STATUS_ENABLED.equals(sku.getStatus())) {
                throw new ServiceException("SKU 已停用，禁止下单：" + sku.getSkuCode());
            }
        }

        int totalQty = 0;
        BigDecimal totalAmount = BigDecimal.ZERO;
        List<CxSalesItem> newItems = new ArrayList<>();
        int lineNo = 1;
        for (SalesOrderSaveBo.ItemBo itemBo : bo.getItems()) {
            CxSku sku = skuMap.get(itemBo.getSkuId());
            BigDecimal price = itemBo.getUnitPrice().setScale(2, RoundingMode.HALF_UP);
            BigDecimal lineAmount = price.multiply(BigDecimal.valueOf(itemBo.getQty())).setScale(2, RoundingMode.HALF_UP);
            totalQty += itemBo.getQty();
            totalAmount = totalAmount.add(lineAmount);

            CxSalesItem item = new CxSalesItem();
            item.setLineNo(lineNo++);
            item.setSkuId(sku.getId());
            item.setSkuCode(sku.getSkuCode());
            item.setSkuName(sku.getSkuName());
            item.setSpecText(sku.getSpecText());
            item.setQty(itemBo.getQty());
            item.setUnitPrice(price);
            item.setLineAmount(lineAmount);
            newItems.add(item);
        }

        Long opId = LoginHelper.getUserId();
        LocalDateTime now = LocalDateTime.now();
        CxSalesOrder order;
        if (bo.getId() == null) {
            order = new CxSalesOrder();
            order.setOrderNo(OrderNoGenerator.next("SO"));
            order.setStatus(SalesOrderStatus.DRAFT.name());
            order.setCreateBy(opId);
            order.setCreateTime(now);
        } else {
            order = orderMapper.selectByIdForUpdate(bo.getId());
            if (order == null) {
                throw new ServiceException("销售订单不存在");
            }
            warehouseScopeGuard.checkWarehouseAccess(order.getWarehouseId());
            if (!SalesOrderStatus.DRAFT.name().equals(order.getStatus())) {
                throw CangXuErrorCode.INVALID_ORDER_STATUS.toException("仅草稿状态的销售订单允许编辑");
            }
            itemMapper.delete(new LambdaQueryWrapper<CxSalesItem>().eq(CxSalesItem::getOrderId, order.getId()));
        }

        order.setWarehouseId(wh.getId());
        order.setCustomerId(customer.getId());
        order.setCustomerName(customer.getName());
        order.setTotalQty(totalQty);
        order.setTotalAmount(totalAmount);
        order.setRemark(bo.getRemark());
        order.setRejectReason(null);
        order.setUpdateBy(opId);
        order.setUpdateTime(now);

        if (bo.getId() == null) {
            orderMapper.insert(order);
        } else {
            orderMapper.updateById(order);
        }
        for (CxSalesItem item : newItems) {
            item.setOrderId(order.getId());
            itemMapper.insert(item);
        }
        return order.getId();
    }

    @Transactional(rollbackFor = Exception.class)
    public void submit(Long id) {
        CxSalesOrder order = orderMapper.selectByIdForUpdate(id);
        if (order == null) {
            throw new ServiceException("销售订单不存在");
        }
        warehouseScopeGuard.checkWarehouseAccess(order.getWarehouseId());
        if (!SalesOrderStatus.DRAFT.name().equals(order.getStatus())) {
            throw CangXuErrorCode.INVALID_ORDER_STATUS.toException("仅草稿状态的销售订单允许提交");
        }
        order.setStatus(SalesOrderStatus.PENDING_APPROVAL.name());
        order.setSubmitBy(LoginHelper.getUserId());
        order.setSubmitTime(LocalDateTime.now());
        order.setUpdateBy(LoginHelper.getUserId());
        order.setUpdateTime(LocalDateTime.now());
        orderMapper.updateById(order);
    }

    @Transactional(rollbackFor = Exception.class)
    public void reject(Long id, String reason) {
        CxSalesOrder order = orderMapper.selectByIdForUpdate(id);
        if (order == null) {
            throw new ServiceException("销售订单不存在");
        }
        warehouseScopeGuard.checkWarehouseAccess(order.getWarehouseId());
        if (!SalesOrderStatus.PENDING_APPROVAL.name().equals(order.getStatus())) {
            throw CangXuErrorCode.INVALID_ORDER_STATUS.toException("仅待审核状态的销售订单允许驳回");
        }
        order.setStatus(SalesOrderStatus.DRAFT.name());
        order.setRejectReason(reason);
        order.setUpdateBy(LoginHelper.getUserId());
        order.setUpdateTime(LocalDateTime.now());
        orderMapper.updateById(order);
    }

    /**
     * 审核通过并预占库存（幂等 + 死锁重试 + 任意一行缺货整单回滚）
     */
    public SalesOrderDetailVo approve(Long orderId, String rawRequestKey) {
        String requestKey = idempotencyHelper.requireKey(rawRequestKey);
        String requestHash = idempotencyHelper.sha256(ACTION_APPROVE + "|" + orderId);
        LoginUser loginUser = LoginHelper.getLoginUser();
        Long operatorId = loginUser.getUserId();
        String operatorName = StringUtils.blankToDefault(loginUser.getNickname(), loginUser.getUsername());

        return deadlockRetryHelper.executeWithRetry(() -> transactionTemplate.execute(status -> {
            // 先锁订单，再建立一致性读快照，确保等待中的重试能读到前一事务提交的幂等结果。
            CxSalesOrder order = orderMapper.selectByIdForUpdate(orderId);
            SalesOrderDetailVo replayed = idempotencyHelper.checkAndReplay(
                operatorId, ACTION_APPROVE, requestKey, requestHash, SalesOrderDetailVo.class
            );
            if (replayed != null) {
                return replayed;
            }

            if (order == null) {
                throw new ServiceException("销售订单不存在");
            }
            warehouseScopeGuard.checkWarehouseAccess(order.getWarehouseId());
            if (!SalesOrderStatus.PENDING_APPROVAL.name().equals(order.getStatus())) {
                throw CangXuErrorCode.INVALID_ORDER_STATUS.toException("仅待审核状态的销售订单允许审核");
            }

            List<CxSalesItem> items = itemMapper.selectList(
                new LambdaQueryWrapper<CxSalesItem>().eq(CxSalesItem::getOrderId, orderId).orderByAsc(CxSalesItem::getLineNo)
            );
            LocalDateTime now = LocalDateTime.now();

            SalesStockCmd cmd = buildSalesStockCmd(order, null, operatorId, operatorName, requestKey, now, items);
            inventoryCommandService.reserveForSalesOrder(cmd);

            order.setStatus(SalesOrderStatus.PENDING_DELIVERY.name());
            order.setApproveBy(operatorId);
            order.setApproveTime(now);
            order.setUpdateBy(operatorId);
            order.setUpdateTime(now);
            orderMapper.updateById(order);

            CxWarehouse wh = warehouseMapper.selectById(order.getWarehouseId());
            SalesOrderDetailVo vo = toOrderVo(order, wh, items, null);
            idempotencyHelper.saveSuccess(
                operatorId, ACTION_APPROVE, requestKey, requestHash,
                order.getWarehouseId(), "SALES_ORDER", order.getId(), vo
            );
            return vo;
        }));
    }

    /**
     * 取消销售订单（若已预占则同事务释放预占）
     */
    public SalesOrderDetailVo cancel(Long orderId, String rawRequestKey) {
        String requestKey = idempotencyHelper.requireKey(rawRequestKey);
        String requestHash = idempotencyHelper.sha256(ACTION_CANCEL + "|" + orderId);
        LoginUser loginUser = LoginHelper.getLoginUser();
        Long operatorId = loginUser.getUserId();
        String operatorName = StringUtils.blankToDefault(loginUser.getNickname(), loginUser.getUsername());

        return deadlockRetryHelper.executeWithRetry(() -> transactionTemplate.execute(status -> {
            // 先锁订单，再建立一致性读快照，确保等待中的重试能读到前一事务提交的幂等结果。
            CxSalesOrder order = orderMapper.selectByIdForUpdate(orderId);
            SalesOrderDetailVo replayed = idempotencyHelper.checkAndReplay(
                operatorId, ACTION_CANCEL, requestKey, requestHash, SalesOrderDetailVo.class
            );
            if (replayed != null) {
                return replayed;
            }

            if (order == null) {
                throw new ServiceException("销售订单不存在");
            }
            warehouseScopeGuard.checkWarehouseAccess(order.getWarehouseId());

            String currentStatus = order.getStatus();
            if (!SalesOrderStatus.DRAFT.name().equals(currentStatus)
                && !SalesOrderStatus.PENDING_APPROVAL.name().equals(currentStatus)
                && !SalesOrderStatus.PENDING_DELIVERY.name().equals(currentStatus)) {
                throw CangXuErrorCode.INVALID_ORDER_STATUS.toException("已完成或已取消的销售订单不可取消");
            }

            List<CxSalesItem> items = itemMapper.selectList(
                new LambdaQueryWrapper<CxSalesItem>().eq(CxSalesItem::getOrderId, orderId).orderByAsc(CxSalesItem::getLineNo)
            );
            LocalDateTime now = LocalDateTime.now();

            if (SalesOrderStatus.PENDING_DELIVERY.name().equals(currentStatus)) {
                SalesStockCmd cmd = buildSalesStockCmd(order, null, operatorId, operatorName, requestKey, now, items);
                inventoryCommandService.releaseSalesReservation(cmd);
            }

            order.setStatus(SalesOrderStatus.CANCELLED.name());
            order.setCancelBy(operatorId);
            order.setCancelTime(now);
            order.setUpdateBy(operatorId);
            order.setUpdateTime(now);
            orderMapper.updateById(order);

            CxWarehouse wh = warehouseMapper.selectById(order.getWarehouseId());
            SalesOrderDetailVo vo = toOrderVo(order, wh, items, null);
            idempotencyHelper.saveSuccess(
                operatorId, ACTION_CANCEL, requestKey, requestHash,
                order.getWarehouseId(), "SALES_ORDER", order.getId(), vo
            );
            return vo;
        }));
    }

    /**
     * 整单确认发货（幂等 + 死锁重试 + 同事务扣减实物与预占并写流水）
     */
    public SalesDeliveryDetailVo deliver(Long orderId, String rawRequestKey) {
        String requestKey = idempotencyHelper.requireKey(rawRequestKey);
        String requestHash = idempotencyHelper.sha256(ACTION_DELIVER + "|" + orderId);
        LoginUser loginUser = LoginHelper.getLoginUser();
        Long operatorId = loginUser.getUserId();
        String operatorName = StringUtils.blankToDefault(loginUser.getNickname(), loginUser.getUsername());

        return deadlockRetryHelper.executeWithRetry(() -> transactionTemplate.execute(status -> {
            // 先锁订单，再建立一致性读快照，确保等待中的重试能读到前一事务提交的幂等结果。
            CxSalesOrder order = orderMapper.selectByIdForUpdate(orderId);
            SalesDeliveryDetailVo replayed = idempotencyHelper.checkAndReplay(
                operatorId, ACTION_DELIVER, requestKey, requestHash, SalesDeliveryDetailVo.class
            );
            if (replayed != null) {
                return replayed;
            }

            if (order == null) {
                throw new ServiceException("销售订单不存在");
            }
            warehouseScopeGuard.checkWarehouseAccess(order.getWarehouseId());
            if (!SalesOrderStatus.PENDING_DELIVERY.name().equals(order.getStatus())) {
                throw CangXuErrorCode.INVALID_ORDER_STATUS.toException("仅待出库状态的销售订单允许发货");
            }

            List<CxSalesItem> items = itemMapper.selectList(
                new LambdaQueryWrapper<CxSalesItem>().eq(CxSalesItem::getOrderId, orderId).orderByAsc(CxSalesItem::getLineNo)
            );
            LocalDateTime now = LocalDateTime.now();

            CxSalesDelivery delivery = new CxSalesDelivery();
            delivery.setDeliveryNo(OrderNoGenerator.next("SD"));
            delivery.setSalesOrderId(order.getId());
            delivery.setSalesOrderNo(order.getOrderNo());
            delivery.setWarehouseId(order.getWarehouseId());
            delivery.setCustomerId(order.getCustomerId());
            delivery.setTotalQty(order.getTotalQty());
            delivery.setTotalAmount(order.getTotalAmount());
            delivery.setOperatorId(operatorId);
            delivery.setOperatorName(operatorName);
            delivery.setDeliverTime(now);
            delivery.setCreateTime(now);
            deliveryMapper.insert(delivery);

            List<CxSalesDeliveryItem> deliveryItems = new ArrayList<>();
            for (CxSalesItem soItem : items) {
                CxSalesDeliveryItem di = new CxSalesDeliveryItem();
                di.setDeliveryId(delivery.getId());
                di.setSalesItemId(soItem.getId());
                di.setSkuId(soItem.getSkuId());
                di.setSkuCode(soItem.getSkuCode());
                di.setSkuName(soItem.getSkuName());
                di.setQty(soItem.getQty());
                di.setUnitPrice(soItem.getUnitPrice());
                di.setLineAmount(soItem.getLineAmount());
                deliveryItemMapper.insert(di);
                deliveryItems.add(di);
            }

            SalesStockCmd cmd = buildSalesStockCmd(order, delivery.getDeliveryNo(), operatorId, operatorName, requestKey, now, items);
            inventoryCommandService.deliverForSalesOrder(cmd);

            order.setStatus(SalesOrderStatus.COMPLETED.name());
            order.setDeliverBy(operatorId);
            order.setDeliverTime(now);
            order.setUpdateBy(operatorId);
            order.setUpdateTime(now);
            orderMapper.updateById(order);

            CxWarehouse wh = warehouseMapper.selectById(order.getWarehouseId());
            CxCustomer cus = customerMapper.selectById(order.getCustomerId());
            SalesDeliveryDetailVo vo = toDeliveryVo(delivery, wh, cus, deliveryItems);
            idempotencyHelper.saveSuccess(
                operatorId, ACTION_DELIVER, requestKey, requestHash,
                order.getWarehouseId(), "SALES_DELIVERY", delivery.getId(), vo
            );
            return vo;
        }));
    }

    private SalesStockCmd buildSalesStockCmd(CxSalesOrder order, String deliveryNo,
                                            Long operatorId, String operatorName,
                                            String requestKey, LocalDateTime now,
                                            List<CxSalesItem> items) {
        SalesStockCmd cmd = new SalesStockCmd();
        cmd.setOrderId(order.getId());
        cmd.setOrderNo(order.getOrderNo());
        cmd.setDeliveryNo(deliveryNo);
        cmd.setWarehouseId(order.getWarehouseId());
        cmd.setOperatorId(operatorId);
        cmd.setOperatorName(operatorName);
        cmd.setRequestKey(requestKey);
        cmd.setOccurredAt(now);
        cmd.setItems(items.stream().map(i -> {
            SalesStockCmd.Item ci = new SalesStockCmd.Item();
            ci.setSalesItemId(i.getId());
            ci.setSkuId(i.getSkuId());
            ci.setSkuCode(i.getSkuCode());
            ci.setQty(i.getQty());
            return ci;
        }).toList());
        return cmd;
    }

    private SalesOrderDetailVo toOrderVo(CxSalesOrder o, CxWarehouse wh, List<CxSalesItem> items, SalesDeliveryDetailVo delivery) {
        SalesOrderDetailVo vo = new SalesOrderDetailVo();
        vo.setId(o.getId());
        vo.setOrderNo(o.getOrderNo());
        vo.setWarehouseId(o.getWarehouseId());
        vo.setWarehouseName(wh == null ? null : wh.getName());
        vo.setCustomerId(o.getCustomerId());
        vo.setCustomerName(o.getCustomerName());
        vo.setStatus(o.getStatus());
        vo.setTotalQty(o.getTotalQty());
        vo.setTotalAmount(o.getTotalAmount());
        vo.setRemark(o.getRemark());
        vo.setRejectReason(o.getRejectReason());
        vo.setSubmitBy(o.getSubmitBy());
        vo.setSubmitTime(o.getSubmitTime());
        vo.setApproveBy(o.getApproveBy());
        vo.setApproveTime(o.getApproveTime());
        vo.setDeliverBy(o.getDeliverBy());
        vo.setDeliverTime(o.getDeliverTime());
        vo.setCancelBy(o.getCancelBy());
        vo.setCancelTime(o.getCancelTime());
        vo.setCreateBy(o.getCreateBy());
        vo.setCreateTime(o.getCreateTime());
        vo.setItems(items);
        vo.setDelivery(delivery);
        return vo;
    }

    private SalesDeliveryDetailVo toDeliveryVo(CxSalesDelivery d, CxWarehouse wh, CxCustomer cus, List<CxSalesDeliveryItem> items) {
        SalesDeliveryDetailVo vo = new SalesDeliveryDetailVo();
        vo.setId(d.getId());
        vo.setDeliveryNo(d.getDeliveryNo());
        vo.setSalesOrderId(d.getSalesOrderId());
        vo.setSalesOrderNo(d.getSalesOrderNo());
        vo.setWarehouseId(d.getWarehouseId());
        vo.setWarehouseName(wh == null ? null : wh.getName());
        vo.setCustomerId(d.getCustomerId());
        vo.setCustomerName(cus == null ? null : cus.getName());
        vo.setTotalQty(d.getTotalQty());
        vo.setTotalAmount(d.getTotalAmount());
        vo.setOperatorId(d.getOperatorId());
        vo.setOperatorName(d.getOperatorName());
        vo.setDeliverTime(d.getDeliverTime());
        vo.setItems(items);
        return vo;
    }
}
