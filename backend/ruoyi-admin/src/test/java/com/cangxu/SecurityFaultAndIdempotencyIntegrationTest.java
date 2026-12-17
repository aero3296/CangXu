package com.cangxu;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cangxu.core.exception.CangXuErrorCode;
import com.cangxu.inventory.domain.CxInventory;
import com.cangxu.inventory.domain.CxStockLedger;
import com.cangxu.inventory.domain.CxStockReservation;
import com.cangxu.inventory.mapper.CxStockLedgerMapper;
import com.cangxu.purchase.domain.CxPurchaseOrder;
import com.cangxu.purchase.domain.CxPurchaseReceipt;
import com.cangxu.purchase.domain.bo.PurchaseOrderSaveBo;
import com.cangxu.purchase.domain.enums.PurchaseOrderStatus;
import com.cangxu.purchase.domain.vo.PurchaseReceiptDetailVo;
import com.cangxu.purchase.service.PurchaseOrderService;
import com.cangxu.sales.domain.CxSalesOrder;
import com.cangxu.sales.domain.bo.SalesOrderSaveBo;
import com.cangxu.sales.domain.enums.SalesOrderStatus;
import com.cangxu.sales.domain.vo.SalesDeliveryDetailVo;
import com.cangxu.sales.service.SalesOrderService;
import org.dromara.common.core.exception.ServiceException;
import org.dromara.common.json.utils.JsonUtils;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class SecurityFaultAndIdempotencyIntegrationTest extends CangXuIntegrationTestSupport {

    @Autowired
    private PurchaseOrderService purchaseOrderService;
    @Autowired
    private SalesOrderService salesOrderService;
    @LocalServerPort
    private int port;

    @MockitoSpyBean
    private CxStockLedgerMapper spyLedgerMapper;

    private Long createApprovedPo(Long whId, Long skuId, int qty, String price) {
        PurchaseOrderSaveBo po = new PurchaseOrderSaveBo();
        po.setWarehouseId(whId);
        po.setSupplierId(SUP_01);
        PurchaseOrderSaveBo.ItemBo item = new PurchaseOrderSaveBo.ItemBo();
        item.setSkuId(skuId);
        item.setQty(qty);
        item.setUnitPrice(new BigDecimal(price));
        po.setItems(List.of(item));
        Long id = purchaseOrderService.saveDraft(po);
        purchaseOrderService.submit(id);
        purchaseOrderService.approve(id);
        return id;
    }

    private Long createSubmittedSo(Long whId, Long skuId, int qty, String price) {
        SalesOrderSaveBo so = new SalesOrderSaveBo();
        so.setWarehouseId(whId);
        so.setCustomerId(CUS_01);
        SalesOrderSaveBo.ItemBo item = new SalesOrderSaveBo.ItemBo();
        item.setSkuId(skuId);
        item.setQty(qty);
        item.setUnitPrice(new BigDecimal(price));
        so.setItems(List.of(item));
        Long id = salesOrderService.saveDraft(so);
        salesOrderService.submit(id);
        return id;
    }

    @Test
    void testInjectedLedgerFailureRollsBackCompletely() {
        loginAsUser("admin");
        Long poId = createApprovedPo(WH_HD, SKU_KB_RED, 60, "299.00");

        Mockito.doThrow(new RuntimeException("INJECTED_LEDGER_FAILURE"))
            .when(spyLedgerMapper).insert(Mockito.any(CxStockLedger.class));
        try {
            Assertions.assertThrows(RuntimeException.class,
                () -> purchaseOrderService.receive(poId, "fault-po-" + UUID.randomUUID()));
        } finally {
            Mockito.reset(spyLedgerMapper);
        }

        // 校验全部回滚：无入库单、无库存增加、无幂等记录、订单仍为 PENDING_RECEIPT
        Assertions.assertEquals(0L, prMapper.selectCount(
            new LambdaQueryWrapper<CxPurchaseReceipt>().eq(CxPurchaseReceipt::getPurchaseOrderId, poId)
        ));
        Assertions.assertNull(inventoryMapper.selectOne(
            new LambdaQueryWrapper<CxInventory>().eq(CxInventory::getWarehouseId, WH_HD).eq(CxInventory::getSkuId, SKU_KB_RED)
        ));
        Assertions.assertEquals(0L, idempotencyMapper.selectCount(null));
        CxPurchaseOrder po = poMapper.selectById(poId);
        Assertions.assertEquals(PurchaseOrderStatus.PENDING_RECEIPT.name(), po.getStatus());

        // 正常入库 60 后，测试销售审核时注入流水异常回滚
        purchaseOrderService.receive(poId, "ok-po-" + UUID.randomUUID());
        Long soId = createSubmittedSo(WH_HD, SKU_KB_RED, 20, "429.00");

        Mockito.doThrow(new RuntimeException("INJECTED_LEDGER_FAILURE_SO"))
            .when(spyLedgerMapper).insert(Mockito.any(CxStockLedger.class));
        try {
            Assertions.assertThrows(RuntimeException.class,
                () -> salesOrderService.approve(soId, "fault-so-" + UUID.randomUUID()));
        } finally {
            Mockito.reset(spyLedgerMapper);
        }

        CxInventory inv = inventoryMapper.selectOne(
            new LambdaQueryWrapper<CxInventory>().eq(CxInventory::getWarehouseId, WH_HD).eq(CxInventory::getSkuId, SKU_KB_RED)
        );
        Assertions.assertEquals(60, inv.getOnHandQty());
        Assertions.assertEquals(0, inv.getReservedQty());
        Assertions.assertEquals(0L, reservationMapper.selectCount(
            new LambdaQueryWrapper<CxStockReservation>().eq(CxStockReservation::getSalesOrderId, soId)
        ));
        CxSalesOrder so = soMapper.selectById(soId);
        Assertions.assertEquals(SalesOrderStatus.PENDING_APPROVAL.name(), so.getStatus());
    }

    @Test
    void testRbacHttpPermissionsAndIllegalStatusEdit() throws Exception {
        loginAsUser("admin");
        Long poId = createApprovedPo(WH_HD, SKU_KB_RED, 20, "299.00");

        // 非草稿采购订单禁止编辑
        PurchaseOrderSaveBo editBo = new PurchaseOrderSaveBo();
        editBo.setId(poId);
        editBo.setWarehouseId(WH_HD);
        editBo.setSupplierId(SUP_01);
        PurchaseOrderSaveBo.ItemBo itemBo = new PurchaseOrderSaveBo.ItemBo();
        itemBo.setSkuId(SKU_KB_RED);
        itemBo.setQty(20);
        itemBo.setUnitPrice(new BigDecimal("299.00"));
        editBo.setItems(List.of(itemBo));
        ServiceException editEx = Assertions.assertThrows(ServiceException.class,
            () -> purchaseOrderService.saveDraft(editBo));
        Assertions.assertEquals(CangXuErrorCode.INVALID_ORDER_STATUS.getCode(), editEx.getCode());

        // 真实 HTTP 请求验证 buyer01 不能审核、keeper_hn 不能跨仓访问华东仓
        HttpClient http = HttpClient.newHttpClient();
        String buyerToken = httpLogin(http, "buyer01", "CangXu@2026");
        Map<?, ?> approveResp = httpCall(http, "POST", "/cangxu/purchase-orders/" + poId + "/approve", buyerToken);
        Assertions.assertEquals(403, ((Number) approveResp.get("code")).intValue());

        String hnToken = httpLogin(http, "keeper_hn", "CangXu@2026");
        Map<?, ?> poResp = httpCall(http, "GET", "/cangxu/purchase-orders/" + poId, hnToken);
        Assertions.assertEquals(4031, ((Number) poResp.get("code")).intValue());

        Map<?, ?> dashResp = httpCall(http, "GET", "/cangxu/dashboard/overview?warehouseId=" + WH_HD, hnToken);
        Assertions.assertEquals(4031, ((Number) dashResp.get("code")).intValue());
    }

    private String httpLogin(HttpClient http, String username, String password) throws Exception {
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
        HttpResponse<String> resp = http.send(req, HttpResponse.BodyHandlers.ofString());
        Map<?, ?> map = JsonUtils.parseObject(resp.body(), Map.class);
        Map<?, ?> data = (Map<?, ?>) map.get("data");
        return String.valueOf(data.get("access_token"));
    }

    private Map<?, ?> httpCall(HttpClient http, String method, String path, String token) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder()
            .uri(URI.create("http://127.0.0.1:" + port + path))
            .header("Authorization", "Bearer " + token)
            .header("clientid", "e5cd7e4891bf95d1d19206ce24a7b32e");
        if ("POST".equals(method)) {
            builder.POST(HttpRequest.BodyPublishers.noBody());
        } else {
            builder.GET();
        }
        HttpResponse<String> resp = http.send(builder.build(), HttpResponse.BodyHandlers.ofString());
        return JsonUtils.parseObject(resp.body(), Map.class);
    }

    @Test
    void testIdempotentRecoveryAfterResponseLoss() {
        loginAsUser("admin");
        Long poId = createApprovedPo(WH_HD, SKU_KB_RED, 50, "299.00");
        String poKey = "recover-po-" + UUID.randomUUID();
        PurchaseReceiptDetailVo firstReceipt = purchaseOrderService.receive(poId, poKey);

        // 模拟客户端响应丢失后重新登录并重试同一请求
        resetAuthContext();
        loginAsUser("admin");
        PurchaseReceiptDetailVo recoveredReceipt = purchaseOrderService.receive(poId, poKey);
        Assertions.assertEquals(firstReceipt.getReceiptNo(), recoveredReceipt.getReceiptNo());
        Assertions.assertEquals(firstReceipt.getId(), recoveredReceipt.getId());

        Long soId = createSubmittedSo(WH_HD, SKU_KB_RED, 15, "429.00");
        salesOrderService.approve(soId, "recover-app-" + UUID.randomUUID());
        String delKey = "recover-del-" + UUID.randomUUID();
        SalesDeliveryDetailVo firstDelivery = salesOrderService.deliver(soId, delKey);

        resetAuthContext();
        loginAsUser("admin");
        SalesDeliveryDetailVo recoveredDelivery = salesOrderService.deliver(soId, delKey);
        Assertions.assertEquals(firstDelivery.getDeliveryNo(), recoveredDelivery.getDeliveryNo());

        CxInventory inv = inventoryMapper.selectOne(
            new LambdaQueryWrapper<CxInventory>().eq(CxInventory::getWarehouseId, WH_HD).eq(CxInventory::getSkuId, SKU_KB_RED)
        );
        Assertions.assertEquals(35, inv.getOnHandQty());
        Assertions.assertEquals(0, inv.getReservedQty());
        Assertions.assertEquals(3L, inv.getBalanceVersion());
    }
}
