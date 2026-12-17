<template>
  <div class="p-4">
    <el-card shadow="never">
      <div class="flex flex-wrap items-center gap-2 mb-4">
        <el-select v-model="query.warehouseId" placeholder="全部授权仓库" clearable class="!w-44" @change="loadData">
          <el-option v-for="w in warehouses" :key="w.id" :label="w.name" :value="w.id!" />
        </el-select>
        <el-input v-model="query.deliveryNo" placeholder="出库单号" clearable class="!w-48" @keyup.enter="loadData" />
        <el-input v-model="query.salesOrderNo" placeholder="来源销售单号" clearable class="!w-48" @keyup.enter="loadData" />
        <el-button type="primary" @click="loadData">查询</el-button>
      </div>

      <el-table v-loading="loading" :data="rows" border stripe>
        <el-table-column prop="deliveryNo" label="出库单号" width="190" />
        <el-table-column prop="salesOrderNo" label="来源销售单号" width="190" />
        <el-table-column prop="warehouseName" label="仓库" width="140" />
        <el-table-column prop="customerName" label="客户" min-width="180" />
        <el-table-column prop="totalQty" label="出库件数" width="100" align="right" />
        <el-table-column prop="totalAmount" label="出库金额" width="120" align="right" />
        <el-table-column prop="operatorName" label="发货人" width="110" />
        <el-table-column prop="deliverTime" label="发货时间" width="170" />
        <el-table-column label="操作" width="100" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openDetail(row.id)">详情</el-button>
          </template>
        </el-table-column>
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

    <el-drawer v-model="detailVisible" :title="`销售出库单 - ${detail?.deliveryNo || ''}`" size="60%">
      <template v-if="detail">
        <el-descriptions :column="2" border class="mb-4">
          <el-descriptions-item label="出库单号">{{ detail.deliveryNo }}</el-descriptions-item>
          <el-descriptions-item label="来源销售单">{{ detail.salesOrderNo }}</el-descriptions-item>
          <el-descriptions-item label="仓库">{{ detail.warehouseName }}</el-descriptions-item>
          <el-descriptions-item label="客户">{{ detail.customerName }}</el-descriptions-item>
          <el-descriptions-item label="发货人">{{ detail.operatorName }}</el-descriptions-item>
          <el-descriptions-item label="发货时间">{{ detail.deliverTime }}</el-descriptions-item>
        </el-descriptions>
        <el-table :data="detail.items || []" border stripe>
          <el-table-column prop="skuCode" label="SKU 编码" width="160" />
          <el-table-column prop="skuName" label="SKU 名称" min-width="180" />
          <el-table-column prop="qty" label="出库数量" width="100" align="right" />
          <el-table-column prop="unitPrice" label="单价" width="110" align="right" />
          <el-table-column prop="lineAmount" label="行金额" width="120" align="right" />
        </el-table>
      </template>
    </el-drawer>
  </div>
</template>

<script setup lang="ts">
import { ref, reactive, onMounted } from 'vue';
import { listWarehouses, type CxWarehouse } from '@/api/cangxu/master';
import { pageSalesDeliveries, getSalesDeliveryDetail, type SalesDelivery } from '@/api/cangxu/sales';

const loading = ref(false);
const rows = ref<SalesDelivery[]>([]);
const total = ref(0);
const warehouses = ref<CxWarehouse[]>([]);
const query = reactive({ warehouseId: undefined as any, deliveryNo: '', salesOrderNo: '', pageNum: 1, pageSize: 10 });

const detailVisible = ref(false);
const detail = ref<SalesDelivery | null>(null);

const loadData = async () => {
  loading.value = true;
  try {
    const res: any = await pageSalesDeliveries(query);
    rows.value = res.data?.rows || [];
    total.value = res.data?.total || 0;
  } finally {
    loading.value = false;
  }
};

const openDetail = async (id: string | number) => {
  const res = await getSalesDeliveryDetail(id);
  detail.value = res.data;
  detailVisible.value = true;
};

onMounted(async () => {
  const whRes = await listWarehouses({ status: '0' });
  warehouses.value = whRes.data || [];
  await loadData();
});
</script>
