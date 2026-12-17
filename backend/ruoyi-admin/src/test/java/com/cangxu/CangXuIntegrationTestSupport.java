package com.cangxu;

import cn.dev33.satoken.context.mock.SaTokenContextMockUtil;
import cn.dev33.satoken.stp.StpUtil;
import cn.dev33.satoken.stp.parameter.SaLoginParameter;
import com.cangxu.core.idempotency.CxIdempotencyMapper;
import com.cangxu.inventory.mapper.CxInventoryMapper;
import com.cangxu.inventory.mapper.CxStockLedgerMapper;
import com.cangxu.inventory.mapper.CxStockReservationMapper;
import com.cangxu.purchase.mapper.CxPurchaseItemMapper;
import com.cangxu.purchase.mapper.CxPurchaseOrderMapper;
import com.cangxu.purchase.mapper.CxPurchaseReceiptItemMapper;
import com.cangxu.purchase.mapper.CxPurchaseReceiptMapper;
import com.cangxu.sales.mapper.CxSalesDeliveryItemMapper;
import com.cangxu.sales.mapper.CxSalesDeliveryMapper;
import com.cangxu.sales.mapper.CxSalesItemMapper;
import com.cangxu.sales.mapper.CxSalesOrderMapper;
import org.dromara.DromaraApplication;
import org.dromara.common.satoken.utils.LoginHelper;
import org.dromara.system.api.model.LoginUser;
import org.dromara.system.domain.SysUser;
import org.dromara.system.domain.vo.SysUserVo;
import org.dromara.system.mapper.SysUserMapper;
import org.dromara.web.service.SysLoginService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * 仓序真实 MySQL 8.4 集成测试基类（提供隔离清理与 Sa-Token 多线程测试上下文）
 */
@SpringBootTest(classes = DromaraApplication.class, webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
public abstract class CangXuIntegrationTestSupport {

    protected static final Long WH_HD = 3000000000000000001L;
    protected static final Long WH_HN = 3000000000000000002L;
    protected static final Long SUP_01 = 3000000000000000501L;
    protected static final Long CUS_01 = 3000000000000000601L;
    protected static final Long SKU_KB_RED = 3000000000000000401L;
    protected static final Long SKU_KB_TEA = 3000000000000000402L;
    protected static final Long SKU_MS_BLK = 3000000000000000403L;

    @Autowired
    protected CxInventoryMapper inventoryMapper;
    @Autowired
    protected CxStockReservationMapper reservationMapper;
    @Autowired
    protected CxStockLedgerMapper ledgerMapper;
    @Autowired
    protected CxPurchaseOrderMapper poMapper;
    @Autowired
    protected CxPurchaseItemMapper poItemMapper;
    @Autowired
    protected CxPurchaseReceiptMapper prMapper;
    @Autowired
    protected CxPurchaseReceiptItemMapper prItemMapper;
    @Autowired
    protected CxSalesOrderMapper soMapper;
    @Autowired
    protected CxSalesItemMapper soItemMapper;
    @Autowired
    protected CxSalesDeliveryMapper sdMapper;
    @Autowired
    protected CxSalesDeliveryItemMapper sdItemMapper;
    @Autowired
    protected CxIdempotencyMapper idempotencyMapper;
    @Autowired
    protected SysUserMapper userMapper;
    @Autowired
    protected SysLoginService loginService;

    @BeforeEach
    void setupAndClean() {
        cleanTables();
    }

    @AfterEach
    void tearDownAndClean() {
        cleanTables();
        resetAuthContext();
    }

    protected void cleanTables() {
        sdItemMapper.delete(null);
        sdMapper.delete(null);
        soItemMapper.delete(null);
        soMapper.delete(null);
        prItemMapper.delete(null);
        prMapper.delete(null);
        poItemMapper.delete(null);
        poMapper.delete(null);
        reservationMapper.delete(null);
        ledgerMapper.delete(null);
        inventoryMapper.delete(null);
        idempotencyMapper.delete(null);
    }

    protected void bindMockWebContext(String token) {
        MockHttpServletRequest req = new MockHttpServletRequest();
        req.addHeader("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) Chrome/120.0.0.0");
        req.setRemoteAddr("127.0.0.1");
        if (token != null) {
            req.addHeader("Authorization", "Bearer " + token);
            req.addHeader("clientid", "e5cd7e4891bf95d1d19206ce24a7b32e");
        }
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(req, new MockHttpServletResponse()));
        SaTokenContextMockUtil.setMockContext();
        if (token != null) {
            StpUtil.setTokenValue(token);
        }
    }

    protected void resetAuthContext() {
        SaTokenContextMockUtil.clearContext();
        RequestContextHolder.resetRequestAttributes();
    }

    protected String loginAsUser(String username) {
        bindMockWebContext(null);
        SysUserVo user = userMapper.lambda().eq(SysUser::getUserName, username).voOne();
        LoginUser loginUser = loginService.buildLoginUser(user);
        LoginHelper.login(loginUser, new SaLoginParameter());
        String token = StpUtil.getTokenValue();
        bindMockWebContext(token);
        return token;
    }
}
