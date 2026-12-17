package com.cangxu;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cangxu.core.exception.CangXuErrorCode;
import com.cangxu.dashboard.domain.vo.DashboardOverviewVo;
import com.cangxu.dashboard.service.DashboardService;
import com.cangxu.inventory.domain.CxInventory;
import com.cangxu.inventory.domain.vo.ReconcileReportVo;
import com.cangxu.inventory.service.InventoryReconcileService;
import com.cangxu.purchase.domain.bo.PurchaseOrderSaveBo;
import com.cangxu.purchase.service.PurchaseOrderService;
import com.cangxu.sales.domain.bo.SalesOrderSaveBo;
import com.cangxu.sales.service.SalesOrderService;
import org.dromara.common.core.exception.ServiceException;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public class DashboardAndReconcileIntegrationTest extends CangXuIntegrationTestSupport {

    @Autowired
    private PurchaseOrderService purchaseOrderService;
    @Autowired
    private SalesOrderService salesOrderService;
    @Autowired
    private DashboardService dashboardService;
    @Autowired
    private InventoryReconcileService reconcileService;
    @Autowired
    private JdbcTemplate jdbcTemplate;

    private void purchaseIn(Long whId, Long skuId, int qty, String price) {
        PurchaseOrderSaveBo po = new PurchaseOrderSaveBo();
        po.setWarehouseId(whId);
        po.setSupplierId(SUP_01);
        PurchaseOrderSaveBo.ItemBo item = new PurchaseOrderSaveBo.ItemBo();
        item.setSkuId(skuId);
        item.setQty(qty);
        item.setUnitPrice(new BigDecimal(price));
        po.setItems(List.of(item));
        Long poId = purchaseOrderService.saveDraft(po);
        purchaseOrderService.submit(poId);
        purchaseOrderService.approve(poId);
        purchaseOrderService.receive(poId, "p5-po-" + poId + "-" + UUID.randomUUID());
    }

    private Long salesApproved(Long whId, Long skuId, int qty, String price) {
        SalesOrderSaveBo so = new SalesOrderSaveBo();
        so.setWarehouseId(whId);
        so.setCustomerId(CUS_01);
        SalesOrderSaveBo.ItemBo item = new SalesOrderSaveBo.ItemBo();
        item.setSkuId(skuId);
        item.setQty(qty);
        item.setUnitPrice(new BigDecimal(price));
        so.setItems(List.of(item));
        Long soId = salesOrderService.saveDraft(so);
        salesOrderService.submit(soId);
        salesOrderService.approve(soId, "p5-so-app-" + soId + "-" + UUID.randomUUID());
        return soId;
    }

    @Test
    void testDashboardRoleIsolationAndReconcileBalanced() {
        loginAsUser("admin");

        // 华东仓入库 100 * 299 = 29900，销售 30 * 429 = 12870 发货，另 50 预占后取消
        purchaseIn(WH_HD, SKU_KB_RED, 100, "299.00");
        Long soA = salesApproved(WH_HD, SKU_KB_RED, 30, "429.00");
        salesOrderService.deliver(soA, "p5-del-" + soA);
        Long soB = salesApproved(WH_HD, SKU_KB_RED, 50, "429.00");
        salesOrderService.cancel(soB, "p5-can-" + soB);

        // 华南仓入库 40 * 309 = 12360
        purchaseIn(WH_HN, SKU_KB_TEA, 40, "309.00");

        // 1. admin 对账应完全一致
        ReconcileReportVo report = reconcileService.reconcile(null);
        Assertions.assertTrue(report.isBalanced());
        Assertions.assertEquals(2, report.getTotalInventoryRows());
        Assertions.assertEquals(0, report.getDiscrepancyRows());
        Assertions.assertEquals(110L, report.getTotalOnHandQty());
        Assertions.assertEquals(0L, report.getTotalReservedQty());

        // 2. admin 工作台金额核对（29900 + 12360 = 42260，销售 = 12870）
        DashboardOverviewVo adminOv = dashboardService.overview(null, LocalDate.now().minusDays(1), LocalDate.now());
        Assertions.assertEquals(0, new BigDecimal("42260.00").compareTo(adminOv.getPurchaseInAmount()));
        Assertions.assertEquals(0, new BigDecimal("12870.00").compareTo(adminOv.getSalesOutAmount()));
        Assertions.assertEquals(110L, adminOv.getTotalOnHandQty());

        // 3. keeper_hn 仅能看华南仓（40 件，销售出库 0），请求华东仓报 4031
        loginAsUser("keeper_hn");
        DashboardOverviewVo hnOv = dashboardService.overview(null, null, null);
        Assertions.assertEquals(40L, hnOv.getTotalOnHandQty());
        Assertions.assertEquals(0, BigDecimal.ZERO.compareTo(hnOv.getSalesOutAmount()));
        ServiceException crossDashEx = Assertions.assertThrows(ServiceException.class,
            () -> dashboardService.overview(WH_HD, null, null));
        Assertions.assertEquals(CangXuErrorCode.WAREHOUSE_ACCESS_DENIED.getCode(), crossDashEx.getCode());

        ServiceException crossRecEx = Assertions.assertThrows(ServiceException.class,
            () -> reconcileService.reconcile(WH_HD));
        Assertions.assertEquals(CangXuErrorCode.WAREHOUSE_ACCESS_DENIED.getCode(), crossRecEx.getCode());

        // 4. sales01 不得看到采购金额与趋势，但销售出库金额可见
        loginAsUser("sales01");
        DashboardOverviewVo salesOv = dashboardService.overview(null, null, null);
        Assertions.assertNull(salesOv.getPurchaseInAmount());
        Assertions.assertNull(salesOv.getPurchaseTrendAmounts());
        Assertions.assertEquals(0, new BigDecimal("12870.00").compareTo(salesOv.getSalesOutAmount()));
    }

    @Test
    void testReconcileDetectsTamperingWithoutAutoModifyingDb() {
        loginAsUser("admin");
        purchaseIn(WH_HD, SKU_KB_RED, 50, "299.00");

        CxInventory inv = inventoryMapper.selectOne(
            new LambdaQueryWrapper<CxInventory>().eq(CxInventory::getWarehouseId, WH_HD).eq(CxInventory::getSkuId, SKU_KB_RED)
        );
        // 模拟异常篡改库中在库数量为 99（正确值应为 50）
        jdbcTemplate.update("UPDATE cx_inventory SET on_hand_qty = 99 WHERE id = ?", inv.getId());

        ReconcileReportVo report = reconcileService.reconcile(WH_HD);
        Assertions.assertFalse(report.isBalanced());
        Assertions.assertEquals(1, report.getDiscrepancyRows());
        Assertions.assertEquals("LEDGER_REPLAY_MISMATCH", report.getDiscrepancies().get(0).getIssueType());
        Assertions.assertEquals(SKU_KB_RED, report.getDiscrepancies().get(0).getSkuId());

        // 对账绝不自动改库
        CxInventory after = inventoryMapper.selectById(inv.getId());
        Assertions.assertEquals(99, after.getOnHandQty());
    }
}
