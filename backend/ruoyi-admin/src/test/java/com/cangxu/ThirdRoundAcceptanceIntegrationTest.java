package com.cangxu;

import com.cangxu.core.exception.CangXuErrorCode;
import com.cangxu.inventory.domain.vo.StockAvailableSummaryVo;
import com.cangxu.inventory.service.InventoryQueryService;
import com.cangxu.master.domain.CxProduct;
import com.cangxu.master.domain.CxSku;
import com.cangxu.master.mapper.CxProductMapper;
import com.cangxu.master.mapper.CxSkuMapper;
import com.cangxu.purchase.domain.bo.PurchaseOrderSaveBo;
import com.cangxu.purchase.domain.vo.PurchaseOrderDetailVo;
import com.cangxu.purchase.service.PurchaseOrderService;
import com.cangxu.sales.domain.bo.SalesOrderSaveBo;
import com.cangxu.sales.domain.vo.SalesOrderDetailVo;
import com.cangxu.sales.service.SalesOrderService;
import org.dromara.common.core.domain.PageResult;
import org.dromara.common.core.exception.ServiceException;
import org.dromara.common.mybatis.core.page.PageQuery;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class ThirdRoundAcceptanceIntegrationTest extends CangXuIntegrationTestSupport {

    @Autowired
    private PurchaseOrderService purchaseOrderService;
    @Autowired
    private SalesOrderService salesOrderService;
    @Autowired
    private InventoryQueryService inventoryQueryService;
    @Autowired
    private CxProductMapper productMapper;
    @Autowired
    private CxSkuMapper skuMapper;

    @Test
    void testBatchAvailableStocksAndWarehouseIsolation() {
        loginAsUser("admin");

        PurchaseOrderSaveBo po = new PurchaseOrderSaveBo();
        po.setWarehouseId(WH_HD);
        po.setSupplierId(SUP_01);
        PurchaseOrderSaveBo.ItemBo poItem = new PurchaseOrderSaveBo.ItemBo();
        poItem.setSkuId(SKU_KB_RED);
        poItem.setQty(70);
        poItem.setUnitPrice(new BigDecimal("299.00"));
        po.setItems(List.of(poItem));
        Long poId = purchaseOrderService.saveDraft(po);
        purchaseOrderService.submit(poId);
        purchaseOrderService.approve(poId);
        purchaseOrderService.receive(poId, "r3-avail-" + UUID.randomUUID());

        // 1. 华东仓可用 70（需求 30 -> 剩余 40），未入库 SKU_KB_TEA 显式返回 0/0/0
        Map<String, StockAvailableSummaryVo> hdMap = inventoryQueryService.batchAvailable(WH_HD, List.of(SKU_KB_RED, SKU_KB_TEA));
        Assertions.assertEquals(70, hdMap.get(String.valueOf(SKU_KB_RED)).getAvailableQty());
        Assertions.assertEquals(0, hdMap.get(String.valueOf(SKU_KB_TEA)).getAvailableQty());

        // 2. 切换至华南仓，SKU_KB_RED 可用为 0
        Map<String, StockAvailableSummaryVo> hnMap = inventoryQueryService.batchAvailable(WH_HN, List.of(SKU_KB_RED));
        Assertions.assertEquals(0, hnMap.get(String.valueOf(SKU_KB_RED)).getAvailableQty());

        // 3. 华南仓管员 keeper_hn 查询华东仓触发 4031 跨仓拒绝
        loginAsUser("keeper_hn");
        ServiceException ex = Assertions.assertThrows(ServiceException.class,
            () -> inventoryQueryService.batchAvailable(WH_HD, List.of(SKU_KB_RED)));
        Assertions.assertEquals(CangXuErrorCode.WAREHOUSE_ACCESS_DENIED.getCode(), ex.getCode());
    }

    @Test
    void test101DistinctSkusOrderEchoAndTodoStatusFiltering() {
        loginAsUser("admin");

        CxProduct prod = new CxProduct();
        prod.setId(4100000000000000001L);
        prod.setCode("PRD-R3-101");
        prod.setName("三轮101行回显测试商品");
        prod.setCategoryId(3000000000000000201L);
        prod.setUnit("件");
        prod.setStatus("0");
        productMapper.insert(prod);

        List<Long> skuIds = new ArrayList<>();
        try {
            List<PurchaseOrderSaveBo.ItemBo> poItems = new ArrayList<>();
            List<SalesOrderSaveBo.ItemBo> soItems = new ArrayList<>();
            BigDecimal expectedPoTotal = BigDecimal.ZERO;
            BigDecimal expectedSoTotal = BigDecimal.ZERO;
            for (int i = 1; i <= 101; i++) {
                CxSku sku = new CxSku();
                sku.setId(4100000000000001000L + i);
                sku.setProductId(prod.getId());
                sku.setSkuCode(String.format("R3-SKU-%03d", i));
                sku.setSkuName(String.format("三轮回显规格-%03d", i));
                sku.setPurchasePrice(new BigDecimal("100.00"));
                sku.setSalePrice(new BigDecimal("150.00"));
                sku.setSafetyStock(5);
                sku.setStatus("0");
                skuMapper.insert(sku);
                skuIds.add(sku.getId());

                PurchaseOrderSaveBo.ItemBo pi = new PurchaseOrderSaveBo.ItemBo();
                pi.setSkuId(sku.getId());
                pi.setQty(2);
                pi.setUnitPrice(new BigDecimal("100.00"));
                poItems.add(pi);
                expectedPoTotal = expectedPoTotal.add(new BigDecimal("200.00"));

                SalesOrderSaveBo.ItemBo si = new SalesOrderSaveBo.ItemBo();
                si.setSkuId(sku.getId());
                si.setQty(1);
                si.setUnitPrice(new BigDecimal("150.00"));
                soItems.add(si);
                expectedSoTotal = expectedSoTotal.add(new BigDecimal("150.00"));
            }

            PurchaseOrderSaveBo poBo = new PurchaseOrderSaveBo();
            poBo.setWarehouseId(WH_HD);
            poBo.setSupplierId(SUP_01);
            poBo.setItems(poItems);
            Long poId = purchaseOrderService.saveDraft(poBo);

            PurchaseOrderDetailVo poDetail = purchaseOrderService.getOrderDetail(poId);
            Assertions.assertEquals(101, poDetail.getItems().size());
            Assertions.assertEquals("R3-SKU-101", poDetail.getItems().get(100).getSkuCode());
            Assertions.assertEquals("三轮回显规格-101", poDetail.getItems().get(100).getSkuName());
            Assertions.assertEquals(0, expectedPoTotal.compareTo(poDetail.getTotalAmount()));

            SalesOrderSaveBo soBo = new SalesOrderSaveBo();
            soBo.setWarehouseId(WH_HD);
            soBo.setCustomerId(CUS_01);
            soBo.setItems(soItems);
            Long soId = salesOrderService.saveDraft(soBo);
            salesOrderService.submit(soId);

            SalesOrderDetailVo soDetail = salesOrderService.getOrderDetail(soId);
            Assertions.assertEquals(101, soDetail.getItems().size());
            Assertions.assertEquals("R3-SKU-101", soDetail.getItems().get(100).getSkuCode());
            Assertions.assertEquals(0, expectedSoTotal.compareTo(soDetail.getTotalAmount()));

            // 待办状态过滤：再建一张已取消销售单，按 PENDING_APPROVAL 过滤仅返回 1 条
            SalesOrderSaveBo cancelBo = new SalesOrderSaveBo();
            cancelBo.setWarehouseId(WH_HD);
            cancelBo.setCustomerId(CUS_01);
            SalesOrderSaveBo.ItemBo ci = new SalesOrderSaveBo.ItemBo();
            ci.setSkuId(SKU_KB_RED);
            ci.setQty(1);
            ci.setUnitPrice(new BigDecimal("429.00"));
            cancelBo.setItems(List.of(ci));
            Long cancelId = salesOrderService.saveDraft(cancelBo);
            salesOrderService.cancel(cancelId, "r3-cancel-" + UUID.randomUUID());

            PageQuery pq = new PageQuery();
            pq.setPageNum(1);
            pq.setPageSize(10);
            PageResult<SalesOrderDetailVo> pendingPage = salesOrderService.queryOrderPage(WH_HD, "PENDING_APPROVAL", null, pq);
            Assertions.assertEquals(1, pendingPage.getTotal());
            Assertions.assertEquals(soId, pendingPage.getRows().iterator().next().getId());
        } finally {
            cleanTables();
            for (Long sid : skuIds) {
                skuMapper.deleteById(sid);
            }
            productMapper.deleteById(prod.getId());
        }
    }
}
