<template>
  <div class="p-4">
    <el-card shadow="never">
      <div class="flex flex-wrap items-center gap-2 mb-4">
        <el-select v-model="query.warehouseId" placeholder="全部授权仓库" clearable class="!w-44" @change="loadData">
          <el-option v-for="w in warehouses" :key="w.id" :label="w.name" :value="w.id!" />
        </el-select>
        <el-input v-model="query.keyword" placeholder="SKU 编码 / 名称" clearable class="!w-56" @keyup.enter="loadData" />
        <el-checkbox v-model="query.lowStockOnly" @change="loadData">仅看低库存</el-checkbox>
        <el-button type="primary" @click="loadData">查询</el-button>
        <el-button type="info" plain @click="openReservations()">查看预占明细</el-button>
      </div>

      <el-table v-loading="loading" :data="rows" border stripe>
        <el-table-column prop="warehouseName" label="仓库" width="140" />
        <!-- @vue-generic {InventoryStock} -->
        <el-table-column prop="skuCode" label="SKU 编码" width="160">
          <template #default="{ row }">
            <el-button link type="primary" @click="goLedger(row)">{{ row.skuCode }}</el-button>
          </template>
        </el-table-column>
        <el-table-column prop="skuName" label="SKU 名称" min-width="200" />
        <el-table-column prop="specText" label="规格" min-width="150" show-overflow-tooltip />
        <el-table-column prop="onHandQty" label="实物在库" width="100" align="right" />
        <el-table-column prop="reservedQty" label="已预占" width="100" align="right" />
        <el-table-column prop="availableQty" label="可用库存" width="100" align="right">
          <template #default="{ row }">
            <span class="font-semibold" :class="row.lowStock ? 'text-red-600' : 'text-[#0D9488]'">{{ row.availableQty }}</span>
          </template>
        </el-table-column>
        <el-table-column prop="safetyStock" label="安全库存" width="95" align="right" />
        <el-table-column label="预警状态" width="110" align="center">
          <template #default="{ row }">
            <el-tag v-if="row.lowStock" type="danger">低库存预警</el-tag>
            <el-tag v-else type="success">正常</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="balanceVersion" label="余额版本" width="95" align="center" />
      </el-table>

      <div class="mt-4 flex justify-end">
        <el-pagination
          v-model:current-page="query.pageNum"
          v-model:page-size="query.pageSize"
          :total="total"
          layout="total, prev, pager, next"
          @current-change="loadData"
        />
      </div>
    </el-card>

    <el-drawer v-model="resDrawerVisible" title="库存预占明细" size="60%">
      <el-table :data="resRows" border stripe>
        <el-table-column prop="warehouseName" label="仓库" width="130" />
        <el-table-column prop="skuCode" label="SKU 编码" width="160" />
        <el-table-column prop="skuName" label="SKU 名称" min-width="180" />
        <el-table-column prop="reservedQty" label="预占数量" width="100" align="right" />
        <el-table-column prop="status" label="状态" width="100" align="center">
          <template #default="{ row }">
            <el-tag :type="resStatusTag(row.status)">{{ resStatusLabel(row.status) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="createTime" label="创建时间" width="170" />
      </el-table>
    </el-drawer>
  </div>
</template>

<script setup lang="ts">
import { ref, reactive, watch, onMounted, onActivated } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { listWarehouses, type CxWarehouse } from '@/api/cangxu/master';
import { pageInventoryStocks, pageStockReservations, type InventoryStock } from '@/api/cangxu/inventory';

const route = useRoute();
const router = useRouter();
const loading = ref(false);
const rows = ref<InventoryStock[]>([]);
const total = ref(0);
const warehouses = ref<CxWarehouse[]>([]);
const query = reactive({ warehouseId: undefined as any, keyword: '', lowStockOnly: false, pageNum: 1, pageSize: 10 });

const resStatusLabel = (s?: string) =>
  ({ ACTIVE: '已预占', RELEASED: '已释放', CONSUMED: '已出库' }[s || ''] || s || '');
const resStatusTag = (s?: string): any =>
  ({ ACTIVE: 'warning', RELEASED: 'info', CONSUMED: 'success' }[s || ''] || 'info');

const goLedger = (row: InventoryStock) => {
  router.push({
    path: '/inventory/ledger',
    query: { warehouseId: String(row.warehouseId), keyword: row.skuCode }
  });
};

const syncFromRoute = () => {
  const q = route.query;
  query.warehouseId = q.warehouseId ? String(q.warehouseId) : undefined;
  query.keyword = q.keyword ? String(q.keyword) : '';
  query.lowStockOnly = q.lowStockOnly === 'true' || q.lowStockOnly === '1';
  query.pageNum = 1;
};

const loadData = async () => {
  loading.value = true;
  try {
    const res: any = await pageInventoryStocks(query);
    rows.value = res.data?.rows || [];
    total.value = res.data?.total || 0;
  } finally {
    loading.value = false;
  }
};

const resDrawerVisible = ref(false);
const resRows = ref<any[]>([]);

const openReservations = async () => {
  const res: any = await pageStockReservations({ warehouseId: query.warehouseId, pageNum: 1, pageSize: 50 });
  resRows.value = res.data?.rows || [];
  resDrawerVisible.value = true;
};

watch(
  () => route.query,
  () => {
    syncFromRoute();
    loadData();
  }
);

onActivated(() => {
  syncFromRoute();
  loadData();
});

onMounted(async () => {
  const whRes = await listWarehouses({ status: '0' });
  warehouses.value = whRes.data || [];
  syncFromRoute();
  await loadData();
});
</script>
