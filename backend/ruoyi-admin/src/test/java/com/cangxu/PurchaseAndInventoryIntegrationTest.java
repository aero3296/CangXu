package com.cangxu;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cangxu.core.exception.CangXuErrorCode;
import com.cangxu.inventory.domain.CxInventory;
import com.cangxu.inventory.domain.CxStockLedger;
import com.cangxu.inventory.service.InventoryQueryService;
import com.cangxu.purchase.domain.bo.PurchaseOrderSaveBo;
import com.cangxu.purchase.domain.vo.PurchaseReceiptDetailVo;
import com.cangxu.purchase.service.PurchaseOrderService;
import org.dromara.common.core.exception.ServiceException;
import org.dromara.common.mybatis.core.page.PageQuery;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.*;

public class PurchaseAndInventoryIntegrationTest extends CangXuIntegrationTestSupport {

    @Autowired
    private PurchaseOrderService purchaseOrderService;
    @Autowired
    private InventoryQueryService inventoryQueryService;

    private Long createApprovedOrder(Long warehouseId, Long skuId, int qty, BigDecimal price) {
        PurchaseOrderSaveBo bo = new PurchaseOrderSaveBo();
        bo.setWarehouseId(warehouseId);
        bo.setSupplierId(SUP_01);
        PurchaseOrderSaveBo.ItemBo item = new PurchaseOrderSaveBo.ItemBo();
        item.setSkuId(skuId);
        item.setQty(qty);
        item.setUnitPrice(price);
        bo.setItems(List.of(item));

        Long orderId = purchaseOrderService.saveDraft(bo);
        purchaseOrderService.submit(orderId);
        purchaseOrderService.approve(orderId);
        return orderId;
    }

    @Test
    void testFullPurchaseFlowAndConcurrentIdempotency() throws Exception {
        String adminToken = loginAsUser("admin");

        Long orderId = createApprovedOrder(WH_HD, SKU_KB_RED, 100, new BigDecimal("299.00"));
        Assertions.assertNull(inventoryMapper.selectOne(
            new LambdaQueryWrapper<CxInventory>().eq(CxInventory::getWarehouseId, WH_HD).eq(CxInventory::getSkuId, SKU_KB_RED)
        ));

        String sameKey = "idem-po-" + UUID.randomUUID();
        int threads = 100;
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newVirtualThreadPerTaskExecutor();
        List<Future<PurchaseReceiptDetailVo>> futures = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            futures.add(pool.submit(() -> {
                try {
                    bindMockWebContext(adminToken);
                    ready.countDown();
                    start.await();
                    return purchaseOrderService.receive(orderId, sameKey);
                } finally {
                    resetAuthContext();
                }
            }));
        }
        ready.await();
        start.countDown();

        List<String> receiptNos = Collections.synchronizedList(new ArrayList<>());
        for (Future<PurchaseReceiptDetailVo> f : futures) {
            receiptNos.add(f.get(30, TimeUnit.SECONDS).getReceiptNo());
        }
        pool.shutdown();

        Assertions.assertEquals(1, receiptNos.stream().distinct().count(), "并发同键应只生成同一张入库单");

        ServiceException dupEx = Assertions.assertThrows(ServiceException.class,
            () -> purchaseOrderService.receive(orderId, "new-key-" + UUID.randomUUID()));
        Assertions.assertEquals(CangXuErrorCode.INVALID_ORDER_STATUS.getCode(), dupEx.getCode());

        Long otherOrderId = createApprovedOrder(WH_HD, SKU_KB_RED, 10, new BigDecimal("299.00"));
        ServiceException hashEx = Assertions.assertThrows(ServiceException.class,
            () -> purchaseOrderService.receive(otherOrderId, sameKey));
        Assertions.assertEquals(CangXuErrorCode.IDEMPOTENCY_CONFLICT.getCode(), hashEx.getCode());

        CxInventory inv = inventoryMapper.selectOne(
            new LambdaQueryWrapper<CxInventory>().eq(CxInventory::getWarehouseId, WH_HD).eq(CxInventory::getSkuId, SKU_KB_RED)
        );
        Assertions.assertNotNull(inv);
        Assertions.assertEquals(100, inv.getOnHandQty());
        Assertions.assertEquals(0, inv.getReservedQty());
        Assertions.assertEquals(1L, inv.getBalanceVersion());

        List<CxStockLedger> ledgers = ledgerMapper.selectList(
            new LambdaQueryWrapper<CxStockLedger>().eq(CxStockLedger::getInventoryId, inv.getId())
        );
        Assertions.assertEquals(1, ledgers.size());
        Assertions.assertEquals(0, ledgers.get(0).getOnHandBefore());
        Assertions.assertEquals(100, ledgers.get(0).getOnHandAfter());
    }

    @Test
    void testConcurrentFirstInboundSameWarehouseAndSku() throws Exception {
        String adminToken = loginAsUser("admin");

        Long po1 = createApprovedOrder(WH_HN, SKU_KB_TEA, 30, new BigDecimal("309.00"));
        Long po2 = createApprovedOrder(WH_HN, SKU_KB_TEA, 70, new BigDecimal("309.00"));

        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);

        Future<PurchaseReceiptDetailVo> f1 = pool.submit(() -> {
            try {
                bindMockWebContext(adminToken);
                ready.countDown();
                start.await();
                return purchaseOrderService.receive(po1, "first-in-1-" + UUID.randomUUID());
            } finally {
                resetAuthContext();
            }
        });
        Future<PurchaseReceiptDetailVo> f2 = pool.submit(() -> {
            try {
                bindMockWebContext(adminToken);
                ready.countDown();
                start.await();
                return purchaseOrderService.receive(po2, "first-in-2-" + UUID.randomUUID());
            } finally {
                resetAuthContext();
            }
        });

        ready.await();
        start.countDown();
        f1.get(30, TimeUnit.SECONDS);
        f2.get(30, TimeUnit.SECONDS);
        pool.shutdown();

        List<CxInventory> invs = inventoryMapper.selectList(
            new LambdaQueryWrapper<CxInventory>().eq(CxInventory::getWarehouseId, WH_HN).eq(CxInventory::getSkuId, SKU_KB_TEA)
        );
        Assertions.assertEquals(1, invs.size(), "首次并发入库只能有一条余额记录");
        CxInventory inv = invs.get(0);
        Assertions.assertEquals(100, inv.getOnHandQty());
        Assertions.assertEquals(2L, inv.getBalanceVersion());

        List<CxStockLedger> ledgers = ledgerMapper.selectList(
            new LambdaQueryWrapper<CxStockLedger>()
                .eq(CxStockLedger::getInventoryId, inv.getId())
                .orderByAsc(CxStockLedger::getBalanceVersion)
        );
        Assertions.assertEquals(2, ledgers.size());
        Assertions.assertEquals(1L, ledgers.get(0).getBalanceVersion());
        Assertions.assertEquals(2L, ledgers.get(1).getBalanceVersion());
        Assertions.assertEquals(0, ledgers.get(0).getOnHandBefore());
        Assertions.assertEquals(ledgers.get(0).getOnHandAfter(), ledgers.get(1).getOnHandBefore(), "流水前后余额必须连续");
        Assertions.assertEquals(100, ledgers.get(1).getOnHandAfter());
    }

    @Test
    void testCrossWarehouseAccessDenied() {
        loginAsUser("admin");
        Long hdOrderId = createApprovedOrder(WH_HD, SKU_KB_RED, 50, new BigDecimal("299.00"));

        loginAsUser("keeper_hn");
        ServiceException orderEx = Assertions.assertThrows(ServiceException.class,
            () -> purchaseOrderService.getOrderDetail(hdOrderId));
        Assertions.assertEquals(CangXuErrorCode.WAREHOUSE_ACCESS_DENIED.getCode(), orderEx.getCode());

        ServiceException stockEx = Assertions.assertThrows(ServiceException.class,
            () -> inventoryQueryService.queryStocks(WH_HD, null, false, new PageQuery()));
        Assertions.assertEquals(CangXuErrorCode.WAREHOUSE_ACCESS_DENIED.getCode(), stockEx.getCode());
    }
}
