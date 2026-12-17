package com.cangxu;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cangxu.core.exception.CangXuErrorCode;
import com.cangxu.inventory.domain.CxInventory;
import com.cangxu.inventory.domain.CxStockLedger;
import com.cangxu.inventory.domain.CxStockReservation;
import com.cangxu.purchase.domain.bo.PurchaseOrderSaveBo;
import com.cangxu.purchase.service.PurchaseOrderService;
import com.cangxu.sales.domain.CxSalesOrder;
import com.cangxu.sales.domain.bo.SalesOrderSaveBo;
import com.cangxu.sales.domain.enums.SalesOrderStatus;
import com.cangxu.sales.service.SalesOrderService;
import org.dromara.common.core.exception.ServiceException;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

public class SalesConcurrencyIntegrationTest extends CangXuIntegrationTestSupport {

    @Autowired
    private PurchaseOrderService purchaseOrderService;
    @Autowired
    private SalesOrderService salesOrderService;

    private void seedStock(Long warehouseId, Long skuId, int qty) {
        PurchaseOrderSaveBo po = new PurchaseOrderSaveBo();
        po.setWarehouseId(warehouseId);
        po.setSupplierId(SUP_01);
        PurchaseOrderSaveBo.ItemBo item = new PurchaseOrderSaveBo.ItemBo();
        item.setSkuId(skuId);
        item.setQty(qty);
        item.setUnitPrice(new BigDecimal("299.00"));
        po.setItems(List.of(item));
        Long poId = purchaseOrderService.saveDraft(po);
        purchaseOrderService.submit(poId);
        purchaseOrderService.approve(poId);
        purchaseOrderService.receive(poId, "seed-" + poId + "-" + UUID.randomUUID());
    }

    private Long createSubmittedSalesOrder(Long warehouseId, List<SalesOrderSaveBo.ItemBo> items) {
        SalesOrderSaveBo so = new SalesOrderSaveBo();
        so.setWarehouseId(warehouseId);
        so.setCustomerId(CUS_01);
        so.setItems(items);
        Long soId = salesOrderService.saveDraft(so);
        salesOrderService.submit(soId);
        return soId;
    }

    private SalesOrderSaveBo.ItemBo item(Long skuId, int qty, String price) {
        SalesOrderSaveBo.ItemBo b = new SalesOrderSaveBo.ItemBo();
        b.setSkuId(skuId);
        b.setQty(qty);
        b.setUnitPrice(new BigDecimal(price));
        return b;
    }

    private CxInventory getInv(Long whId, Long skuId) {
        return inventoryMapper.selectOne(
            new LambdaQueryWrapper<CxInventory>().eq(CxInventory::getWarehouseId, whId).eq(CxInventory::getSkuId, skuId)
        );
    }

    @Test
    void testSection1AcceptanceMainFlow() {
        loginAsUser("admin");

        // 1. 采购 100 件入库 + 同键重复提交幂等
        PurchaseOrderSaveBo po = new PurchaseOrderSaveBo();
        po.setWarehouseId(WH_HD);
        po.setSupplierId(SUP_01);
        PurchaseOrderSaveBo.ItemBo poItem = new PurchaseOrderSaveBo.ItemBo();
        poItem.setSkuId(SKU_KB_RED);
        poItem.setQty(100);
        poItem.setUnitPrice(new BigDecimal("299.00"));
        po.setItems(List.of(poItem));
        Long poId = purchaseOrderService.saveDraft(po);
        purchaseOrderService.submit(poId);
        purchaseOrderService.approve(poId);

        String receiveKey = "main-po-" + UUID.randomUUID();
        String r1 = purchaseOrderService.receive(poId, receiveKey).getReceiptNo();
        String r2 = purchaseOrderService.receive(poId, receiveKey).getReceiptNo();
        Assertions.assertEquals(r1, r2);
        CxInventory inv = getInv(WH_HD, SKU_KB_RED);
        Assertions.assertEquals(100, inv.getOnHandQty());
        Assertions.assertEquals(0, inv.getReservedQty());

        // 2. 销售单 A 审核 30 件 -> 100 / 30 / 70
        Long soA = createSubmittedSalesOrder(WH_HD, List.of(item(SKU_KB_RED, 30, "429.00")));
        salesOrderService.approve(soA, "app-a-" + UUID.randomUUID());
        inv = getInv(WH_HD, SKU_KB_RED);
        Assertions.assertEquals(100, inv.getOnHandQty());
        Assertions.assertEquals(30, inv.getReservedQty());

        // 3. 销售单 B 审核 50 件 -> 100 / 80 / 20
        Long soB = createSubmittedSalesOrder(WH_HD, List.of(item(SKU_KB_RED, 50, "429.00")));
        salesOrderService.approve(soB, "app-b-" + UUID.randomUUID());
        inv = getInv(WH_HD, SKU_KB_RED);
        Assertions.assertEquals(100, inv.getOnHandQty());
        Assertions.assertEquals(80, inv.getReservedQty());

        // 4. 销售单 C 尝试审核 30 件 -> 提示缺 10 件，C 仍待审核
        Long soC = createSubmittedSalesOrder(WH_HD, List.of(item(SKU_KB_RED, 30, "429.00")));
        ServiceException exC = Assertions.assertThrows(ServiceException.class,
            () -> salesOrderService.approve(soC, "app-c-" + UUID.randomUUID()));
        Assertions.assertEquals(CangXuErrorCode.INSUFFICIENT_STOCK.getCode(), exC.getCode());
        Assertions.assertTrue(exC.getMessage().contains("缺 10"));
        Assertions.assertEquals(SalesOrderStatus.PENDING_APPROVAL.name(), soMapper.selectById(soC).getStatus());

        // 5. A 确认发货 -> 70 / 50 / 20
        salesOrderService.deliver(soA, "del-a-" + UUID.randomUUID());
        inv = getInv(WH_HD, SKU_KB_RED);
        Assertions.assertEquals(70, inv.getOnHandQty());
        Assertions.assertEquals(50, inv.getReservedQty());

        // 6. B 取消 -> 70 / 0 / 70
        salesOrderService.cancel(soB, "can-b-" + UUID.randomUUID());
        inv = getInv(WH_HD, SKU_KB_RED);
        Assertions.assertEquals(70, inv.getOnHandQty());
        Assertions.assertEquals(0, inv.getReservedQty());

        // 7. 华南仓账号访问华东仓销售单被拒绝
        loginAsUser("keeper_hn");
        ServiceException crossEx = Assertions.assertThrows(ServiceException.class,
            () -> salesOrderService.getOrderDetail(soA));
        Assertions.assertEquals(CangXuErrorCode.WAREHOUSE_ACCESS_DENIED.getCode(), crossEx.getCode());
    }

    @Test
    void test100ConcurrentApprovalsCompeteFor10Stock() throws Exception {
        String adminToken = loginAsUser("admin");
        seedStock(WH_HD, SKU_KB_RED, 10);

        int totalOrders = 100;
        List<Long> orderIds = new ArrayList<>();
        for (int i = 0; i < totalOrders; i++) {
            orderIds.add(createSubmittedSalesOrder(WH_HD, List.of(item(SKU_KB_RED, 1, "429.00"))));
        }

        CountDownLatch ready = new CountDownLatch(totalOrders);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newVirtualThreadPerTaskExecutor();
        AtomicInteger successCount = new AtomicInteger(0);
        AtomicInteger insufficientCount = new AtomicInteger(0);
        List<Future<?>> futures = new ArrayList<>();

        for (Long oid : orderIds) {
            futures.add(pool.submit(() -> {
                try {
                    bindMockWebContext(adminToken);
                    ready.countDown();
                    start.await();
                    salesOrderService.approve(oid, "race-" + oid);
                    successCount.incrementAndGet();
                } catch (ServiceException se) {
                    if (Integer.valueOf(CangXuErrorCode.INSUFFICIENT_STOCK.getCode()).equals(se.getCode())) {
                        insufficientCount.incrementAndGet();
                    } else {
                        throw se;
                    }
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                } finally {
                    resetAuthContext();
                }
            }));
        }
        ready.await();
        start.countDown();
        for (Future<?> f : futures) {
            f.get(60, TimeUnit.SECONDS);
        }
        pool.shutdown();

        Assertions.assertEquals(10, successCount.get(), "恰好 10 单审核成功");
        Assertions.assertEquals(90, insufficientCount.get(), "其余 90 单提示库存不足");

        CxInventory inv = getInv(WH_HD, SKU_KB_RED);
        Assertions.assertEquals(10, inv.getOnHandQty());
        Assertions.assertEquals(10, inv.getReservedQty());
    }

    @Test
    void testConcurrentDeliveriesAfterReservations() throws Exception {
        String adminToken = loginAsUser("admin");
        seedStock(WH_HD, SKU_KB_RED, 100);

        Long so1 = createSubmittedSalesOrder(WH_HD, List.of(item(SKU_KB_RED, 20, "429.00")));
        Long so2 = createSubmittedSalesOrder(WH_HD, List.of(item(SKU_KB_RED, 30, "429.00")));
        salesOrderService.approve(so1, "app-1");
        salesOrderService.approve(so2, "app-2");

        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        Future<?> f1 = pool.submit(() -> {
            try {
                bindMockWebContext(adminToken);
                ready.countDown();
                start.await();
                salesOrderService.deliver(so1, "del-1");
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } finally {
                resetAuthContext();
            }
        });
        Future<?> f2 = pool.submit(() -> {
            try {
                bindMockWebContext(adminToken);
                ready.countDown();
                start.await();
                salesOrderService.deliver(so2, "del-2");
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } finally {
                resetAuthContext();
            }
        });
        ready.await();
        start.countDown();
        f1.get(30, TimeUnit.SECONDS);
        f2.get(30, TimeUnit.SECONDS);
        pool.shutdown();

        CxInventory inv = getInv(WH_HD, SKU_KB_RED);
        Assertions.assertEquals(50, inv.getOnHandQty());
        Assertions.assertEquals(0, inv.getReservedQty());

        List<CxStockLedger> outLedgers = ledgerMapper.selectList(
            new LambdaQueryWrapper<CxStockLedger>()
                .eq(CxStockLedger::getInventoryId, inv.getId())
                .eq(CxStockLedger::getActionType, "SALES_OUT")
                .orderByAsc(CxStockLedger::getBalanceVersion)
        );
        Assertions.assertEquals(2, outLedgers.size());
        Assertions.assertEquals(100, outLedgers.get(0).getOnHandBefore());
        Assertions.assertEquals(outLedgers.get(0).getOnHandAfter(), outLedgers.get(1).getOnHandBefore());
        Assertions.assertEquals(50, outLedgers.get(1).getOnHandAfter());
    }

    @Test
    void testConcurrentCancelAndDeliverSameOrder() throws Exception {
        String adminToken = loginAsUser("admin");
        seedStock(WH_HD, SKU_KB_RED, 50);

        Long soId = createSubmittedSalesOrder(WH_HD, List.of(item(SKU_KB_RED, 20, "429.00")));
        salesOrderService.approve(soId, "app-race");

        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        AtomicInteger cancelOk = new AtomicInteger(0);
        AtomicInteger deliverOk = new AtomicInteger(0);
        AtomicInteger rejected = new AtomicInteger(0);

        Future<?> fCancel = pool.submit(() -> {
            try {
                bindMockWebContext(adminToken);
                ready.countDown();
                start.await();
                salesOrderService.cancel(soId, "cancel-race");
                cancelOk.incrementAndGet();
            } catch (ServiceException se) {
                rejected.incrementAndGet();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } finally {
                resetAuthContext();
            }
        });
        Future<?> fDeliver = pool.submit(() -> {
            try {
                bindMockWebContext(adminToken);
                ready.countDown();
                start.await();
                salesOrderService.deliver(soId, "deliver-race");
                deliverOk.incrementAndGet();
            } catch (ServiceException se) {
                rejected.incrementAndGet();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } finally {
                resetAuthContext();
            }
        });
        ready.await();
        start.countDown();
        fCancel.get(30, TimeUnit.SECONDS);
        fDeliver.get(30, TimeUnit.SECONDS);
        pool.shutdown();

        Assertions.assertEquals(1, cancelOk.get() + deliverOk.get(), "取消和出库只能有一个成功");
        Assertions.assertEquals(1, rejected.get());

        CxSalesOrder order = soMapper.selectById(soId);
        CxInventory inv = getInv(WH_HD, SKU_KB_RED);
        Assertions.assertEquals(0, inv.getReservedQty());
        if (cancelOk.get() == 1) {
            Assertions.assertEquals(SalesOrderStatus.CANCELLED.name(), order.getStatus());
            Assertions.assertEquals(50, inv.getOnHandQty());
        } else {
            Assertions.assertEquals(SalesOrderStatus.COMPLETED.name(), order.getStatus());
            Assertions.assertEquals(30, inv.getOnHandQty());
        }
    }

    @Test
    void testMultiSkuReverseOrderAndRollbackOnShortage() throws Exception {
        String adminToken = loginAsUser("admin");
        seedStock(WH_HD, SKU_KB_RED, 50);
        seedStock(WH_HD, SKU_MS_BLK, 10);

        // 1. 多 SKU 中第二行缺货，验证第一行也不允许留下预占
        Long badSo = createSubmittedSalesOrder(WH_HD, List.of(
            item(SKU_KB_RED, 10, "429.00"),
            item(SKU_MS_BLK, 20, "279.00")
        ));
        ServiceException shortEx = Assertions.assertThrows(ServiceException.class,
            () -> salesOrderService.approve(badSo, "bad-multi"));
        Assertions.assertEquals(CangXuErrorCode.INSUFFICIENT_STOCK.getCode(), shortEx.getCode());
        Assertions.assertEquals(0, getInv(WH_HD, SKU_KB_RED).getReservedQty());
        Assertions.assertEquals(0, getInv(WH_HD, SKU_MS_BLK).getReservedQty());
        Assertions.assertEquals(0L, reservationMapper.selectCount(
            new LambdaQueryWrapper<CxStockReservation>().eq(CxStockReservation::getSalesOrderId, badSo)
        ));

        // 2. 两个多 SKU 订单以相反顺序提交审核与出库，并发执行无死锁异常
        Long so1 = createSubmittedSalesOrder(WH_HD, List.of(
            item(SKU_KB_RED, 10, "429.00"),
            item(SKU_MS_BLK, 4, "279.00")
        ));
        Long so2 = createSubmittedSalesOrder(WH_HD, List.of(
            item(SKU_MS_BLK, 5, "279.00"),
            item(SKU_KB_RED, 15, "429.00")
        ));

        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        Future<?> a1 = pool.submit(() -> {
            try {
                bindMockWebContext(adminToken);
                ready.countDown();
                start.await();
                salesOrderService.approve(so1, "rev-a1");
                salesOrderService.deliver(so1, "rev-d1");
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } finally {
                resetAuthContext();
            }
        });
        Future<?> a2 = pool.submit(() -> {
            try {
                bindMockWebContext(adminToken);
                ready.countDown();
                start.await();
                salesOrderService.approve(so2, "rev-a2");
                salesOrderService.deliver(so2, "rev-d2");
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } finally {
                resetAuthContext();
            }
        });
        ready.await();
        start.countDown();
        a1.get(30, TimeUnit.SECONDS);
        a2.get(30, TimeUnit.SECONDS);
        pool.shutdown();

        Assertions.assertEquals(25, getInv(WH_HD, SKU_KB_RED).getOnHandQty());
        Assertions.assertEquals(0, getInv(WH_HD, SKU_KB_RED).getReservedQty());
        Assertions.assertEquals(1, getInv(WH_HD, SKU_MS_BLK).getOnHandQty());
        Assertions.assertEquals(0, getInv(WH_HD, SKU_MS_BLK).getReservedQty());
    }
}
