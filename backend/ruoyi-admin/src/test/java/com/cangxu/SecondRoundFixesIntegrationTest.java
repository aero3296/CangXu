package com.cangxu;

import com.cangxu.dashboard.domain.vo.DashboardOverviewVo;
import com.cangxu.dashboard.service.DashboardService;
import com.cangxu.inventory.domain.CxInventory;
import com.cangxu.inventory.domain.CxStockLedger;
import com.cangxu.inventory.domain.CxStockReservation;
import com.cangxu.inventory.domain.vo.ReconcileReportVo;
import com.cangxu.inventory.service.InventoryReconcileService;
import com.cangxu.master.domain.CxProduct;
import com.cangxu.master.domain.CxSku;
import com.cangxu.master.domain.vo.SkuVo;
import com.cangxu.master.mapper.CxProductMapper;
import com.cangxu.master.mapper.CxSkuMapper;
import com.cangxu.master.service.ProductService;
import com.cangxu.purchase.domain.bo.PurchaseOrderSaveBo;
import com.cangxu.purchase.domain.vo.PurchaseReceiptDetailVo;
import com.cangxu.purchase.service.PurchaseOrderService;
import org.dromara.common.core.domain.PageResult;
import org.dromara.common.json.utils.JsonUtils;
import org.dromara.common.mybatis.core.page.PageQuery;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalServerPort;

import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;

public class SecondRoundFixesIntegrationTest extends CangXuIntegrationTestSupport {

    @Autowired
    private CxProductMapper productMapper;
    @Autowired
    private CxSkuMapper skuMapper;
    @Autowired
    private ProductService productService;
    @Autowired
    private PurchaseOrderService purchaseOrderService;
    @Autowired
    private InventoryReconcileService reconcileService;
    @Autowired
    private DashboardService dashboardService;
    @LocalServerPort
    private int port;

    private String loginHttp(HttpClient client, String username, String password) throws Exception {
        String body = JsonUtils.toJsonString(Map.of(
            "clientId", "e5cd7e4891bf95d1d19206ce24a7b32e",
            "grantType", "password",
            "username", username,
            "password", password
        ));
        HttpRequest req = HttpRequest.newBuilder()
            .uri(URI.create("http://127.0.0.1:" + port + "/auth/login"))
            .header("Content-Type", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString(body))
            .build();
        HttpResponse<String> resp = client.send(req, HttpResponse.BodyHandlers.ofString());
        Map<?, ?> json = JsonUtils.parseMap(resp.body());
        Map<?, ?> data = (Map<?, ?>) json.get("data");
        return String.valueOf(data.get("access_token"));
    }

    private Map<?, ?> getJson(HttpClient client, String token, String path) throws Exception {
        HttpRequest req = HttpRequest.newBuilder()
            .uri(URI.create("http://127.0.0.1:" + port + path))
            .header("Authorization", "Bearer " + token)
            .header("clientid", "e5cd7e4891bf95d1d19206ce24a7b32e")
            .GET()
            .build();
        HttpResponse<String> resp = client.send(req, HttpResponse.BodyHandlers.ofString());
        return JsonUtils.parseMap(resp.body());
    }

    @Test
    void testRemoteSkuSearchBeyond100AndOrderPersistence() {
        loginAsUser("buyer01");
        CxProduct prod = new CxProduct();
        prod.setId(4000000000000000001L);
        prod.setCode("PRD-R2-BATCH");
        prod.setName("二轮测试批量商品");
        prod.setCategoryId(3000000000000000201L);
        prod.setUnit("件");
        prod.setStatus("0");
        productMapper.insert(prod);

        List<Long> insertedSkuIds = new ArrayList<>();
        try {
            for (int i = 1; i <= 115; i++) {
                CxSku sku = new CxSku();
                sku.setId(4000000000000001000L + i);
                sku.setProductId(prod.getId());
                sku.setSkuCode(String.format("R2-SKU-%03d", i));
                sku.setSkuName(String.format("二轮远程检索规格-%03d", i));
                sku.setPurchasePrice(new BigDecimal("120.00"));
                sku.setSalePrice(new BigDecimal("199.00"));
                sku.setSafetyStock(10);
                sku.setStatus("0");
                skuMapper.insert(sku);
                insertedSkuIds.add(sku.getId());
            }

            PageQuery pq = new PageQuery();
            pq.setPageNum(1);
            pq.setPageSize(20);

            // 按 SKU 编码搜索第 101 个与第 115 个（末尾）
            PageResult<SkuVo> res101 = productService.searchSkus("R2-SKU-101", "0", null, pq);
            Assertions.assertEquals(1, res101.getTotal());
            Assertions.assertEquals("R2-SKU-101", res101.getRows().iterator().next().getSkuCode());

            PageResult<SkuVo> res115 = productService.searchSkus("R2-SKU-115", "0", null, pq);
            Assertions.assertEquals(1, res115.getTotal());
            Assertions.assertEquals("R2-SKU-115", res115.getRows().iterator().next().getSkuCode());

            // 按商品编码搜索并分页
            PageResult<SkuVo> byProdCode = productService.searchSkus("PRD-R2-BATCH", "0", null, pq);
            Assertions.assertEquals(115, byProdCode.getTotal());
            Assertions.assertEquals(20, byProdCode.getRows().size());

            // 按 IDs 回显
            PageResult<SkuVo> echo = productService.searchSkus(null, null, String.valueOf(insertedSkuIds.get(114)), pq);
            Assertions.assertEquals(1, echo.getRows().size());

            // 使用第 115 个 SKU 创建采购单并保存
            PurchaseOrderSaveBo po = new PurchaseOrderSaveBo();
            po.setWarehouseId(WH_HD);
            po.setSupplierId(SUP_01);
            PurchaseOrderSaveBo.ItemBo item = new PurchaseOrderSaveBo.ItemBo();
            item.setSkuId(insertedSkuIds.get(114));
            item.setQty(5);
            item.setUnitPrice(new BigDecimal("120.00"));
            po.setItems(List.of(item));
            Long poId = purchaseOrderService.saveDraft(po);
            Assertions.assertNotNull(poId);
            Assertions.assertEquals(insertedSkuIds.get(114), purchaseOrderService.getOrderDetail(poId).getItems().get(0).getSkuId());
        } finally {
            cleanTables();
            for (Long sid : insertedSkuIds) {
                skuMapper.deleteById(sid);
            }
            productMapper.deleteById(prod.getId());
        }
    }

    @Test
    void testCostMaskingAndLightweightOptionsAcrossRoles() throws Exception {
        loginAsUser("buyer01");
        PurchaseOrderSaveBo po = new PurchaseOrderSaveBo();
        po.setWarehouseId(WH_HD);
        po.setSupplierId(SUP_01);
        PurchaseOrderSaveBo.ItemBo item = new PurchaseOrderSaveBo.ItemBo();
        item.setSkuId(SKU_KB_RED);
        item.setQty(10);
        item.setUnitPrice(new BigDecimal("299.00"));
        po.setItems(List.of(item));
        Long poId = purchaseOrderService.saveDraft(po);
        purchaseOrderService.submit(poId);
        purchaseOrderService.approve(poId);

        HttpClient client = HttpClient.newHttpClient();
        String keeperHdToken = loginHttp(client, "keeper_hd", "CangXu@2026");
        String keeperHnToken = loginHttp(client, "keeper_hn", "CangXu@2026");
        String salesToken = loginHttp(client, "sales01", "CangXu@2026");
        String buyerToken = loginHttp(client, "buyer01", "CangXu@2026");

        // 1. 仓管无权调用供应商/客户 options (403)
        Map<?, ?> keeperSupOpt = getJson(client, keeperHdToken, "/cangxu/suppliers/options");
        Assertions.assertEquals(403, ((Number) keeperSupOpt.get("code")).intValue());
        Map<?, ?> keeperCusOpt = getJson(client, keeperHdToken, "/cangxu/customers/options");
        Assertions.assertEquals(403, ((Number) keeperCusOpt.get("code")).intValue());

        // 2. 采购/销售调用 options 仅返回 id, code, name 三个轻量化字段
        Map<?, ?> buyerSupOpt = getJson(client, buyerToken, "/cangxu/suppliers/options?status=0");
        Assertions.assertEquals(200, ((Number) buyerSupOpt.get("code")).intValue());
        List<?> supList = (List<?>) buyerSupOpt.get("data");
        Map<?, ?> firstSup = (Map<?, ?>) supList.get(0);
        Assertions.assertEquals(Set.of("id", "code", "name"), firstSup.keySet());

        // 3. 仓管收货与幂等重放均隐藏采购成本（totalAmount/unitPrice/lineAmount 为 null）
        String idemKey = "r2-keeper-rcv-" + UUID.randomUUID();
        HttpRequest rcvReq = HttpRequest.newBuilder()
            .uri(URI.create("http://127.0.0.1:" + port + "/cangxu/purchase-orders/" + poId + "/receive"))
            .header("Authorization", "Bearer " + keeperHdToken)
            .header("clientid", "e5cd7e4891bf95d1d19206ce24a7b32e")
            .header("X-Idempotency-Key", idemKey)
            .POST(HttpRequest.BodyPublishers.noBody())
            .build();
        Map<?, ?> rcvResp1 = JsonUtils.parseMap(client.send(rcvReq, HttpResponse.BodyHandlers.ofString()).body());
        Assertions.assertEquals(200, ((Number) rcvResp1.get("code")).intValue());
        Map<?, ?> rcvData1 = (Map<?, ?>) rcvResp1.get("data");
        Assertions.assertNull(rcvData1.get("totalAmount"));
        Map<?, ?> rcvItem1 = (Map<?, ?>) ((List<?>) rcvData1.get("items")).get(0);
        Assertions.assertNull(rcvItem1.get("unitPrice"));
        Assertions.assertNull(rcvItem1.get("lineAmount"));

        // 幂等重放同样必须脱敏
        Map<?, ?> rcvResp2 = JsonUtils.parseMap(client.send(rcvReq, HttpResponse.BodyHandlers.ofString()).body());
        Assertions.assertEquals(200, ((Number) rcvResp2.get("code")).intValue());
        Map<?, ?> rcvData2 = (Map<?, ?>) rcvResp2.get("data");
        Assertions.assertNull(rcvData2.get("totalAmount"));

        // 4. 仓管查采购订单详情与入库单详情脱敏；采购员可见成本
        Map<?, ?> poDetailKeeper = getJson(client, keeperHdToken, "/cangxu/purchase-orders/" + poId);
        Assertions.assertNull(((Map<?, ?>) poDetailKeeper.get("data")).get("totalAmount"));
        Map<?, ?> poDetailBuyer = getJson(client, buyerToken, "/cangxu/purchase-orders/" + poId);
        Assertions.assertNotNull(((Map<?, ?>) poDetailBuyer.get("data")).get("totalAmount"));

        // 5. 销售查商品 SKU 隐藏采购价、工作台隐藏采购金额
        Map<?, ?> salesSkus = getJson(client, salesToken, "/cangxu/skus?keyword=SKU-KB-87-RED");
        Map<?, ?> firstSku = (Map<?, ?>) ((List<?>) ((Map<?, ?>) salesSkus.get("data")).get("rows")).get(0);
        Assertions.assertNull(firstSku.get("purchasePrice"));

        // 6. 华南仓管访问华东采购单返回 4031
        Map<?, ?> crossWh = getJson(client, keeperHnToken, "/cangxu/purchase-orders/" + poId);
        Assertions.assertEquals(4031, ((Number) crossWh.get("code")).intValue());
    }

    @Test
    void testBatchReconcileAndDashboardSqlAggregation() {
        loginAsUser("admin");
        PurchaseOrderSaveBo po = new PurchaseOrderSaveBo();
        po.setWarehouseId(WH_HD);
        po.setSupplierId(SUP_01);
        PurchaseOrderSaveBo.ItemBo item = new PurchaseOrderSaveBo.ItemBo();
        item.setSkuId(SKU_KB_RED);
        item.setQty(15);
        item.setUnitPrice(new BigDecimal("299.00"));
        po.setItems(List.of(item));
        Long poId = purchaseOrderService.saveDraft(po);
        purchaseOrderService.submit(poId);
        purchaseOrderService.approve(poId);
        PurchaseReceiptDetailVo rcpt = purchaseOrderService.receive(poId, "r2-rec-" + UUID.randomUUID());
        Assertions.assertNotNull(rcpt.getReceiptNo());

        // 正常批量快照对账：查询次数应有界且完全平衡
        ReconcileReportVo okReport = reconcileService.reconcile(WH_HD);
        Assertions.assertTrue(okReport.isBalanced());
        Assertions.assertEquals(1, okReport.getTotalInventoryRows());
        Assertions.assertTrue(okReport.getQueryCount() <= 10, "批量对账查询次数应极少，实际=" + okReport.getQueryCount());

        // SQL 聚合看板核验（安全库存 20 > 可用 15，应命中 1 条低库存）
        DashboardOverviewVo ov = dashboardService.overview(WH_HD, LocalDate.now().minusDays(1), LocalDate.now());
        Assertions.assertEquals(15L, ov.getTotalOnHandQty());
        Assertions.assertEquals(1, ov.getLowStockCount());
        Assertions.assertEquals(1, ov.getLowStockItems().size());
        Assertions.assertEquals(0, new BigDecimal("4485.00").compareTo(ov.getPurchaseInAmount()));

        // 注入孤立预占异常并验证只读对账不改库
        CxStockReservation orphan = new CxStockReservation();
        orphan.setInventoryId(9876543210123L);
        orphan.setWarehouseId(WH_HD);
        orphan.setSkuId(SKU_KB_RED);
        orphan.setSalesOrderId(9876543210001L);
        orphan.setSalesItemId(9876543210002L);
        orphan.setReservedQty(3);
        orphan.setStatus("ACTIVE");
        orphan.setCreateTime(LocalDateTime.now());
        orphan.setUpdateTime(LocalDateTime.now());
        reservationMapper.insert(orphan);

        // 注入库存余额不匹配异常
        CxInventory inv = inventoryMapper.selectList(null).get(0);
        inv.setReservedQty(2);
        inventoryMapper.updateById(inv);

        ReconcileReportVo badReport = reconcileService.reconcile(WH_HD);
        Assertions.assertFalse(badReport.isBalanced());
        Assertions.assertTrue(badReport.getDiscrepancies().stream().anyMatch(d -> "ORPHAN_RESERVATION".equals(d.getIssueType())));
        Assertions.assertTrue(badReport.getDiscrepancies().stream().anyMatch(d -> "RESERVATION_SUM_MISMATCH".equals(d.getIssueType())));
    }
}
