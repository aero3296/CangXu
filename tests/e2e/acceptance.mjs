import { chromium } from 'playwright-core';
import fs from 'node:fs';
import path from 'node:path';

const BASE_URL = process.env.E2E_BASE_URL || 'http://127.0.0.1:18091';
const SHOT_DIR = 'E:/Dev/Projects/CangXu/previews/screenshots';
const VIDEO_DIR = 'E:/Dev/Temp/CangXu-r2-e2e-video';

fs.mkdirSync(SHOT_DIR, { recursive: true });
fs.mkdirSync(VIDEO_DIR, { recursive: true });

const shot = async (page, name) => {
  await page.waitForTimeout(500);
  await page.screenshot({ path: path.join(SHOT_DIR, name), fullPage: false });
  console.log(`[SHOT] ${name}`);
};

const login = async (page, username, password) => {
  await page.goto(`${BASE_URL}/login`, { waitUntil: 'networkidle' });
  await page.locator('input[placeholder*="账号"], input[placeholder*="Username"], input[type="text"]').first().fill(username);
  await page.locator('input[type="password"]').first().fill(password);
  await page.locator('button.submit-button, button:has-text("登 录"), button:has-text("登录")').first().click();
  await page.waitForURL((u) => !u.pathname.includes('/login'), { timeout: 15000 });
  await page.waitForLoadState('networkidle');
  await page.waitForTimeout(600);
};

const logout = async (page) => {
  await page.evaluate(() => {
    localStorage.clear();
    sessionStorage.clear();
  });
  await page.goto(`${BASE_URL}/login`, { waitUntil: 'networkidle' });
};

const readOrderNos = async (page) => {
  const rows = page.locator('.el-table__body tbody tr');
  const cnt = await rows.count();
  const list = [];
  for (let i = 0; i < cnt; i++) {
    const no = (await rows.nth(i).locator('td').first().innerText()).trim();
    if (no) list.push(no);
  }
  return list;
};

const rowByOrderNo = (page, orderNo) =>
  page.locator('.el-table__body tbody tr').filter({ hasText: orderNo }).first();

const createSalesOrderUI = async (page, qty, skuKeyword = 'SKU-KB-87-RED') => {
  const before = new Set(await readOrderNos(page));
  await page.getByRole('button', { name: '新建销售单' }).click();
  const dialog = page.locator('.el-dialog:visible');
  await dialog.waitFor({ state: 'visible' });

  // 远程搜索 SKU（验证远程搜索而非全量本地加载）
  const skuInput = dialog.locator('.el-select input').nth(2);
  await skuInput.click();
  await skuInput.fill(skuKeyword);
  await page.locator('.el-select-dropdown:visible .el-select-dropdown__item').filter({ hasText: skuKeyword }).first().click();

  await dialog.locator('.el-input-number input').first().fill(String(qty));
  await dialog.getByRole('button', { name: '保存草稿' }).click();
  await dialog.waitFor({ state: 'hidden', timeout: 10000 });
  await page.waitForTimeout(400);

  const after = await readOrderNos(page);
  const createdNo = after.find((no) => !before.has(no));
  if (!createdNo) throw new Error('未能识别新建销售单号');
  return createdNo;
};

const assertStockTriple = async (page, whName, skuCode, expOnHand, expReserved, expAvailable) => {
  await page.goto(`${BASE_URL}/inventory/stock`, { waitUntil: 'networkidle' });
  const row = page.locator('.el-table__body tbody tr')
    .filter({ hasText: whName })
    .filter({ hasText: skuCode })
    .first();
  await row.waitFor({ state: 'visible', timeout: 10000 });
  const cells = row.locator('td');
  const onHand = Number((await cells.nth(4).innerText()).trim());
  const reserved = Number((await cells.nth(5).innerText()).trim());
  const available = Number((await cells.nth(6).innerText()).trim());
  console.log(`[E2E] Stock ${whName} / ${skuCode} => onHand=${onHand}, reserved=${reserved}, available=${available}`);
  if (onHand !== expOnHand || reserved !== expReserved || available !== expAvailable) {
    throw new Error(`库存断言失败: 期望 (${expOnHand}/${expReserved}/${expAvailable})，实际 (${onHand}/${reserved}/${available})`);
  }
};

const run = async () => {
  const browser = await chromium.launch({
    executablePath: 'C:\\Program Files\\Google\\Chrome\\Application\\chrome.exe',
    headless: true,
    args: ['--no-sandbox', '--disable-gpu']
  });

  const context = await browser.newContext({
    viewport: { width: 1440, height: 900 },
    recordVideo: { dir: VIDEO_DIR, size: { width: 1440, height: 900 } }
  });
  const page = await context.newPage();

  try {
    // 1. 登录 admin -> 工作台初始状态
    await login(page, 'admin', 'admin123');
    await page.waitForSelector('text=仓序（CangXu）经营工作台');
    await shot(page, '01-dashboard-initial.png');

    // 2. 商品管理
    await page.goto(`${BASE_URL}/product/list`, { waitUntil: 'networkidle' });
    await page.waitForSelector('text=仓序星辰 87 机械键盘');
    await shot(page, '02-master-products.png');

    // 3. 采购订单：建单 100 -> 提交 -> 审核 -> 收货（按捕获单号定位）
    await page.goto(`${BASE_URL}/purchase/order`, { waitUntil: 'networkidle' });
    const poBefore = new Set(await readOrderNos(page));
    await page.getByRole('button', { name: '新建采购单' }).click();
    const poDialog = page.locator('.el-dialog:visible');
    await poDialog.waitFor({ state: 'visible' });
    const poSkuInput = poDialog.locator('.el-select input').nth(2);
    await poSkuInput.click();
    await poSkuInput.fill('SKU-KB-87-RED');
    await page.locator('.el-select-dropdown:visible .el-select-dropdown__item').filter({ hasText: 'SKU-KB-87-RED' }).first().click();
    await poDialog.locator('.el-input-number input').first().fill('100');
    await poDialog.getByRole('button', { name: '保存草稿' }).click();
    await poDialog.waitFor({ state: 'hidden', timeout: 10000 });
    await page.waitForTimeout(400);

    const poNo = (await readOrderNos(page)).find((no) => !poBefore.has(no));
    if (!poNo) throw new Error('未能识别新建采购单号');
    console.log(`[E2E] Created PO: ${poNo}`);

    await rowByOrderNo(page, poNo).getByRole('button', { name: '提交' }).click();
    await page.waitForTimeout(500);
    await rowByOrderNo(page, poNo).getByRole('button', { name: '审核' }).click();
    await page.locator('.el-message-box__btns .el-button--primary').click();
    await page.waitForTimeout(500);
    await rowByOrderNo(page, poNo).getByRole('button', { name: '确认收货' }).click();
    await page.locator('.el-message-box__btns .el-button--primary').click();
    await rowByOrderNo(page, poNo).locator('text=已完成').waitFor({ state: 'visible', timeout: 10000 });
    await shot(page, '03-purchase-completed.png');

    // 4. 销售订单 A(30), B(50), C(30)（全部按实际单号定位）
    await page.goto(`${BASE_URL}/sales/order`, { waitUntil: 'networkidle' });
    const soA = await createSalesOrderUI(page, 30);
    await rowByOrderNo(page, soA).getByRole('button', { name: '提交' }).click();
    await page.waitForTimeout(400);

    const soB = await createSalesOrderUI(page, 50);
    await rowByOrderNo(page, soB).getByRole('button', { name: '提交' }).click();
    await page.waitForTimeout(400);

    const soC = await createSalesOrderUI(page, 30);
    await rowByOrderNo(page, soC).getByRole('button', { name: '提交' }).click();
    await page.waitForTimeout(400);
    console.log(`[E2E] Created SOs: A=${soA}, B=${soB}, C=${soC}`);

    // 审核 A 与 B
    await rowByOrderNo(page, soA).getByRole('button', { name: '审核预占' }).click();
    await page.locator('.el-message-box__btns .el-button--primary').click();
    await rowByOrderNo(page, soA).locator('text=待出库').waitFor({ state: 'visible', timeout: 8000 });

    await rowByOrderNo(page, soB).getByRole('button', { name: '审核预占' }).click();
    await page.locator('.el-message-box__btns .el-button--primary').click();
    await rowByOrderNo(page, soB).locator('text=待出库').waitFor({ state: 'visible', timeout: 8000 });

    // 尝试审核 C -> 严格断言提示可用库存不足且缺 10，C 仍待审核
    await rowByOrderNo(page, soC).getByRole('button', { name: '审核预占' }).click();
    await page.locator('.el-message-box__btns .el-button--primary').click();
    const errAlert = page.locator('.el-message--error, .el-notification').last();
    await errAlert.waitFor({ state: 'visible', timeout: 8000 });
    const errText = await errAlert.innerText();
    if (!errText.includes('可用库存不足') || !errText.includes('SKU-KB-87-RED') || !errText.includes('缺 10')) {
      throw new Error(`C单拦截提示不符合预期: ${errText}`);
    }
    await rowByOrderNo(page, soC).locator('text=待审核').waitFor({ state: 'visible', timeout: 5000 });
    await shot(page, '04-sales-shortage-blocked.png');

    // 校验 100 / 80 / 20
    await assertStockTriple(page, '华东中心仓', 'SKU-KB-87-RED', 100, 80, 20);

    // 5. A 确认发货 -> B 取消释放
    await page.goto(`${BASE_URL}/sales/order`, { waitUntil: 'networkidle' });
    await rowByOrderNo(page, soA).getByRole('button', { name: '确认发货' }).click();
    await page.locator('.el-message-box__btns .el-button--primary').click();
    await rowByOrderNo(page, soA).locator('text=已完成').waitFor({ state: 'visible', timeout: 8000 });

    await rowByOrderNo(page, soB).getByRole('button', { name: '取消' }).click();
    await page.locator('.el-message-box__btns .el-button--primary').click();
    await rowByOrderNo(page, soB).locator('text=已取消').waitFor({ state: 'visible', timeout: 8000 });
    await shot(page, '05-sales-orders-final.png');

    // 6. 严格断言最终库存 70 / 0 / 70、流水、独立对账、工作台
    await assertStockTriple(page, '华东中心仓', 'SKU-KB-87-RED', 70, 0, 70);
    await shot(page, '06-inventory-stock-70-0-70.png');

    await page.goto(`${BASE_URL}/inventory/ledger`, { waitUntil: 'networkidle' });
    await page.locator('.el-table__body').locator('text=采购入库').first().waitFor({ state: 'visible' });
    await shot(page, '07-stock-ledger.png');

    await page.goto(`${BASE_URL}/inventory/reconcile`, { waitUntil: 'networkidle' });
    await page.getByRole('button', { name: '执行独立对账' }).click();
    await page.waitForSelector('text=账实一致', { timeout: 10000 });
    await shot(page, '08-reconcile-balanced.png');

    await page.goto(`${BASE_URL}/dashboard`, { waitUntil: 'networkidle' });
    await page.waitForSelector('text=仓序（CangXu）经营工作台');
    await shot(page, '09-dashboard-after-demo.png');

    // 7. 普通角色验证：keeper_hd 打开采购订单页面无 403 且隐藏金额列；keeper_hn 跨仓隔离
    await logout(page);
    await login(page, 'keeper_hd', 'CangXu@2026');
    await page.goto(`${BASE_URL}/purchase/order`, { waitUntil: 'networkidle' });
    const poHeader = await page.locator('.el-table__header-wrapper').innerText();
    if (poHeader.includes('总金额')) {
      throw new Error('仓管员 keeper_hd 不应看到采购总金额列');
    }

    await logout(page);
    await login(page, 'keeper_hn', 'CangXu@2026');
    await page.goto(`${BASE_URL}/inventory/stock`, { waitUntil: 'networkidle' });
    await page.waitForTimeout(600);
    const bodyText = await page.locator('body').innerText();
    if (bodyText.includes('华东中心仓')) {
      throw new Error('Cross-warehouse leak detected for keeper_hn!');
    }
    await shot(page, '10-keeper-hn-isolated.png');

    console.log('E2E_ACCEPTANCE_PASSED');
  } finally {
    const video = page.video();
    await context.close();
    if (video) {
      const vp = await video.path();
      console.log('VIDEO_PATH=' + vp);
    }
    await browser.close();
  }
};

run().catch((err) => {
  console.error(err);
  process.exit(1);
});
