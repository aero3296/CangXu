package com.cangxu.inventory.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.cangxu.core.security.WarehouseScopeGuard;
import com.cangxu.inventory.domain.CxInventory;
import com.cangxu.inventory.domain.CxStockLedger;
import com.cangxu.inventory.domain.CxStockReservation;
import com.cangxu.inventory.domain.vo.InventoryStockVo;
import com.cangxu.inventory.domain.vo.StockAvailableSummaryVo;
import com.cangxu.inventory.domain.vo.StockLedgerVo;
import com.cangxu.inventory.domain.vo.StockReservationVo;
import com.cangxu.inventory.mapper.CxInventoryMapper;
import com.cangxu.inventory.mapper.CxStockLedgerMapper;
import com.cangxu.inventory.mapper.CxStockReservationMapper;
import com.cangxu.master.domain.CxProduct;
import com.cangxu.master.domain.CxSku;
import com.cangxu.master.domain.CxWarehouse;
import com.cangxu.master.mapper.CxProductMapper;
import com.cangxu.master.mapper.CxSkuMapper;
import com.cangxu.master.mapper.CxWarehouseMapper;
import lombok.RequiredArgsConstructor;
import org.dromara.common.core.domain.PageResult;
import org.dromara.common.core.utils.StringUtils;
import org.dromara.common.mybatis.core.page.PageQuery;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class InventoryQueryService {

    private final CxInventoryMapper inventoryMapper;
    private final CxStockLedgerMapper ledgerMapper;
    private final CxStockReservationMapper reservationMapper;
    private final CxWarehouseMapper warehouseMapper;
    private final CxSkuMapper skuMapper;
    private final CxProductMapper productMapper;
    private final WarehouseScopeGuard warehouseScopeGuard;

    public PageResult<InventoryStockVo> queryStocks(Long warehouseId, String keyword, Boolean lowStockOnly, PageQuery pageQuery) {
        if (warehouseId != null) {
            warehouseScopeGuard.checkWarehouseAccess(warehouseId);
        }
        Set<Long> allowedWhIds = warehouseScopeGuard.getAuthorizedWarehouseIds();
        if (allowedWhIds != null && allowedWhIds.isEmpty()) {
            return PageResult.build(Collections.emptyList(), 0);
        }
        String trimmedKeyword = StringUtils.isNotBlank(keyword) ? keyword.trim() : null;
        Page<InventoryStockVo> page = inventoryMapper.selectStockPage(
            pageQuery.build(), warehouseId, allowedWhIds, trimmedKeyword, Boolean.TRUE.equals(lowStockOnly)
        );
        return PageResult.build(page.getRecords(), page.getTotal());
    }

    public Map<String, StockAvailableSummaryVo> batchAvailable(Long warehouseId, Collection<Long> skuIds) {
        warehouseScopeGuard.checkWarehouseAccess(warehouseId);
        if (skuIds == null || skuIds.isEmpty()) {
            return Map.of();
        }
        List<Long> distinctIds = skuIds.stream().filter(Objects::nonNull).distinct().limit(200).toList();
        if (distinctIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, CxInventory> invBySku = inventoryMapper.selectList(
            new LambdaQueryWrapper<CxInventory>()
                .eq(CxInventory::getWarehouseId, warehouseId)
                .in(CxInventory::getSkuId, distinctIds)
        ).stream().collect(Collectors.toMap(CxInventory::getSkuId, Function.identity()));

        Map<String, StockAvailableSummaryVo> result = new LinkedHashMap<>();
        for (Long skuId : distinctIds) {
            CxInventory inv = invBySku.get(skuId);
            if (inv == null) {
                result.put(String.valueOf(skuId), new StockAvailableSummaryVo(skuId, 0, 0, 0));
            } else {
                int avail = inv.getOnHandQty() - inv.getReservedQty();
                result.put(String.valueOf(skuId), new StockAvailableSummaryVo(skuId, inv.getOnHandQty(), inv.getReservedQty(), avail));
            }
        }
        return result;
    }

    public List<InventoryStockVo> queryByProduct(Long productId) {
        Set<Long> allowedWhIds = warehouseScopeGuard.getAuthorizedWarehouseIds();
        if (allowedWhIds != null && allowedWhIds.isEmpty()) {
            return List.of();
        }
        List<Long> skuIds = skuMapper.selectList(
            new LambdaQueryWrapper<CxSku>().eq(CxSku::getProductId, productId)
        ).stream().map(CxSku::getId).toList();
        if (skuIds.isEmpty()) {
            return List.of();
        }
        List<CxInventory> list = inventoryMapper.selectList(
            new LambdaQueryWrapper<CxInventory>()
                .in(CxInventory::getSkuId, skuIds)
                .in(allowedWhIds != null, CxInventory::getWarehouseId, allowedWhIds)
                .orderByAsc(CxInventory::getWarehouseId, CxInventory::getSkuId)
        );
        return enrichStockVos(list);
    }

    public PageResult<StockLedgerVo> queryLedgers(Long warehouseId, String keyword, String actionType,
                                                  String sourceOrderNo, LocalDateTime startTime, LocalDateTime endTime,
                                                  PageQuery pageQuery) {
        if (warehouseId != null) {
            warehouseScopeGuard.checkWarehouseAccess(warehouseId);
        }
        Set<Long> allowedWhIds = warehouseScopeGuard.getAuthorizedWarehouseIds();
        if (allowedWhIds != null && allowedWhIds.isEmpty()) {
            return PageResult.build(Collections.emptyList(), 0);
        }

        List<Long> matchedSkuIds = null;
        if (StringUtils.isNotBlank(keyword)) {
            matchedSkuIds = skuMapper.selectList(
                new LambdaQueryWrapper<CxSku>()
                    .like(CxSku::getSkuCode, keyword)
                    .or().like(CxSku::getSkuName, keyword)
            ).stream().map(CxSku::getId).toList();
            if (matchedSkuIds.isEmpty()) {
                return PageResult.build(Collections.emptyList(), 0);
            }
        }

        LambdaQueryWrapper<CxStockLedger> qw = new LambdaQueryWrapper<CxStockLedger>()
            .eq(warehouseId != null, CxStockLedger::getWarehouseId, warehouseId)
            .in(warehouseId == null && allowedWhIds != null, CxStockLedger::getWarehouseId, allowedWhIds)
            .in(matchedSkuIds != null, CxStockLedger::getSkuId, matchedSkuIds)
            .eq(StringUtils.isNotBlank(actionType), CxStockLedger::getActionType, actionType)
            .like(StringUtils.isNotBlank(sourceOrderNo), CxStockLedger::getSourceOrderNo, sourceOrderNo)
            .ge(startTime != null, CxStockLedger::getOccurredAt, startTime)
            .le(endTime != null, CxStockLedger::getOccurredAt, endTime)
            .orderByDesc(CxStockLedger::getId);

        Page<CxStockLedger> page = ledgerMapper.selectPage(pageQuery.build(), qw);
        List<CxStockLedger> records = page.getRecords();
        if (records.isEmpty()) {
            return PageResult.build(Collections.emptyList(), page.getTotal());
        }

        Set<Long> whIds = records.stream().map(CxStockLedger::getWarehouseId).collect(Collectors.toSet());
        Set<Long> skuIds = records.stream().map(CxStockLedger::getSkuId).collect(Collectors.toSet());
        Map<Long, CxWarehouse> whMap = warehouseMapper.selectBatchIds(whIds).stream()
            .collect(Collectors.toMap(CxWarehouse::getId, Function.identity()));
        Map<Long, CxSku> skuMap = skuMapper.selectBatchIds(skuIds).stream()
            .collect(Collectors.toMap(CxSku::getId, Function.identity()));

        List<StockLedgerVo> vos = records.stream().map(l -> {
            StockLedgerVo vo = new StockLedgerVo();
            vo.setId(l.getId());
            vo.setInventoryId(l.getInventoryId());
            vo.setWarehouseId(l.getWarehouseId());
            CxWarehouse wh = whMap.get(l.getWarehouseId());
            vo.setWarehouseName(wh == null ? null : wh.getName());
            vo.setSkuId(l.getSkuId());
            CxSku sku = skuMap.get(l.getSkuId());
            if (sku != null) {
                vo.setSkuCode(sku.getSkuCode());
                vo.setSkuName(sku.getSkuName());
            }
            vo.setBalanceVersion(l.getBalanceVersion());
            vo.setActionType(l.getActionType());
            vo.setSourceOrderType(l.getSourceOrderType());
            vo.setSourceOrderId(l.getSourceOrderId());
            vo.setSourceOrderNo(l.getSourceOrderNo());
            vo.setSourceDocNo(l.getSourceDocNo());
            vo.setSourceLineId(l.getSourceLineId());
            vo.setOnHandBefore(l.getOnHandBefore());
            vo.setOnHandDelta(l.getOnHandDelta());
            vo.setOnHandAfter(l.getOnHandAfter());
            vo.setReservedBefore(l.getReservedBefore());
            vo.setReservedDelta(l.getReservedDelta());
            vo.setReservedAfter(l.getReservedAfter());
            vo.setOperatorId(l.getOperatorId());
            vo.setOperatorName(l.getOperatorName());
            vo.setRequestKey(l.getRequestKey());
            vo.setOccurredAt(l.getOccurredAt());
            return vo;
        }).toList();
        return PageResult.build(vos, page.getTotal());
    }

    public PageResult<StockReservationVo> queryReservations(Long warehouseId, Long skuId, String status, PageQuery pageQuery) {
        if (warehouseId != null) {
            warehouseScopeGuard.checkWarehouseAccess(warehouseId);
        }
        Set<Long> allowedWhIds = warehouseScopeGuard.getAuthorizedWarehouseIds();
        if (allowedWhIds != null && allowedWhIds.isEmpty()) {
            return PageResult.build(Collections.emptyList(), 0);
        }
        LambdaQueryWrapper<CxStockReservation> qw = new LambdaQueryWrapper<CxStockReservation>()
            .eq(warehouseId != null, CxStockReservation::getWarehouseId, warehouseId)
            .in(warehouseId == null && allowedWhIds != null, CxStockReservation::getWarehouseId, allowedWhIds)
            .eq(skuId != null, CxStockReservation::getSkuId, skuId)
            .eq(StringUtils.isNotBlank(status), CxStockReservation::getStatus, status)
            .orderByDesc(CxStockReservation::getId);

        Page<CxStockReservation> page = reservationMapper.selectPage(pageQuery.build(), qw);
        List<CxStockReservation> records = page.getRecords();
        if (records.isEmpty()) {
            return PageResult.build(Collections.emptyList(), page.getTotal());
        }
        Set<Long> whIds = records.stream().map(CxStockReservation::getWarehouseId).collect(Collectors.toSet());
        Set<Long> skuIds = records.stream().map(CxStockReservation::getSkuId).collect(Collectors.toSet());
        Map<Long, CxWarehouse> whMap = warehouseMapper.selectBatchIds(whIds).stream()
            .collect(Collectors.toMap(CxWarehouse::getId, Function.identity()));
        Map<Long, CxSku> skuMap = skuMapper.selectBatchIds(skuIds).stream()
            .collect(Collectors.toMap(CxSku::getId, Function.identity()));

        List<StockReservationVo> vos = records.stream().map(r -> {
            StockReservationVo vo = new StockReservationVo();
            vo.setId(r.getId());
            vo.setInventoryId(r.getInventoryId());
            vo.setWarehouseId(r.getWarehouseId());
            CxWarehouse wh = whMap.get(r.getWarehouseId());
            vo.setWarehouseName(wh == null ? null : wh.getName());
            vo.setSkuId(r.getSkuId());
            CxSku sku = skuMap.get(r.getSkuId());
            if (sku != null) {
                vo.setSkuCode(sku.getSkuCode());
                vo.setSkuName(sku.getSkuName());
            }
            vo.setSalesOrderId(r.getSalesOrderId());
            vo.setSalesItemId(r.getSalesItemId());
            vo.setReservedQty(r.getReservedQty());
            vo.setStatus(r.getStatus());
            vo.setCreateTime(r.getCreateTime());
            vo.setUpdateTime(r.getUpdateTime());
            return vo;
        }).toList();
        return PageResult.build(vos, page.getTotal());
    }

    private List<InventoryStockVo> enrichStockVos(List<CxInventory> records) {
        if (records.isEmpty()) {
            return List.of();
        }
        Set<Long> whIds = records.stream().map(CxInventory::getWarehouseId).collect(Collectors.toSet());
        Set<Long> skuIds = records.stream().map(CxInventory::getSkuId).collect(Collectors.toSet());
        Map<Long, CxWarehouse> whMap = warehouseMapper.selectBatchIds(whIds).stream()
            .collect(Collectors.toMap(CxWarehouse::getId, Function.identity()));
        Map<Long, CxSku> skuMap = skuMapper.selectBatchIds(skuIds).stream()
            .collect(Collectors.toMap(CxSku::getId, Function.identity()));
        Set<Long> prodIds = skuMap.values().stream().map(CxSku::getProductId).collect(Collectors.toSet());
        Map<Long, CxProduct> prodMap = prodIds.isEmpty() ? Map.of() : productMapper.selectBatchIds(prodIds).stream()
            .collect(Collectors.toMap(CxProduct::getId, Function.identity()));

        return records.stream().map(inv -> {
            InventoryStockVo vo = new InventoryStockVo();
            vo.setId(inv.getId());
            vo.setWarehouseId(inv.getWarehouseId());
            CxWarehouse wh = whMap.get(inv.getWarehouseId());
            if (wh != null) {
                vo.setWarehouseCode(wh.getCode());
                vo.setWarehouseName(wh.getName());
            }
            vo.setSkuId(inv.getSkuId());
            CxSku sku = skuMap.get(inv.getSkuId());
            int safety = 0;
            if (sku != null) {
                vo.setProductId(sku.getProductId());
                CxProduct p = prodMap.get(sku.getProductId());
                vo.setProductName(p == null ? null : p.getName());
                vo.setSkuCode(sku.getSkuCode());
                vo.setSkuName(sku.getSkuName());
                vo.setSpecText(sku.getSpecText());
                safety = sku.getSafetyStock() == null ? 0 : sku.getSafetyStock();
            }
            int available = inv.getOnHandQty() - inv.getReservedQty();
            vo.setOnHandQty(inv.getOnHandQty());
            vo.setReservedQty(inv.getReservedQty());
            vo.setAvailableQty(available);
            vo.setSafetyStock(safety);
            vo.setLowStock(available < safety);
            vo.setBalanceVersion(inv.getBalanceVersion());
            vo.setUpdateTime(inv.getUpdateTime());
            return vo;
        }).toList();
    }
}
