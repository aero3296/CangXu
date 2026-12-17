<template>
  <div class="p-4 space-y-4">
    <!-- 顶部筛选栏 -->
    <el-card shadow="never">
      <div class="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h2 class="text-lg font-bold text-[#1E3A5F] m-0">仓序（CangXu）经营工作台</h2>
          <p class="text-xs text-gray-500 mt-1 mb-0">所有金额与库存件数均实时来自授权仓库的单据快照与库存余额</p>
        </div>
        <div class="flex flex-wrap items-center gap-2">
          <el-select v-model="warehouseId" placeholder="全部授权仓库" clearable class="!w-44" @change="loadData">
            <el-option v-for="w in warehouses" :key="w.id" :label="w.name" :value="w.id!" />
          </el-select>
          <el-date-picker
            v-model="dateRange"
            type="daterange"
            value-format="YYYY-MM-DD"
            range-separator="至"
            start-placeholder="开始日期"
            end-placeholder="结束日期"
            class="!w-64"
            @change="loadData"
          />
          <el-button type="primary" :loading="loading" @click="loadData">刷新</el-button>
        </div>
      </div>
    </el-card>

    <!-- 核心 KPI 卡片 -->
    <div class="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-4 gap-4">
      <el-card v-if="overview?.purchaseInAmount !== null && overview?.purchaseInAmount !== undefined" shadow="never">
        <div class="text-sm text-gray-500">采购入库金额</div>
        <div class="text-2xl font-bold text-[#1E3A5F] mt-2">¥{{ formatMoney(overview.purchaseInAmount) }}</div>
        <div class="text-xs text-gray-400 mt-1">按确认收货时间统计</div>
      </el-card>
      <el-card shadow="never">
        <div class="text-sm text-gray-500">销售出库金额</div>
        <div class="text-2xl font-bold text-[#0D9488] mt-2">¥{{ formatMoney(overview?.salesOutAmount) }}</div>
        <div class="text-xs text-gray-400 mt-1">按确认发货时间统计</div>
      </el-card>
      <el-card shadow="never">
        <div class="text-sm text-gray-500">库存总量（在库 / 预占 / 可用）</div>
        <div class="text-2xl font-bold text-[#1E3A5F] mt-2">
          {{ overview?.totalOnHandQty || 0 }}
          <span class="text-sm font-normal text-gray-500">
            / {{ overview?.totalReservedQty || 0 }} / <strong class="text-[#0D9488]">{{ overview?.totalAvailableQty || 0 }}</strong>
          </span>
        </div>
        <div class="text-xs text-gray-400 mt-1">实物在库 ≥ 已预占 ≥ 0</div>
      </el-card>
      <el-card shadow="never">
        <div class="text-sm text-gray-500">低库存预警 SKU</div>
        <div class="text-2xl font-bold mt-2" :class="(overview?.lowStockCount || 0) > 0 ? 'text-red-600' : 'text-[#0D9488]'">
          {{ overview?.lowStockCount || 0 }} 项
        </div>
        <div class="text-xs text-gray-400 mt-1">可用库存低于安全库存阈值</div>
      </el-card>
    </div>

    <!-- 待办入口 + 趋势图 -->
    <div class="grid grid-cols-1 lg:grid-cols-3 gap-4">
      <el-card shadow="never" class="lg:col-span-1">
        <template #header>
          <span class="font-semibold text-[#1E3A5F]">业务待办概览</span>
        </template>
        <div class="grid grid-cols-2 gap-3 mb-4">
          <div
            class="p-3 rounded bg-[#F4F6F9]"
            :class="canGoPurchase ? 'cursor-pointer hover:ring-1 hover:ring-[#1E3A5F]' : 'opacity-80 cursor-default'"
            @click="canGoPurchase && goTodoList('/purchase/order', 'PENDING_APPROVAL')"
          >
            <div class="text-xs text-gray-500">采购待审核</div>
            <div class="text-xl font-bold text-[#1E3A5F] mt-1">{{ overview?.pendingPurchaseApprovalCount || 0 }}</div>
          </div>
          <div
            class="p-3 rounded bg-[#F4F6F9]"
            :class="canGoPurchase ? 'cursor-pointer hover:ring-1 hover:ring-[#0D9488]' : 'opacity-80 cursor-default'"
            @click="canGoPurchase && goTodoList('/purchase/order', 'PENDING_RECEIPT')"
          >
            <div class="text-xs text-gray-500">采购待收货</div>
            <div class="text-xl font-bold text-[#0D9488] mt-1">{{ overview?.pendingPurchaseReceiptCount || 0 }}</div>
          </div>
          <div
            class="p-3 rounded bg-[#F4F6F9]"
            :class="canGoSales ? 'cursor-pointer hover:ring-1 hover:ring-[#1E3A5F]' : 'opacity-80 cursor-default'"
            @click="canGoSales && goTodoList('/sales/order', 'PENDING_APPROVAL')"
          >
            <div class="text-xs text-gray-500">销售待审核</div>
            <div class="text-xl font-bold text-[#1E3A5F] mt-1">{{ overview?.pendingSalesApprovalCount || 0 }}</div>
          </div>
          <div
            class="p-3 rounded bg-[#F4F6F9]"
            :class="canGoSales ? 'cursor-pointer hover:ring-1 hover:ring-[#0D9488]' : 'opacity-80 cursor-default'"
            @click="canGoSales && goTodoList('/sales/order', 'PENDING_DELIVERY')"
          >
            <div class="text-xs text-gray-500">销售待发货</div>
            <div class="text-xl font-bold text-[#0D9488] mt-1">{{ overview?.pendingSalesDeliveryCount || 0 }}</div>
          </div>
        </div>
        <el-table :data="overview?.todoItems || []" size="small" max-height="220" border>
          <el-table-column prop="orderNo" label="待办单号" min-width="150" show-overflow-tooltip>
            <template #default="{ row }">
              <el-button v-if="canOpenTodoRow(row)" link type="primary" size="small" @click="goTodoDetail(row)">{{ row.orderNo }}</el-button>
              <span v-else>{{ row.orderNo }}</span>
            </template>
          </el-table-column>
          <el-table-column prop="warehouseName" label="仓库" width="95" show-overflow-tooltip />
          <el-table-column prop="totalQty" label="件数" width="60" align="right" />
        </el-table>
      </el-card>

      <el-card shadow="never" class="lg:col-span-2">
        <template #header>
          <span class="font-semibold text-[#1E3A5F]">收发金额趋势</span>
        </template>
        <div ref="chartRef" class="w-full h-80"></div>
      </el-card>
    </div>

    <!-- 低库存预警列表 -->
    <el-card shadow="never">
      <template #header>
        <div class="flex items-center justify-between">
          <span class="font-semibold text-[#1E3A5F]">低库存预警明细</span>
          <el-button v-if="canGoInventory" link type="primary" @click="goLowStockList()">前往实时库存</el-button>
        </div>
      </template>
      <el-table :data="overview?.lowStockItems || []" border stripe>
        <el-table-column prop="warehouseName" label="仓库" width="140" />
        <el-table-column prop="skuCode" label="SKU 编码" width="160">
          <template #default="{ row }">
            <el-button v-if="canGoInventory" link type="primary" @click="goLowStockSku(row)">{{ row.skuCode }}</el-button>
            <span v-else>{{ row.skuCode }}</span>
          </template>
        </el-table-column>
        <el-table-column prop="skuName" label="SKU 名称" min-width="200" />
        <el-table-column prop="onHandQty" label="在库" width="90" align="right" />
        <el-table-column prop="reservedQty" label="已占" width="90" align="right" />
        <el-table-column prop="availableQty" label="可用" width="90" align="right">
          <template #default="{ row }"><span class="text-red-600 font-semibold">{{ row.availableQty }}</span></template>
        </el-table-column>
        <el-table-column prop="safetyStock" label="安全库存" width="100" align="right" />
        <el-table-column prop="gapQty" label="缺口" width="90" align="right">
          <template #default="{ row }"><el-tag type="danger">缺 {{ row.gapQty }}</el-tag></template>
        </el-table-column>
      </el-table>
    </el-card>
  </div>
</template>

<script setup lang="ts">
import { ref, computed, nextTick, onMounted, onBeforeUnmount } from 'vue';
import { useRouter } from 'vue-router';
import * as echarts from 'echarts';
import { useUserStore } from '@/store/modules/user';
import { listWarehouses, type CxWarehouse } from '@/api/cangxu/master';
import { getDashboardOverview, type DashboardOverview } from '@/api/cangxu/dashboard';

const router = useRouter();
const userStore = useUserStore();
const hasAnyPerm = (targets: string[]) => {
  const perms = userStore.permissions || [];
  return perms.includes('*:*:*') || targets.some((t) => perms.includes(t));
};
const canGoPurchase = computed(() => hasAnyPerm(['cx:purchase:list']));
const canGoSales = computed(() => hasAnyPerm(['cx:sales:list']));
const canGoInventory = computed(() => hasAnyPerm(['cx:inventory:list']));
const canOpenTodoRow = (row: any) =>
  row?.orderType === 'PURCHASE' ? hasAnyPerm(['cx:purchase:list', 'cx:purchase:query']) : hasAnyPerm(['cx:sales:list', 'cx:sales:query']);

const formatMoney = (v: any) =>
  Number(v || 0).toLocaleString('zh-CN', { minimumFractionDigits: 2, maximumFractionDigits: 2 });

const goTodoList = (path: string, status: string) => {
  const q: Record<string, string> = { status };
  if (warehouseId.value !== undefined && warehouseId.value !== null && warehouseId.value !== '') {
    q.warehouseId = String(warehouseId.value);
  }
  router.push({ path, query: q });
};

const goTodoDetail = (row: any) => {
  const path = row.orderType === 'PURCHASE' ? '/purchase/order' : '/sales/order';
  const q: Record<string, string> = {
    detailId: String(row.orderId),
    orderNo: String(row.orderNo || '')
  };
  if (row.warehouseId != null) {
    q.warehouseId = String(row.warehouseId);
  }
  router.push({ path, query: q });
};

const goLowStockList = () => {
  const q: Record<string, string> = { lowStockOnly: 'true' };
  if (warehouseId.value !== undefined && warehouseId.value !== null && warehouseId.value !== '') {
    q.warehouseId = String(warehouseId.value);
  }
  router.push({ path: '/inventory/stock', query: q });
};

const goLowStockSku = (row: any) => {
  router.push({
    path: '/inventory/stock',
    query: {
      warehouseId: row.warehouseId != null ? String(row.warehouseId) : undefined,
      keyword: row.skuCode,
      lowStockOnly: 'true'
    }
  });
};
const loading = ref(false);
const warehouses = ref<CxWarehouse[]>([]);
const warehouseId = ref<any>(undefined);
const dateRange = ref<string[]>([]);
const overview = ref<DashboardOverview | null>(null);
const chartRef = ref<HTMLElement | null>(null);
let chartInstance: echarts.ECharts | null = null;

const renderChart = () => {
  if (!chartRef.value || !overview.value) return;
  if (!chartInstance) {
    chartInstance = echarts.init(chartRef.value);
  }
  const series: any[] = [];
  if (overview.value.purchaseTrendAmounts) {
    series.push({
      name: '采购入库金额',
      type: 'bar',
      itemStyle: { color: '#1E3A5F' },
      data: overview.value.purchaseTrendAmounts
    });
  }
  series.push({
    name: '销售出库金额',
    type: 'line',
    smooth: true,
    itemStyle: { color: '#0D9488' },
    data: overview.value.salesTrendAmounts || []
  });

  chartInstance.setOption({
    tooltip: { trigger: 'axis' },
    legend: { top: 0 },
    grid: { left: 50, right: 20, top: 36, bottom: 28 },
    xAxis: { type: 'category', data: overview.value.trendDates || [] },
    yAxis: { type: 'value' },
    series
  });
};

const loadData = async () => {
  loading.value = true;
  try {
    const params: any = { warehouseId: warehouseId.value };
    if (dateRange.value?.length === 2) {
      params.startDate = dateRange.value[0];
      params.endDate = dateRange.value[1];
    }
    const res = await getDashboardOverview(params);
    overview.value = res.data;
    await nextTick();
    renderChart();
  } finally {
    loading.value = false;
  }
};

onMounted(async () => {
  const whRes = await listWarehouses({ status: '0' });
  warehouses.value = whRes.data || [];
  await loadData();
});

onBeforeUnmount(() => {
  chartInstance?.dispose();
});
</script>
