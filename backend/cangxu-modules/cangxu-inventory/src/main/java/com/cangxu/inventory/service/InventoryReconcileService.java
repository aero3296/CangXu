package com.cangxu.inventory.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cangxu.core.security.WarehouseScopeGuard;
import com.cangxu.inventory.domain.CxInventory;
import com.cangxu.inventory.domain.CxStockLedger;
import com.cangxu.inventory.domain.CxStockReservation;
import com.cangxu.inventory.domain.vo.ReconcileDiscrepancyVo;
import com.cangxu.inventory.domain.vo.ReconcileReportVo;
import com.cangxu.inventory.mapper.CxInventoryMapper;
import com.cangxu.inventory.mapper.CxStockLedgerMapper;
import com.cangxu.inventory.mapper.CxStockReservationMapper;
import com.cangxu.master.domain.CxSku;
import com.cangxu.master.domain.CxWarehouse;
import com.cangxu.master.mapper.CxSkuMapper;
import com.cangxu.master.mapper.CxWarehouseMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 只读独立库存对账服务：REPEATABLE_READ 一致快照下按库存 ID 分批读取（每批 500 行），
 * 批量拉取关联 SKU、有效预占与按版本排序的流水，仅输出定位信息，绝不自动改库。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class InventoryReconcileService {

    private static final int BATCH_SIZE = 500;

    private final CxInventoryMapper inventoryMapper;
    private final CxStockReservationMapper reservationMapper;
    private final CxStockLedgerMapper ledgerMapper;
    private final CxWarehouseMapper warehouseMapper;
    private final CxSkuMapper skuMapper;
    private final WarehouseScopeGuard warehouseScopeGuard;

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public ReconcileReportVo reconcile(Long warehouseId) {
        if (warehouseId != null) {
            warehouseScopeGuard.checkWarehouseAccess(warehouseId);
        }
        Set<Long> allowedWhIds = warehouseScopeGuard.getAuthorizedWarehouseIds();

        ReconcileReportVo report = new ReconcileReportVo();
        report.setCheckedAt(LocalDateTime.now());
        if (allowedWhIds != null && allowedWhIds.isEmpty()) {
            report.setWarehouseScope("无授权仓库");
            report.setDiscrepancies(List.of());
            report.setBalanced(true);
            report.setQueryCount(0);
            return report;
        }

        int queryCount = 0;

        // 1. 仓库元数据（少量记录一次性加载）
        LambdaQueryWrapper<CxWarehouse> whQw = new LambdaQueryWrapper<CxWarehouse>()
            .eq(warehouseId != null, CxWarehouse::getId, warehouseId)
            .in(warehouseId == null && allowedWhIds != null, CxWarehouse::getId, allowedWhIds);
        Map<Long, CxWarehouse> whMap = warehouseMapper.selectList(whQw).stream()
            .collect(Collectors.toMap(CxWarehouse::getId, Function.identity()));
        queryCount++;

        if (warehouseId != null) {
            CxWarehouse wh = whMap.get(warehouseId);
            report.setWarehouseScope(wh != null ? wh.getName() : String.valueOf(warehouseId));
        } else if (allowedWhIds == null) {
            report.setWarehouseScope("全部仓库");
        } else {
            report.setWarehouseScope("已授权仓库（" + allowedWhIds.size() + " 个）");
        }

        List<ReconcileDiscrepancyVo> discrepancies = new ArrayList<>();
        int totalInventoryRows = 0;
        long sumOnHand = 0;
        long sumReserved = 0;
        long lastInvId = 0L;

        // 2. 按 inventory.id 游标分批读取（每次 500 行），避免全表拉入内存及 N+1 逐行查流水
        while (true) {
            List<CxInventory> batch = inventoryMapper.selectList(
                new LambdaQueryWrapper<CxInventory>()
                    .eq(warehouseId != null, CxInventory::getWarehouseId, warehouseId)
                    .in(warehouseId == null && allowedWhIds != null, CxInventory::getWarehouseId, allowedWhIds)
                    .gt(CxInventory::getId, lastInvId)
                    .orderByAsc(CxInventory::getId)
                    .last("LIMIT " + BATCH_SIZE)
            );
            queryCount++;
            if (batch.isEmpty()) {
                break;
            }
            lastInvId = batch.get(batch.size() - 1).getId();
            totalInventoryRows += batch.size();

            List<Long> invIds = batch.stream().map(CxInventory::getId).toList();
            Set<Long> skuIds = batch.stream().map(CxInventory::getSkuId).collect(Collectors.toSet());

            Map<Long, CxSku> skuMap = skuIds.isEmpty() ? Map.of() : skuMapper.selectBatchIds(skuIds).stream()
                .collect(Collectors.toMap(CxSku::getId, Function.identity()));
            queryCount++;

            Map<Long, Integer> activeResSumByInvId = reservationMapper.selectList(
                    new LambdaQueryWrapper<CxStockReservation>()
                        .eq(CxStockReservation::getStatus, "ACTIVE")
                        .in(CxStockReservation::getInventoryId, invIds)
                ).stream()
                .collect(Collectors.groupingBy(CxStockReservation::getInventoryId,
                    Collectors.summingInt(CxStockReservation::getReservedQty)));
            queryCount++;

            Map<Long, List<CxStockLedger>> ledgersByInvId = ledgerMapper.selectList(
                    new LambdaQueryWrapper<CxStockLedger>()
                        .in(CxStockLedger::getInventoryId, invIds)
                        .orderByAsc(CxStockLedger::getInventoryId, CxStockLedger::getBalanceVersion)
                ).stream()
                .collect(Collectors.groupingBy(CxStockLedger::getInventoryId));
            queryCount++;

            for (CxInventory inv : batch) {
                sumOnHand += inv.getOnHandQty();
                sumReserved += inv.getReservedQty();
                boolean rowHasIssue = false;

                if (inv.getOnHandQty() < 0 || inv.getReservedQty() < 0 || inv.getOnHandQty() < inv.getReservedQty()) {
                    rowHasIssue = true;
                    discrepancies.add(buildIssue(inv, whMap, skuMap, "NEGATIVE_OR_OVER_RESERVED",
                        "onHand>=reserved>=0",
                        "onHand=" + inv.getOnHandQty() + ", reserved=" + inv.getReservedQty(),
                        "库存余额违反非负或超占约束"));
                }

                int activeSum = activeResSumByInvId.getOrDefault(inv.getId(), 0);
                if (activeSum != inv.getReservedQty()) {
                    rowHasIssue = true;
                    discrepancies.add(buildIssue(inv, whMap, skuMap, "RESERVATION_SUM_MISMATCH",
                        String.valueOf(activeSum),
                        String.valueOf(inv.getReservedQty()),
                        "有效预占明细汇总与库存表 reserved_qty 不一致"));
                }

                List<CxStockLedger> ledgers = ledgersByInvId.getOrDefault(inv.getId(), List.of());
                long expectedVer = 1L;
                int curOnHand = 0;
                int curReserved = 0;
                for (CxStockLedger l : ledgers) {
                    if (!Objects.equals(l.getBalanceVersion(), expectedVer)) {
                        rowHasIssue = true;
                        discrepancies.add(buildIssue(inv, whMap, skuMap, "LEDGER_VERSION_GAP",
                            "version=" + expectedVer,
                            "version=" + l.getBalanceVersion(),
                            "流水版本号不连续或缺失"));
                        break;
                    }
                    if (!Objects.equals(l.getOnHandBefore(), curOnHand)
                        || !Objects.equals(l.getReservedBefore(), curReserved)
                        || !Objects.equals(l.getOnHandAfter(), l.getOnHandBefore() + l.getOnHandDelta())
                        || !Objects.equals(l.getReservedAfter(), l.getReservedBefore() + l.getReservedDelta())) {
                        rowHasIssue = true;
                        discrepancies.add(buildIssue(inv, whMap, skuMap, "LEDGER_CONTINUITY_BROKEN",
                            String.format("before=(%d,%d)", curOnHand, curReserved),
                            String.format("before=(%d,%d), after=(%d,%d)", l.getOnHandBefore(), l.getReservedBefore(), l.getOnHandAfter(), l.getReservedAfter()),
                            "流水前后余额断链（version=" + l.getBalanceVersion() + ", order=" + l.getSourceOrderNo() + "）"));
                        break;
                    }
                    curOnHand = l.getOnHandAfter();
                    curReserved = l.getReservedAfter();
                    expectedVer++;
                }

                if (!rowHasIssue && (!Objects.equals((long) ledgers.size(), inv.getBalanceVersion())
                    || curOnHand != inv.getOnHandQty()
                    || curReserved != inv.getReservedQty())) {
                    rowHasIssue = true;
                    discrepancies.add(buildIssue(inv, whMap, skuMap, "LEDGER_REPLAY_MISMATCH",
                        String.format("onHand=%d, reserved=%d, version=%d", curOnHand, curReserved, ledgers.size()),
                        String.format("onHand=%d, reserved=%d, version=%d", inv.getOnHandQty(), inv.getReservedQty(), inv.getBalanceVersion()),
                        "流水重放终值与当前实时库存余额不一致"));
                }
            }
        }

        // 3. 单条 LEFT JOIN 查询孤立 ACTIVE 预占明细
        List<CxStockReservation> orphans = reservationMapper.selectOrphanActiveReservations(warehouseId, allowedWhIds);
        queryCount++;
        for (CxStockReservation res : orphans) {
            ReconcileDiscrepancyVo vo = new ReconcileDiscrepancyVo();
            vo.setInventoryId(res.getInventoryId());
            vo.setWarehouseId(res.getWarehouseId());
            CxWarehouse wh = whMap.get(res.getWarehouseId());
            if (wh != null) {
                vo.setWarehouseName(wh.getName());
            }
            vo.setSkuId(res.getSkuId());
            vo.setIssueType("ORPHAN_RESERVATION");
            vo.setExpectedValue("存在对应库存余额行");
            vo.setActualValue("inventoryId=" + res.getInventoryId() + " 缺失");
            vo.setDetail("存在孤立的有效预占明细（salesOrderId=" + res.getSalesOrderId() + "）");
            discrepancies.add(vo);
        }

        long badInvCount = discrepancies.stream().map(ReconcileDiscrepancyVo::getInventoryId).filter(Objects::nonNull).distinct().count();
        report.setTotalInventoryRows(totalInventoryRows);
        report.setDiscrepancyRows((int) badInvCount);
        report.setMatchedRows(Math.max(0, totalInventoryRows - (int) badInvCount));
        report.setBalanced(discrepancies.isEmpty());
        report.setTotalOnHandQty(sumOnHand);
        report.setTotalReservedQty(sumReserved);
        report.setQueryCount(queryCount);
        report.setDiscrepancies(discrepancies);
        log.info("库存独立只读对账完成: scope={}, rows={}, balanced={}, queries={}", report.getWarehouseScope(), totalInventoryRows, report.isBalanced(), queryCount);
        return report;
    }

    private ReconcileDiscrepancyVo buildIssue(CxInventory inv, Map<Long, CxWarehouse> whMap,
                                              Map<Long, CxSku> skuMap, String issueType,
                                              String expected, String actual, String detail) {
        ReconcileDiscrepancyVo vo = new ReconcileDiscrepancyVo();
        vo.setInventoryId(inv.getId());
        vo.setWarehouseId(inv.getWarehouseId());
        CxWarehouse wh = whMap.get(inv.getWarehouseId());
        vo.setWarehouseName(wh != null ? wh.getName() : String.valueOf(inv.getWarehouseId()));
        vo.setSkuId(inv.getSkuId());
        CxSku sku = skuMap.get(inv.getSkuId());
        if (sku != null) {
            vo.setSkuCode(sku.getSkuCode());
            vo.setSkuName(sku.getSkuName());
        }
        vo.setIssueType(issueType);
        vo.setExpectedValue(expected);
        vo.setActualValue(actual);
        vo.setDetail(detail);
        return vo;
    }
}
