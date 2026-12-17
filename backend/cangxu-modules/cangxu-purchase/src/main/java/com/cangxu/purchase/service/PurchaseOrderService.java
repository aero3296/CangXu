package com.cangxu.purchase.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.cangxu.core.constant.CangXuConstants;
import com.cangxu.core.exception.CangXuErrorCode;
import com.cangxu.core.idempotency.DeadlockRetryHelper;
import com.cangxu.core.idempotency.IdempotencyHelper;
import com.cangxu.core.idempotency.OrderNoGenerator;
import com.cangxu.core.security.WarehouseScopeGuard;
import com.cangxu.inventory.domain.cmd.PurchaseReceiptStockCmd;
import com.cangxu.inventory.service.InventoryCommandService;
import com.cangxu.master.domain.CxSku;
import com.cangxu.master.domain.CxSupplier;
import com.cangxu.master.domain.CxWarehouse;
import com.cangxu.master.mapper.CxSkuMapper;
import com.cangxu.master.mapper.CxSupplierMapper;
import com.cangxu.master.mapper.CxWarehouseMapper;
import com.cangxu.purchase.domain.CxPurchaseItem;
import com.cangxu.purchase.domain.CxPurchaseOrder;
import com.cangxu.purchase.domain.CxPurchaseReceipt;
import com.cangxu.purchase.domain.CxPurchaseReceiptItem;
import com.cangxu.purchase.domain.bo.PurchaseOrderSaveBo;
import com.cangxu.purchase.domain.enums.PurchaseOrderStatus;
import com.cangxu.purchase.domain.vo.PurchaseOrderDetailVo;
import com.cangxu.purchase.domain.vo.PurchaseReceiptDetailVo;
import com.cangxu.purchase.mapper.CxPurchaseItemMapper;
import com.cangxu.purchase.mapper.CxPurchaseOrderMapper;
import com.cangxu.purchase.mapper.CxPurchaseReceiptItemMapper;
import com.cangxu.purchase.mapper.CxPurchaseReceiptMapper;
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
public class PurchaseOrderService {

    private static final String ACTION_RECEIVE = "PURCHASE_RECEIVE";

    private final CxPurchaseOrderMapper orderMapper;
    private final CxPurchaseItemMapper itemMapper;
    private final CxPurchaseReceiptMapper receiptMapper;
    private final CxPurchaseReceiptItemMapper receiptItemMapper;
    private final CxWarehouseMapper warehouseMapper;
    private final CxSupplierMapper supplierMapper;
    private final CxSkuMapper skuMapper;
    private final WarehouseScopeGuard warehouseScopeGuard;
    private final InventoryCommandService inventoryCommandService;
    private final IdempotencyHelper idempotencyHelper;
    private final DeadlockRetryHelper deadlockRetryHelper;
    private final TransactionTemplate transactionTemplate;

    public PageResult<PurchaseOrderDetailVo> queryOrderPage(Long warehouseId, String status, String orderNo, PageQuery pageQuery) {
        if (warehouseId != null) {
            warehouseScopeGuard.checkWarehouseAccess(warehouseId);
        }
        Set<Long> allowedWhIds = warehouseScopeGuard.getAuthorizedWarehouseIds();
        if (allowedWhIds != null && allowedWhIds.isEmpty()) {
            return PageResult.build(Collections.emptyList(), 0);
        }
        LambdaQueryWrapper<CxPurchaseOrder> qw = new LambdaQueryWrapper<CxPurchaseOrder>()
            .eq(warehouseId != null, CxPurchaseOrder::getWarehouseId, warehouseId)
            .in(warehouseId == null && allowedWhIds != null, CxPurchaseOrder::getWarehouseId, allowedWhIds)
            .eq(StringUtils.isNotBlank(status), CxPurchaseOrder::getStatus, status)
            .like(StringUtils.isNotBlank(orderNo), CxPurchaseOrder::getOrderNo, orderNo)
            .orderByDesc(CxPurchaseOrder::getId);

        Page<CxPurchaseOrder> page = orderMapper.selectPage(pageQuery.build(), qw);
        List<CxPurchaseOrder> records = page.getRecords();
        if (records.isEmpty()) {
            return PageResult.build(Collections.emptyList(), page.getTotal());
        }
        Set<Long> whIds = records.stream().map(CxPurchaseOrder::getWarehouseId).collect(Collectors.toSet());
        Map<Long, CxWarehouse> whMap = warehouseMapper.selectBatchIds(whIds).stream()
            .collect(Collectors.toMap(CxWarehouse::getId, Function.identity()));

        boolean hideCost = warehouseScopeGuard.isSalesCostHidden();
        List<PurchaseOrderDetailVo> vos = records.stream().map(o -> toOrderVo(o, whMap.get(o.getWarehouseId()), null, null, hideCost)).toList();
        return PageResult.build(vos, page.getTotal());
    }

    public PurchaseOrderDetailVo getOrderDetail(Long id) {
        CxPurchaseOrder order = orderMapper.selectById(id);
        if (order == null) {
            throw new ServiceException("采购订单不存在");
        }
        warehouseScopeGuard.checkWarehouseAccess(order.getWarehouseId());
        CxWarehouse wh = warehouseMapper.selectById(order.getWarehouseId());
        List<CxPurchaseItem> items = itemMapper.selectList(
            new LambdaQueryWrapper<CxPurchaseItem>().eq(CxPurchaseItem::getOrderId, id).orderByAsc(CxPurchaseItem::getLineNo)
        );
        CxPurchaseReceipt receipt = receiptMapper.selectOne(
            new LambdaQueryWrapper<CxPurchaseReceipt>().eq(CxPurchaseReceipt::getPurchaseOrderId, id)
        );
        PurchaseReceiptDetailVo receiptVo = receipt == null ? null : getReceiptDetail(receipt.getId());
        return toOrderVo(order, wh, items, receiptVo, warehouseScopeGuard.isSalesCostHidden());
    }

    public PageResult<PurchaseReceiptDetailVo> queryReceiptPage(Long warehouseId, String receiptNo, String purchaseOrderNo, PageQuery pageQuery) {
        if (warehouseId != null) {
            warehouseScopeGuard.checkWarehouseAccess(warehouseId);
        }
        Set<Long> allowedWhIds = warehouseScopeGuard.getAuthorizedWarehouseIds();
        if (allowedWhIds != null && allowedWhIds.isEmpty()) {
            return PageResult.build(Collections.emptyList(), 0);
        }
        LambdaQueryWrapper<CxPurchaseReceipt> qw = new LambdaQueryWrapper<CxPurchaseReceipt>()
            .eq(warehouseId != null, CxPurchaseReceipt::getWarehouseId, warehouseId)
            .in(warehouseId == null && allowedWhIds != null, CxPurchaseReceipt::getWarehouseId, allowedWhIds)
            .like(StringUtils.isNotBlank(receiptNo), CxPurchaseReceipt::getReceiptNo, receiptNo)
            .like(StringUtils.isNotBlank(purchaseOrderNo), CxPurchaseReceipt::getPurchaseOrderNo, purchaseOrderNo)
            .orderByDesc(CxPurchaseReceipt::getId);

        Page<CxPurchaseReceipt> page = receiptMapper.selectPage(pageQuery.build(), qw);
        List<CxPurchaseReceipt> records = page.getRecords();
        if (records.isEmpty()) {
            return PageResult.build(Collections.emptyList(), page.getTotal());
        }
        Set<Long> whIds = records.stream().map(CxPurchaseReceipt::getWarehouseId).collect(Collectors.toSet());
        Map<Long, CxWarehouse> whMap = warehouseMapper.selectBatchIds(whIds).stream()
            .collect(Collectors.toMap(CxWarehouse::getId, Function.identity()));
        Set<Long> supIds = records.stream().map(CxPurchaseReceipt::getSupplierId).collect(Collectors.toSet());
        Map<Long, CxSupplier> supMap = supplierMapper.selectBatchIds(supIds).stream()
            .collect(Collectors.toMap(CxSupplier::getId, Function.identity()));

        boolean hideCost = warehouseScopeGuard.isSalesCostHidden();
        List<PurchaseReceiptDetailVo> vos = records.stream()
            .map(r -> toReceiptVo(r, whMap.get(r.getWarehouseId()), supMap.get(r.getSupplierId()), null, hideCost))
            .toList();
        return PageResult.build(vos, page.getTotal());
    }

    public PurchaseReceiptDetailVo getReceiptDetail(Long id) {
        CxPurchaseReceipt receipt = receiptMapper.selectById(id);
        if (receipt == null) {
            throw new ServiceException("采购入库单不存在");
        }
        warehouseScopeGuard.checkWarehouseAccess(receipt.getWarehouseId());
        CxWarehouse wh = warehouseMapper.selectById(receipt.getWarehouseId());
        CxSupplier sup = supplierMapper.selectById(receipt.getSupplierId());
        List<CxPurchaseReceiptItem> items = receiptItemMapper.selectList(
            new LambdaQueryWrapper<CxPurchaseReceiptItem>().eq(CxPurchaseReceiptItem::getReceiptId, id).orderByAsc(CxPurchaseReceiptItem::getId)
        );
        return toReceiptVo(receipt, wh, sup, items, warehouseScopeGuard.isSalesCostHidden());
    }

    @Transactional(rollbackFor = Exception.class)
    public Long saveDraft(PurchaseOrderSaveBo bo) {
        warehouseScopeGuard.checkWarehouseAccess(bo.getWarehouseId());

        CxWarehouse wh = warehouseMapper.selectById(bo.getWarehouseId());
        if (wh == null || !CangXuConstants.STATUS_ENABLED.equals(wh.getStatus())) {
            throw new ServiceException("目标仓库不存在或已停用");
        }
        CxSupplier supplier = supplierMapper.selectById(bo.getSupplierId());
        if (supplier == null || !CangXuConstants.STATUS_ENABLED.equals(supplier.getStatus())) {
            throw new ServiceException("供应商不存在或已停用");
        }

        // 校验单据内 SKU 不重复且均存在启用
        Set<Long> seenSkuIds = new HashSet<>();
        for (PurchaseOrderSaveBo.ItemBo item : bo.getItems()) {
            if (!seenSkuIds.add(item.getSkuId())) {
                throw new ServiceException("同一采购订单中不能包含重复的 SKU");
            }
        }
        Map<Long, CxSku> skuMap = skuMapper.selectBatchIds(seenSkuIds).stream()
            .collect(Collectors.toMap(CxSku::getId, Function.identity()));
        if (skuMap.size() != seenSkuIds.size()) {
            throw new ServiceException("采购明细包含不存在的 SKU");
        }
        for (CxSku sku : skuMap.values()) {
            if (!CangXuConstants.STATUS_ENABLED.equals(sku.getStatus())) {
                throw new ServiceException("SKU 已停用，禁止下单：" + sku.getSkuCode());
            }
        }

        int totalQty = 0;
        BigDecimal totalAmount = BigDecimal.ZERO;
        List<CxPurchaseItem> newItems = new ArrayList<>();
        int lineNo = 1;
        for (PurchaseOrderSaveBo.ItemBo itemBo : bo.getItems()) {
            CxSku sku = skuMap.get(itemBo.getSkuId());
            BigDecimal price = itemBo.getUnitPrice().setScale(2, RoundingMode.HALF_UP);
            BigDecimal lineAmount = price.multiply(BigDecimal.valueOf(itemBo.getQty())).setScale(2, RoundingMode.HALF_UP);
            totalQty += itemBo.getQty();
            totalAmount = totalAmount.add(lineAmount);

            CxPurchaseItem item = new CxPurchaseItem();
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
        CxPurchaseOrder order;
        if (bo.getId() == null) {
            order = new CxPurchaseOrder();
            order.setOrderNo(OrderNoGenerator.next("PO"));
            order.setStatus(PurchaseOrderStatus.DRAFT.name());
            order.setCreateBy(opId);
            order.setCreateTime(now);
        } else {
            order = orderMapper.selectByIdForUpdate(bo.getId());
            if (order == null) {
                throw new ServiceException("采购订单不存在");
            }
            warehouseScopeGuard.checkWarehouseAccess(order.getWarehouseId());
            if (!PurchaseOrderStatus.DRAFT.name().equals(order.getStatus())) {
                throw CangXuErrorCode.INVALID_ORDER_STATUS.toException("仅草稿状态的采购订单允许编辑");
            }
            itemMapper.delete(new LambdaQueryWrapper<CxPurchaseItem>().eq(CxPurchaseItem::getOrderId, order.getId()));
        }

        order.setWarehouseId(wh.getId());
        order.setSupplierId(supplier.getId());
        order.setSupplierName(supplier.getName());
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
        for (CxPurchaseItem item : newItems) {
            item.setOrderId(order.getId());
            itemMapper.insert(item);
        }
        return order.getId();
    }

    @Transactional(rollbackFor = Exception.class)
    public void submit(Long id) {
        CxPurchaseOrder order = lockAndCheck(id, PurchaseOrderStatus.DRAFT);
        order.setStatus(PurchaseOrderStatus.PENDING_APPROVAL.name());
        order.setSubmitBy(LoginHelper.getUserId());
        order.setSubmitTime(LocalDateTime.now());
        order.setUpdateBy(LoginHelper.getUserId());
        order.setUpdateTime(LocalDateTime.now());
        orderMapper.updateById(order);
    }

    @Transactional(rollbackFor = Exception.class)
    public void approve(Long id) {
        CxPurchaseOrder order = lockAndCheck(id, PurchaseOrderStatus.PENDING_APPROVAL);
        order.setStatus(PurchaseOrderStatus.PENDING_RECEIPT.name());
        order.setApproveBy(LoginHelper.getUserId());
        order.setApproveTime(LocalDateTime.now());
        order.setUpdateBy(LoginHelper.getUserId());
        order.setUpdateTime(LocalDateTime.now());
        orderMapper.updateById(order);
    }

    @Transactional(rollbackFor = Exception.class)
    public void reject(Long id, String reason) {
        CxPurchaseOrder order = lockAndCheck(id, PurchaseOrderStatus.PENDING_APPROVAL);
        order.setStatus(PurchaseOrderStatus.DRAFT.name());
        order.setRejectReason(reason);
        order.setUpdateBy(LoginHelper.getUserId());
        order.setUpdateTime(LocalDateTime.now());
        orderMapper.updateById(order);
    }

    @Transactional(rollbackFor = Exception.class)
    public void cancel(Long id) {
        CxPurchaseOrder order = orderMapper.selectByIdForUpdate(id);
        if (order == null) {
            throw new ServiceException("采购订单不存在");
        }
        warehouseScopeGuard.checkWarehouseAccess(order.getWarehouseId());
        String status = order.getStatus();
        if (!PurchaseOrderStatus.DRAFT.name().equals(status)
            && !PurchaseOrderStatus.PENDING_APPROVAL.name().equals(status)
            && !PurchaseOrderStatus.PENDING_RECEIPT.name().equals(status)) {
            throw CangXuErrorCode.INVALID_ORDER_STATUS.toException("已完成或已取消的采购订单不可取消");
        }
        order.setStatus(PurchaseOrderStatus.CANCELLED.name());
        order.setCancelBy(LoginHelper.getUserId());
        order.setCancelTime(LocalDateTime.now());
        order.setUpdateBy(LoginHelper.getUserId());
        order.setUpdateTime(LocalDateTime.now());
        orderMapper.updateById(order);
    }

    /**
     * 整单确认收货（幂等 + 死锁有界重试 + 同事务入库增库存写流水）
     */
    public PurchaseReceiptDetailVo receive(Long orderId, String rawRequestKey) {
        String requestKey = idempotencyHelper.requireKey(rawRequestKey);
        String requestHash = idempotencyHelper.sha256(ACTION_RECEIVE + "|" + orderId);
        LoginUser loginUser = LoginHelper.getLoginUser();
        Long operatorId = loginUser.getUserId();
        String operatorName = StringUtils.blankToDefault(loginUser.getNickname(), loginUser.getUsername());

        boolean hideCost = warehouseScopeGuard.isSalesCostHidden();
        PurchaseReceiptDetailVo receiptVo = deadlockRetryHelper.executeWithRetry(() -> transactionTemplate.execute(status -> {
            // 先锁订单，再建立一致性读快照，确保等待中的重试能读到前一事务提交的幂等结果。
            CxPurchaseOrder order = orderMapper.selectByIdForUpdate(orderId);
            PurchaseReceiptDetailVo replayed = idempotencyHelper.checkAndReplay(
                operatorId, ACTION_RECEIVE, requestKey, requestHash, PurchaseReceiptDetailVo.class
            );
            if (replayed != null) {
                return replayed;
            }

            if (order == null) {
                throw new ServiceException("采购订单不存在");
            }
            warehouseScopeGuard.checkWarehouseAccess(order.getWarehouseId());
            if (!PurchaseOrderStatus.PENDING_RECEIPT.name().equals(order.getStatus())) {
                throw CangXuErrorCode.INVALID_ORDER_STATUS.toException("仅待入库状态的采购订单允许收货");
            }

            List<CxPurchaseItem> items = itemMapper.selectList(
                new LambdaQueryWrapper<CxPurchaseItem>().eq(CxPurchaseItem::getOrderId, orderId).orderByAsc(CxPurchaseItem::getLineNo)
            );
            if (items.isEmpty()) {
                throw new ServiceException("采购订单明细为空，无法收货");
            }

            LocalDateTime now = LocalDateTime.now();

            // 3. 创建采购入库单与明细（数据库 UNIQUE(purchase_order_id) 兜底防重）
            CxPurchaseReceipt receipt = new CxPurchaseReceipt();
            receipt.setReceiptNo(OrderNoGenerator.next("PR"));
            receipt.setPurchaseOrderId(order.getId());
            receipt.setPurchaseOrderNo(order.getOrderNo());
            receipt.setWarehouseId(order.getWarehouseId());
            receipt.setSupplierId(order.getSupplierId());
            receipt.setTotalQty(order.getTotalQty());
            receipt.setTotalAmount(order.getTotalAmount());
            receipt.setOperatorId(operatorId);
            receipt.setOperatorName(operatorName);
            receipt.setReceiveTime(now);
            receipt.setCreateTime(now);
            receiptMapper.insert(receipt);

            List<CxPurchaseReceiptItem> receiptItems = new ArrayList<>();
            List<PurchaseReceiptStockCmd.Item> stockCmdItems = new ArrayList<>();
            for (CxPurchaseItem poItem : items) {
                CxPurchaseReceiptItem ri = new CxPurchaseReceiptItem();
                ri.setReceiptId(receipt.getId());
                ri.setPurchaseItemId(poItem.getId());
                ri.setSkuId(poItem.getSkuId());
                ri.setSkuCode(poItem.getSkuCode());
                ri.setSkuName(poItem.getSkuName());
                ri.setQty(poItem.getQty());
                ri.setUnitPrice(poItem.getUnitPrice());
                ri.setLineAmount(poItem.getLineAmount());
                receiptItemMapper.insert(ri);
                receiptItems.add(ri);

                PurchaseReceiptStockCmd.Item cmdItem = new PurchaseReceiptStockCmd.Item();
                cmdItem.setPurchaseItemId(poItem.getId());
                cmdItem.setSkuId(poItem.getSkuId());
                cmdItem.setQty(poItem.getQty());
                stockCmdItems.add(cmdItem);
            }

            // 4. 同事务调用库存模块增库存与写流水
            PurchaseReceiptStockCmd cmd = new PurchaseReceiptStockCmd();
            cmd.setOrderId(order.getId());
            cmd.setOrderNo(order.getOrderNo());
            cmd.setReceiptNo(receipt.getReceiptNo());
            cmd.setWarehouseId(order.getWarehouseId());
            cmd.setOperatorId(operatorId);
            cmd.setOperatorName(operatorName);
            cmd.setRequestKey(requestKey);
            cmd.setOccurredAt(now);
            cmd.setItems(stockCmdItems);
            inventoryCommandService.applyPurchaseReceipt(cmd);

            // 5. 更新采购订单状态为已完成
            order.setStatus(PurchaseOrderStatus.COMPLETED.name());
            order.setReceiveBy(operatorId);
            order.setReceiveTime(now);
            order.setUpdateBy(operatorId);
            order.setUpdateTime(now);
            orderMapper.updateById(order);

            // 6. 同事务保存完整幂等成功记录，返回时再按当前调用方角色脱敏
            CxWarehouse wh = warehouseMapper.selectById(order.getWarehouseId());
            CxSupplier sup = supplierMapper.selectById(order.getSupplierId());
            PurchaseReceiptDetailVo result = toReceiptVo(receipt, wh, sup, receiptItems, false);
            idempotencyHelper.saveSuccess(
                operatorId, ACTION_RECEIVE, requestKey, requestHash,
                order.getWarehouseId(), "PURCHASE_RECEIPT", receipt.getId(), result
            );
            return result;
        }));
        return maskReceiptCost(receiptVo, hideCost);
    }

    private CxPurchaseOrder lockAndCheck(Long id, PurchaseOrderStatus expectedStatus) {
        CxPurchaseOrder order = orderMapper.selectByIdForUpdate(id);
        if (order == null) {
            throw new ServiceException("采购订单不存在");
        }
        warehouseScopeGuard.checkWarehouseAccess(order.getWarehouseId());
        if (!expectedStatus.name().equals(order.getStatus())) {
            throw CangXuErrorCode.INVALID_ORDER_STATUS.toException("当前状态 [" + order.getStatus() + "] 不允许执行该操作");
        }
        return order;
    }

    private PurchaseOrderDetailVo toOrderVo(CxPurchaseOrder o, CxWarehouse wh, List<CxPurchaseItem> items, PurchaseReceiptDetailVo receipt, boolean hideCost) {
        PurchaseOrderDetailVo vo = new PurchaseOrderDetailVo();
        vo.setId(o.getId());
        vo.setOrderNo(o.getOrderNo());
        vo.setWarehouseId(o.getWarehouseId());
        vo.setWarehouseName(wh == null ? null : wh.getName());
        vo.setSupplierId(o.getSupplierId());
        vo.setSupplierName(o.getSupplierName());
        vo.setStatus(o.getStatus());
        vo.setTotalQty(o.getTotalQty());
        vo.setTotalAmount(hideCost ? null : o.getTotalAmount());
        vo.setRemark(o.getRemark());
        vo.setRejectReason(o.getRejectReason());
        vo.setSubmitBy(o.getSubmitBy());
        vo.setSubmitTime(o.getSubmitTime());
        vo.setApproveBy(o.getApproveBy());
        vo.setApproveTime(o.getApproveTime());
        vo.setReceiveBy(o.getReceiveBy());
        vo.setReceiveTime(o.getReceiveTime());
        vo.setCancelBy(o.getCancelBy());
        vo.setCancelTime(o.getCancelTime());
        vo.setCreateBy(o.getCreateBy());
        vo.setCreateTime(o.getCreateTime());
        if (items != null && hideCost) {
            items.forEach(i -> {
                i.setUnitPrice(null);
                i.setLineAmount(null);
            });
        }
        vo.setItems(items);
        vo.setReceipt(maskReceiptCost(receipt, hideCost));
        return vo;
    }

    private PurchaseReceiptDetailVo toReceiptVo(CxPurchaseReceipt r, CxWarehouse wh, CxSupplier sup, List<CxPurchaseReceiptItem> items, boolean hideCost) {
        PurchaseReceiptDetailVo vo = new PurchaseReceiptDetailVo();
        vo.setId(r.getId());
        vo.setReceiptNo(r.getReceiptNo());
        vo.setPurchaseOrderId(r.getPurchaseOrderId());
        vo.setPurchaseOrderNo(r.getPurchaseOrderNo());
        vo.setWarehouseId(r.getWarehouseId());
        vo.setWarehouseName(wh == null ? null : wh.getName());
        vo.setSupplierId(r.getSupplierId());
        vo.setSupplierName(sup == null ? null : sup.getName());
        vo.setTotalQty(r.getTotalQty());
        vo.setTotalAmount(hideCost ? null : r.getTotalAmount());
        vo.setOperatorId(r.getOperatorId());
        vo.setOperatorName(r.getOperatorName());
        vo.setReceiveTime(r.getReceiveTime());
        if (items != null && hideCost) {
            items.forEach(i -> {
                i.setUnitPrice(null);
                i.setLineAmount(null);
            });
        }
        vo.setItems(items);
        return vo;
    }

    private PurchaseReceiptDetailVo maskReceiptCost(PurchaseReceiptDetailVo vo, boolean hideCost) {
        if (vo == null || !hideCost) {
            return vo;
        }
        vo.setTotalAmount(null);
        if (vo.getItems() != null) {
            vo.getItems().forEach(i -> {
                i.setUnitPrice(null);
                i.setLineAmount(null);
            });
        }
        return vo;
    }
}
