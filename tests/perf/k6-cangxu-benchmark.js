import http from 'k6/http';
import { check, sleep } from 'k6';
import exec from 'k6/execution';
import { Counter, Trend } from 'k6/metrics';

const BASE_URL = __ENV.CANGXU_BASE_URL || 'http://127.0.0.1:18093';
const CLIENT_ID = 'e5cd7e4891bf95d1d19206ce24a7b32e';
const WH_HD_ID = '3000000000000000001';

const VUS = Number(__ENV.K6_VUS || 10);
const READ_DURATION = __ENV.K6_READ_DURATION || '15s';
const WRITE_ITERATIONS = Number(__ENV.K6_WRITE_ITERATIONS || 40);
const ORDER_ID_PREFIX = __ENV.K6_ORDER_ID_PREFIX || '529000000000000';
const ORDER_START_INDEX = Number(__ENV.K6_ORDER_START_INDEX || 1);

export const readDuration = new Trend('cangxu_read_duration', true);
export const writeDuration = new Trend('cangxu_write_duration', true);
export const approveSuccess = new Counter('cangxu_code_200');
export const err4091 = new Counter('cangxu_code_4091_status');
export const err4092 = new Counter('cangxu_code_4092_shortage');
export const err4093 = new Counter('cangxu_code_4093_conflict');
export const connectFailed = new Counter('cangxu_connect_failed');
export const otherErrors = new Counter('cangxu_other_errors');

export const options = {
  scenarios: {
    read_workload: {
      executor: 'constant-vus',
      vus: VUS,
      duration: READ_DURATION,
      gracefulStop: '5s',
      exec: 'readWorkload',
      startTime: '0s',
    },
    write_contention: {
      executor: 'shared-iterations',
      vus: VUS,
      iterations: WRITE_ITERATIONS,
      maxDuration: '30s',
      exec: 'writeContentionWorkload',
      startTime: '20s',
    },
  },
};

export function setup() {
  const res = http.post(
    `${BASE_URL}/auth/login`,
    JSON.stringify({
      clientId: CLIENT_ID,
      grantType: 'password',
      username: 'manager01',
      password: 'CangXu@2026',
    }),
    { headers: { 'Content-Type': 'application/json' } }
  );
  check(res, { 'login 200': (r) => r.status === 200 });
  const body = JSON.parse(res.body);
  if (!body || body.code !== 200 || !body.data || !body.data.access_token) {
    throw new Error(`Setup login failed: ${res.body}`);
  }
  return { token: body.data.access_token };
}

export function readWorkload(data) {
  if (__ITER === 0) {
    sleep(Math.random() * 0.15);
  }
  const headers = {
    Authorization: `Bearer ${data.token}`,
    clientid: CLIENT_ID,
  };
  const urls = [
    `${BASE_URL}/cangxu/inventory/stocks?warehouseId=${WH_HD_ID}&pageNum=1&pageSize=20`,
    `${BASE_URL}/cangxu/inventory/ledgers?warehouseId=${WH_HD_ID}&pageNum=1&pageSize=20`,
    `${BASE_URL}/cangxu/dashboard/overview`,
  ];
  const url = urls[__ITER % urls.length];
  const res = http.get(url, { headers });
  readDuration.add(res.timings.duration);
  if (res.status === 0) {
    connectFailed.add(1);
    return;
  }
  if (res.status !== 200) {
    otherErrors.add(1);
    return;
  }
  try {
    const b = JSON.parse(res.body);
    if (!b || b.code !== 200) {
      otherErrors.add(1);
    }
  } catch (e) {
    otherErrors.add(1);
  }
}

export function writeContentionWorkload(data) {
  if (__ITER === 0) {
    sleep(Math.random() * 0.15);
  }
  const seq = ORDER_START_INDEX + exec.scenario.iterationInTest;
  const orderId = `${ORDER_ID_PREFIX}${String(seq).padStart(4, '0')}`;
  const headers = {
    Authorization: `Bearer ${data.token}`,
    clientid: CLIENT_ID,
    'Content-Type': 'application/json',
    'X-Idempotency-Key': `k6-r2-approve-${orderId}`,
  };
  const res = http.post(`${BASE_URL}/cangxu/sales-orders/${orderId}/approve`, '{}', { headers });
  writeDuration.add(res.timings.duration);
  if (res.status === 0) {
    connectFailed.add(1);
    return;
  }
  if (res.status >= 500) {
    otherErrors.add(1);
    return;
  }
  try {
    const b = JSON.parse(res.body);
    if (b.code === 200) approveSuccess.add(1);
    else if (b.code === 4091) err4091.add(1);
    else if (b.code === 4092) err4092.add(1);
    else if (b.code === 4093) err4093.add(1);
    else otherErrors.add(1);
  } catch (e) {
    otherErrors.add(1);
  }
}
