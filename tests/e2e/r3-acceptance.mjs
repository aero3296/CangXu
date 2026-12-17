import { chromium } from 'playwright-core';
import fs from 'node:fs';
import path from 'node:path';

const BASE_URL = process.env.E2E_BASE_URL || 'http://127.0.0.1:18091';
const API_BASE = process.env.E2E_API_BASE || 'http://127.0.0.1:18090';
const CLIENT_ID = 'e5cd7e4891bf95d1d19206ce24a7b32e';
const SHOT_DIR = 'E:/Dev/Projects/CangXu/previews/r3-screenshots';

fs.mkdirSync(SHOT_DIR, { recursive: true });

const shot = async (page, name) => {
  await page.waitForTimeout(450);
  await page.screenshot({ path: path.join(SHOT_DIR, name), fullPage: false });
  console.log(`[SHOT] ${name}`);
};

const apiLogin = async (username, password) => {
  const res = await fetch(`${API_BASE}/auth/login`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ clientId: CLIENT_ID, grantType: 'password', username, password }),
  });
  const body = await res.json();
  if (body.code !== 200 || !body.data?.access_token) {
    throw new Error(`API login failed for ${username}: ${JSON.stringify(body)}`);
  }
  return body.data.access_token;
};

const apiReq = async (token, method, url, data = null, extraHeaders = {}) => {
  const res = await fetch(`${API_BASE}${url}`, {
    method,
    headers: {
      'Content-Type': 'application/json',
      Authorization: `Bearer ${token}`,
      clientid: CLIENT_ID,
      ...extraHeaders,
    },
    body: data ? JSON.stringify(data) : undefined,
  });
  const body = await res.json();
  if (body.code !== 200) {
    throw new Error(`API ${method} ${url} failed: ${JSON.stringify(body)}`);
  }
  return body.data;
};

const uiLogin = async (page, username, password) => {
  await page.goto(`${BASE_URL}/login`, { waitUntil: 'networkidle' });
  await page.locator('input[placeholder*="账号"], input[placeholder*="Username"], input[type="text"]').first().fill(username);
  await page.locator('input[type="password"]').first().fill(password);
  await page.locator('button.submit-button, button:has-text("登 录"), button:has-text("登录")').first().click();
  await page.waitForURL((u) => !u.pathname.includes('/login'), { timeout: 15000 });
  await page.waitForLoadState('networkidle');
  await page.waitForTimeout(700);
};

const uiLogout = async (page) => {
  await page.evaluate(() => {
    localStorage.clear();
    sessionStorage.clear();
  });
  await page.goto(`${BASE_URL}/login`, { waitUntil: 'networkidle' });
};

async function main() {
  // 0. Seed deterministic test state via API
  const adminToken = await apiLogin('admin', 'admin123');
  const mgrToken = await apiLogin('manager01', 'CangXu@2026');
  const salesToken = await apiLogin('sales01', 'CangXu@2026');

  // Create & receive PO of 70 SKU-KB-87-RED (3000000000000000401) in WH_HD (3000000000000000001)
  const poRecvId = await apiReq(adminToken, 'POST', '/cangxu/purchase-orders', {
    warehouseId: '3000000000000000001',
    supplierId: '3000000000000000501',
    remark: 'R3-E2E备货70',
    items: [{ skuId: '3000000000000000401', qty: 70, unitPrice: 299.0 }],
  });
  await apiReq(adminToken, 'POST', `/cangxu/purchase-orders/${poRecvId}/submit`);
  await apiReq(adminToken, 'POST', `/cangxu/purchase-orders/${poRecvId}/approve`);
  await apiReq(adminToken, 'POST', `/cangxu/purchase-orders/${poRecvId}/receive`, null, {
    'X-Idempotency-Key': `r3-e2e-recv-${Date.now()}`,
  });

  // Create 1 PENDING_APPROVAL PO & 1 PENDING_APPROVAL SO for Todo jump
  const poPendingId = await apiReq(adminToken, 'POST', '/cangxu/purchase-orders', {
    warehouseId: '3000000000000000001',
    supplierId: '3000000000000000501',
    remark: 'R3-E2E待审采购',
    items: [{ skuId: '3000000000000000401', qty: 5, unitPrice: 299.0 }],
  });
  await apiReq(adminToken, 'POST', `/cangxu/purchase-orders/${poPendingId}/submit`);

  const soPendingId = await apiReq(salesToken, 'POST', '/cangxu/sales-orders', {
    warehouseId: '3000000000000000001',
    customerId: '3000000000000000601',
    remark: 'R3-E2E待审销售',
    items: [{ skuId: '3000000000000000401', qty: 3, unitPrice: 499.0 }],
  });
  await apiReq(salesToken, 'POST', `/cangxu/sales-orders/${soPendingId}/submit`);

  // Create 1 approved SO to produce a reservation (已预占) for Chinese tag check
  const soReservedId = await apiReq(salesToken, 'POST', '/cangxu/sales-orders', {
    warehouseId: '3000000000000000001',
    customerId: '3000000000000000601',
    remark: 'R3-E2E预占测试',
    items: [{ skuId: '3000000000000000401', qty: 2, unitPrice: 499.0 }],
  });
  await apiReq(salesToken, 'POST', `/cangxu/sales-orders/${soReservedId}/submit`);
  await apiReq(mgrToken, 'POST', `/cangxu/sales-orders/${soReservedId}/approve`, null, {
    'X-Idempotency-Key': `r3-e2e-app-${Date.now()}`,
  });

  // Create 1 product with 101 SKUs & a 101-SKU draft sales order via API
  const runTag = Date.now().toString().slice(-6);
  const skus101 = [];
  for (let i = 1; i <= 101; i++) {
    skus101.push({
      skuCode: `R3-${runTag}-SKU-${String(i).padStart(3, '0')}`,
      skuName: `三轮百行商品-${String(i).padStart(3, '0')}`,
      specText: '标准',
      purchasePrice: 50,
      salePrice: 99,
      safetyStock: 5,
      status: '0',
    });
  }
  const prod101Id = await apiReq(adminToken, 'POST', '/cangxu/products', {
    code: `R3-PROD-${runTag}`,
    name: `三轮百行测试商品-${runTag}`,
    categoryId: '3000000000000000201',
    brand: '仓序',
    unit: '件',
    status: '0',
    skus: skus101,
  });
  const prodDetail = await apiReq(adminToken, 'GET', `/cangxu/products/${prod101Id}`);
  const extraSkuIds = (prodDetail.skus || []).map((s) => s.id);
  const so101Remark = `R3-E2E-101-${runTag}`;
  const so101Id = await apiReq(salesToken, 'POST', '/cangxu/sales-orders', {
    warehouseId: '3000000000000000001',
    customerId: '3000000000000000601',
    remark: so101Remark,
    items: extraSkuIds.map((id) => ({ skuId: id, qty: 1, unitPrice: 99.0 })),
  });
  const so101Detail = await apiReq(salesToken, 'GET', `/cangxu/sales-orders/${so101Id}`);
  const so101No = so101Detail.orderNo;
  console.log(`[API_SEED] poRecv=${poRecvId} poPending=${poPendingId} soPending=${soPendingId} so101=${so101Id}`);

  const browser = await chromium.launch({
    headless: true,
    channel: 'chrome',
  });
  const context = await browser.newContext({ viewport: { width: 1366, height: 768 } });
  const page = await context.newPage();

  try {
    // D1: Desktop & Narrow login layout
    await page.goto(`${BASE_URL}/login`, { waitUntil: 'networkidle' });
    const loginText = await page.locator('body').innerText();
    if (loginText.includes('多租户SaaS') || loginText.includes('工作流引擎') || loginText.includes('代码生成器')) {
      throw new Error('Login page still contains template marketing text');
    }
    await shot(page, 'r3-login-desktop.png');

    await page.setViewportSize({ width: 800, height: 900 });
    await page.waitForTimeout(300);
    const formBox = await page.locator('.login-form').boundingBox();
    const brandBox = await page.locator('.login-brand').boundingBox();
    if (formBox && brandBox && formBox.y > brandBox.y) {
      throw new Error(`Narrow login form should appear above brand panel (form.y=${formBox.y}, brand.y=${brandBox.y})`);
    }
    await shot(page, 'r3-login-narrow.png');
    await page.setViewportSize({ width: 1366, height: 768 });

    // D2: Admin login -> single sidebar workbench & 陈管理员 & /dashboard compat
    await uiLogin(page, 'admin', 'admin123');
    const sidebarText = await page.locator('.sidebar-container').innerText();
    const wbMatches = sidebarText.match(/经营工作台/g) || [];
    if (wbMatches.length !== 1) {
      throw new Error(`Expected 1 经营工作台 in sidebar, got ${wbMatches.length}: ${sidebarText}`);
    }
    const headerText = await page.locator('.navbar').innerText();
    if (!headerText.includes('陈管理员')) {
      throw new Error(`Expected admin nickName 陈管理员 in navbar, got: ${headerText}`);
    }
    await page.goto(`${BASE_URL}/dashboard`, { waitUntil: 'networkidle' });
    await page.getByText('仓序（CangXu）经营工作台').waitFor({ state: 'visible', timeout: 10000 });

    // A: Dashboard Todo deep links & back/refresh
    await page.goto(`${BASE_URL}/index`, { waitUntil: 'networkidle' });
    await page.getByText('仓序（CangXu）经营工作台').waitFor({ state: 'visible', timeout: 10000 });
    await shot(page, 'r3-dashboard.png');
    await page.getByText('采购待审核').click();
    await page.waitForURL((u) => u.pathname.includes('/purchase/order'), { timeout: 10000 });
    await page.waitForLoadState('networkidle');
    await page.waitForTimeout(500);

    // Go back to dashboard and click todo row orderNo -> detail drawer
    await page.goto(`${BASE_URL}/index`, { waitUntil: 'networkidle' });
    await page.getByText('仓序（CangXu）经营工作台').waitFor({ state: 'visible', timeout: 10000 });
    const todoOrderLink = page.locator('.el-table__body button.el-button--primary').first();
    await todoOrderLink.click();
    await page.locator('.el-drawer:visible').waitFor({ state: 'visible', timeout: 10000 });
    await shot(page, 'r3-todo-detail.png');

    // B: Order detail "查库存" & "查流水" -> stock -> ledger -> doc drawer
    const drawer = page.locator('.el-drawer:visible');
    await drawer.getByRole('button', { name: '查库存' }).first().click();
    await page.waitForURL((u) => u.pathname.includes('/inventory/stock'), { timeout: 10000 });
    await page.waitForLoadState('networkidle');
    await page.waitForTimeout(500);

    // Click 查看预占明细 -> verify Chinese reservation tag 已预占 -> screenshot -> close -> click SKU link button
    await page.goto(`${BASE_URL}/inventory/stock`, { waitUntil: 'networkidle' });
    await page.waitForTimeout(500);
    await page.getByRole('button', { name: '查看预占明细' }).click();
    const resDrawer = page.locator('.el-drawer:visible');
    await resDrawer.waitFor({ state: 'visible', timeout: 10000 });
    await page.waitForTimeout(400);
    const resText = await resDrawer.innerText();
    if (!resText.includes('已预占')) {
      throw new Error(`Expected Chinese reservation status tag 已预占 in drawer, got: ${resText}`);
    }
    await shot(page, 'r3-stock-tags.png');
    await page.keyboard.press('Escape');
    await resDrawer.waitFor({ state: 'hidden', timeout: 5000 });

    // Click SKU code link button on stock page -> ledger trace
    await page.locator('.el-table__body button.el-button--primary').first().click();
    await page.waitForURL((u) => u.pathname.includes('/inventory/ledger'), { timeout: 10000 });
    await page.waitForLoadState('networkidle');
    await page.waitForTimeout(500);
    await shot(page, 'r3-ledger-trace.png');

    // C: Sales01 stock preview & 101-SKU edit echo
    await uiLogout(page);
    await uiLogin(page, 'sales01', 'CangXu@2026');
    await page.goto(`${BASE_URL}/sales/order`, { waitUntil: 'networkidle' });
    await page.getByRole('button', { name: '新建销售单' }).click();
    const dlg = page.locator('.el-dialog:visible');
    await dlg.waitFor({ state: 'visible', timeout: 10000 });
    const skuInput = dlg.locator('.el-select input').nth(2);
    await skuInput.click();
    await skuInput.fill('SKU-KB-87-RED');
    await page.locator('.el-select-dropdown:visible .el-select-dropdown__item').filter({ hasText: 'SKU-KB-87-RED' }).first().click();
    await dlg.locator('.el-input-number input').first().fill('30');
    await page.waitForTimeout(600);
    const dlgText30 = await dlg.innerText();
    if (!dlgText30.includes('可用') || !dlgText30.includes('预计剩余')) {
      throw new Error(`Expected live stock preview (可用/预计剩余) in sales dialog, got: ${dlgText30}`);
    }
    await dlg.locator('.el-input-number input').first().fill('9999');
    await page.waitForTimeout(400);
    const dlgText80 = await dlg.innerText();
    if (!dlgText80.includes('缺 ')) {
      throw new Error(`Expected shortage warning (缺 ) in sales dialog for qty 9999, got: ${dlgText80}`);
    }
    await shot(page, 'r3-sales-stock-preview.png');
    await dlg.getByRole('button', { name: '取消' }).click();

    // Open Edit on the 101-SKU order
    await page.waitForTimeout(400);
    const row101 = page.locator('.el-table__body tbody tr').filter({ hasText: so101No }).first();
    await row101.waitFor({ state: 'visible', timeout: 10000 });
    await row101.getByRole('button', { name: '编辑' }).click();
    const editDlg = page.locator('.el-dialog:visible');
    await editDlg.waitFor({ state: 'visible', timeout: 10000 });
    await page.waitForTimeout(1500);
    await editDlg.evaluate((el) => { el.scrollTop = el.scrollHeight; });
    const editText = await editDlg.innerText();
    if (!editText.includes(`R3-${runTag}-SKU-101`)) {
      throw new Error(`Expected 101st SKU R3-${runTag}-SKU-101 to echo cleanly without truncation`);
    }
    await shot(page, 'r3-101-sku-edit.png');

    console.log('R3_PLAYWRIGHT_ALL_PASSED=true');
  } finally {
    await browser.close();
  }
}

main().catch((err) => {
  console.error('R3_PLAYWRIGHT_FAILED:', err);
  process.exit(1);
});
