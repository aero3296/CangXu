package com.cangxu.inventory.service;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.cangxu.core.exception.CangXuErrorCode;
import com.cangxu.inventory.domain.CxInventory;
import com.cangxu.inventory.domain.CxStockLedger;
import com.cangxu.inventory.domain.CxStockReservation;
import com.cangxu.inventory.domain.cmd.PurchaseReceiptStockCmd;
import com.cangxu.inventory.domain.cmd.SalesStockCmd;
import com.cangxu.inventory.mapper.CxInventoryMapper;
import com.cangxu.inventory.mapper.CxStockLedgerMapper;
import com.cangxu.inventory.mapper.CxStockReservationMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 唯一库存余额与流水写入服务。
 * 必须在调用方的同一数据库事务内执行（Propagation.MANDATORY），并按固定顺序锁定余额行。
 */
@Service
@RequiredArgsConstructor
public class InventoryCommandService {

    private final CxInventoryMapper inventoryMapper;
    private final CxStockLedgerMapper ledgerMapper;
    private final CxStockReservationMapper reservationMapper;

    @Transactional(propagation = Propagation.MANDATORY, rollbackFor = Exception.class)
    public void applyPurchaseReceipt(PurchaseReceiptStockCmd cmd) {
        List<PurchaseReceiptStockCmd.Item> sorted = cmd.getItems().stream()
            .sorted(Comparator.comparing(PurchaseReceiptStockCmd.Item::getSkuId))
            .toList();

        LocalDateTime occurredAt = cmd.getOccurredAt() != null ? cmd.getOccurredAt() : LocalDateTime.now();

        for (PurchaseReceiptStockCmd.Item item : sorted) {
            if (item.getQty() == null || item.getQty() <= 0) {
                throw new IllegalArgumentException("入库数量必须为正整数");
            }
            // 先确保行存在（防止并发首次入库主键冲突及 InnoDB 间隙锁死锁），再锁定余额行
            inventoryMapper.insertIgnoreZero(IdWorker.getId(), cmd.getWarehouseId(), item.getSkuId());
            CxInventory inv = inventoryMapper.selectForUpdate(cmd.getWarehouseId(), item.getSkuId());
            if (inv == null) {
                throw CangXuErrorCode.CONCURRENT_CONFLICT.toException("无法锁定库存记录");
            }

            int onHandBefore = inv.getOnHandQty();
            int reservedBefore = inv.getReservedQty();
            int qty = item.getQty();
            int onHandAfter = onHandBefore + qty;
            long nextVersion = inv.getBalanceVersion() + 1;

            int updated = inventoryMapper.increaseOnHand(inv.getId(), qty, inv.getBalanceVersion());
            if (updated != 1) {
                throw CangXuErrorCode.CONCURRENT_CONFLICT.toException("库存版本并发冲突");
            }

            CxStockLedger ledger = new CxStockLedger();
            ledger.setInventoryId(inv.getId());
            ledger.setWarehouseId(cmd.getWarehouseId());
            ledger.setSkuId(item.getSkuId());
            ledger.setBalanceVersion(nextVersion);
            ledger.setActionType("PURCHASE_IN");
            ledger.setSourceOrderType("PURCHASE_ORDER");
            ledger.setSourceOrderId(cmd.getOrderId());
            ledger.setSourceOrderNo(cmd.getOrderNo());
            ledger.setSourceDocNo(cmd.getReceiptNo());
            ledger.setSourceLineId(item.getPurchaseItemId());
            ledger.setOnHandBefore(onHandBefore);
            ledger.setOnHandDelta(qty);
            ledger.setOnHandAfter(onHandAfter);
            ledger.setReservedBefore(reservedBefore);
            ledger.setReservedDelta(0);
            ledger.setReservedAfter(reservedBefore);
            ledger.setOperatorId(cmd.getOperatorId());
            ledger.setOperatorName(cmd.getOperatorName());
            ledger.setRequestKey(cmd.getRequestKey());
            ledger.setOccurredAt(occurredAt);
            ledgerMapper.insert(ledger);
        }
    }

    @Transactional(propagation = Propagation.MANDATORY, rollbackFor = Exception.class)
    public void reserveForSalesOrder(SalesStockCmd cmd) {
        List<SalesStockCmd.Item> sorted = cmd.getItems().stream()
            .sorted(Comparator.comparing(SalesStockCmd.Item::getSkuId))
            .toList();
        LocalDateTime occurredAt = cmd.getOccurredAt() != null ? cmd.getOccurredAt() : LocalDateTime.now();

        Map<Long, CxInventory> lockedMap = new HashMap<>();
        List<String> shortages = new ArrayList<>();
        for (SalesStockCmd.Item item : sorted) {
            CxInventory inv = inventoryMapper.selectForUpdate(cmd.getWarehouseId(), item.getSkuId());
            int available = inv == null ? 0 : (inv.getOnHandQty() - inv.getReservedQty());
            if (available < item.getQty()) {
                int shortQty = item.getQty() - available;
                shortages.add(String.format("%s（需求 %d，可用 %d，缺 %d）", item.getSkuCode(), item.getQty(), available, shortQty));
            } else {
                lockedMap.put(item.getSkuId(), inv);
            }
        }
        if (!shortages.isEmpty()) {
            throw CangXuErrorCode.INSUFFICIENT_STOCK.toException("可用库存不足：" + String.join("；", shortages));
        }

        for (SalesStockCmd.Item item : sorted) {
            CxInventory inv = lockedMap.get(item.getSkuId());
            int qty = item.getQty();
            int onHandBefore = inv.getOnHandQty();
            int reservedBefore = inv.getReservedQty();
            long nextVersion = inv.getBalanceVersion() + 1;

            int updated = inventoryMapper.reserveStock(inv.getId(), qty, inv.getBalanceVersion());
            if (updated != 1) {
                throw CangXuErrorCode.INSUFFICIENT_STOCK.toException("库存并发变动导致可用库存不足，请重试");
            }

            CxStockReservation res = new CxStockReservation();
            res.setInventoryId(inv.getId());
            res.setWarehouseId(cmd.getWarehouseId());
            res.setSkuId(item.getSkuId());
            res.setSalesOrderId(cmd.getOrderId());
            res.setSalesItemId(item.getSalesItemId());
            res.setReservedQty(qty);
            res.setStatus("ACTIVE");
            res.setCreateTime(occurredAt);
            res.setUpdateTime(occurredAt);
            reservationMapper.insert(res);

            insertSalesLedger(inv.getId(), cmd, item, nextVersion, "SALES_RESERVE",
                onHandBefore, 0, onHandBefore,
                reservedBefore, qty, reservedBefore + qty, occurredAt);
        }
    }

    @Transactional(propagation = Propagation.MANDATORY, rollbackFor = Exception.class)
    public void releaseSalesReservation(SalesStockCmd cmd) {
        List<SalesStockCmd.Item> sorted = cmd.getItems().stream()
            .sorted(Comparator.comparing(SalesStockCmd.Item::getSkuId))
            .toList();
        LocalDateTime occurredAt = cmd.getOccurredAt() != null ? cmd.getOccurredAt() : LocalDateTime.now();

        for (SalesStockCmd.Item item : sorted) {
            CxStockReservation res = reservationMapper.selectBySalesItemForUpdate(item.getSalesItemId());
            if (res == null || !"ACTIVE".equals(res.getStatus())) {
                throw CangXuErrorCode.INVALID_ORDER_STATUS.toException("预占记录不存在或已结束");
            }
            if (reservationMapper.updateStatusIfActive(res.getId(), "RELEASED") != 1) {
                throw CangXuErrorCode.CONCURRENT_CONFLICT.toException("预占状态并发冲突");
            }

            CxInventory inv = inventoryMapper.selectForUpdate(cmd.getWarehouseId(), item.getSkuId());
            if (inv == null) {
                throw CangXuErrorCode.CONCURRENT_CONFLICT.toException("库存记录不存在");
            }
            int qty = item.getQty();
            int onHandBefore = inv.getOnHandQty();
            int reservedBefore = inv.getReservedQty();
            long nextVersion = inv.getBalanceVersion() + 1;

            if (inventoryMapper.releaseReservedStock(inv.getId(), qty, inv.getBalanceVersion()) != 1) {
                throw CangXuErrorCode.CONCURRENT_CONFLICT.toException("释放预占时库存版本或数量异常");
            }

            insertSalesLedger(inv.getId(), cmd, item, nextVersion, "SALES_RELEASE",
                onHandBefore, 0, onHandBefore,
                reservedBefore, -qty, reservedBefore - qty, occurredAt);
        }
    }

    @Transactional(propagation = Propagation.MANDATORY, rollbackFor = Exception.class)
    public void deliverForSalesOrder(SalesStockCmd cmd) {
        List<SalesStockCmd.Item> sorted = cmd.getItems().stream()
            .sorted(Comparator.comparing(SalesStockCmd.Item::getSkuId))
            .toList();
        LocalDateTime occurredAt = cmd.getOccurredAt() != null ? cmd.getOccurredAt() : LocalDateTime.now();

        for (SalesStockCmd.Item item : sorted) {
            CxStockReservation res = reservationMapper.selectBySalesItemForUpdate(item.getSalesItemId());
            if (res == null || !"ACTIVE".equals(res.getStatus())) {
                throw CangXuErrorCode.INVALID_ORDER_STATUS.toException("预占记录不存在或已非有效状态，无法出库");
            }
            if (reservationMapper.updateStatusIfActive(res.getId(), "CONSUMED") != 1) {
                throw CangXuErrorCode.CONCURRENT_CONFLICT.toException("预占状态并发冲突");
            }

            CxInventory inv = inventoryMapper.selectForUpdate(cmd.getWarehouseId(), item.getSkuId());
            if (inv == null) {
                throw CangXuErrorCode.CONCURRENT_CONFLICT.toException("库存记录不存在");
            }
            int qty = item.getQty();
            int onHandBefore = inv.getOnHandQty();
            int reservedBefore = inv.getReservedQty();
            long nextVersion = inv.getBalanceVersion() + 1;

            if (inventoryMapper.deductReservedAndOnHand(inv.getId(), qty, inv.getBalanceVersion()) != 1) {
                throw CangXuErrorCode.CONCURRENT_CONFLICT.toException("扣减库存与预占失败");
            }

            insertSalesLedger(inv.getId(), cmd, item, nextVersion, "SALES_OUT",
                onHandBefore, -qty, onHandBefore - qty,
                reservedBefore, -qty, reservedBefore - qty, occurredAt);
        }
    }

    private void insertSalesLedger(Long inventoryId, SalesStockCmd cmd, SalesStockCmd.Item item,
                                   long balanceVersion, String actionType,
                                   int onHandBefore, int onHandDelta, int onHandAfter,
                                   int reservedBefore, int reservedDelta, int reservedAfter,
                                   LocalDateTime occurredAt) {
        CxStockLedger ledger = new CxStockLedger();
        ledger.setInventoryId(inventoryId);
        ledger.setWarehouseId(cmd.getWarehouseId());
        ledger.setSkuId(item.getSkuId());
        ledger.setBalanceVersion(balanceVersion);
        ledger.setActionType(actionType);
        ledger.setSourceOrderType("SALES_ORDER");
        ledger.setSourceOrderId(cmd.getOrderId());
        ledger.setSourceOrderNo(cmd.getOrderNo());
        ledger.setSourceDocNo(cmd.getDeliveryNo());
        ledger.setSourceLineId(item.getSalesItemId());
        ledger.setOnHandBefore(onHandBefore);
        ledger.setOnHandDelta(onHandDelta);
        ledger.setOnHandAfter(onHandAfter);
        ledger.setReservedBefore(reservedBefore);
        ledger.setReservedDelta(reservedDelta);
        ledger.setReservedAfter(reservedAfter);
        ledger.setOperatorId(cmd.getOperatorId());
        ledger.setOperatorName(cmd.getOperatorName());
        ledger.setRequestKey(cmd.getRequestKey());
        ledger.setOccurredAt(occurredAt);
        ledgerMapper.insert(ledger);
    }
}
