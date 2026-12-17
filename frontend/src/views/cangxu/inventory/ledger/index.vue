<template>
  <div class="p-4">
    <el-card shadow="never">
      <div class="flex flex-wrap items-center gap-2 mb-4">
        <el-select v-model="query.warehouseId" placeholder="全部授权仓库" clearable class="!w-44" @change="onFilterChange">
          <el-option v-for="w in warehouses" :key="w.id" :label="w.name" :value="w.id!" />
        </el-select>
        <el-input v-model="query.keyword" placeholder="SKU 编码 / 名称" clearable class="!w-48" @keyup.enter="onFilterChange" />
        <el-select v-model="query.actionType" placeholder="全部动作" clearable class="!w-36" @change="onFilterChange">
          <el-option label="采购入库" value="PURCHASE_IN" />
          <el-option label="销售预占" value="SALES_RESERVE" />
          <el-option label="取消释放" value="SALES_RELEASE" />
          <el-option label="销售出库" value="SALES_OUT" />
        </el-select>
        <el-input v-model="query.sourceOrderNo" placeholder="来源订单号" clearable class="!w-48" @keyup.enter="onFilterChange" />
        <el-button type="primary" @click="onFilterChange">查询</el-button>
      </div>

      <el-table v-loading="loading" :data="rows" border stripe>
        <el-table-column prop="warehouseName" label="仓库" width="120" />
        <!-- @vue-generic {StockLedger} -->
        <el-table-column prop="skuCode" label="SKU 编码" width="160">
          <template #default="{ row }">
            <el-button link type="primary" @click="goStock(row)">{{ row.skuCode }}</el-button>
          </template>
        </el-table-column>
        <el-table-column prop="balanceVersion" label="版本" width="70" align="center" />
        <el-table-column prop="actionType" label="动作" width="110" align="center">
          <template #default="{ row }">
            <el-tag :type="actionTag(row.actionType)">{{ actionLabel(row.actionType) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="在库变化 (前→增减→后)" width="170" align="center">
          <template #default="{ row }">{{ row.onHandBefore }} / {{ signed(row.onHandDelta) }} → {{ row.onHandAfter }}</template>
        </el-table-column>
        <el-table-column label="预占变化 (前→增减→后)" width="170" align="center">
          <template #default="{ row }">{{ row.reservedBefore }} / {{ signed(row.reservedDelta) }} → {{ row.reservedAfter }}</template>
        </el-table-column>
        <!-- @vue-generic {StockLedger} -->
        <el-table-column prop="sourceOrderNo" label="来源订单号" min-width="200">
          <template #default="{ row }">
            <div v-if="row.sourceOrderNo" class="flex items-center gap-1">
              <el-button link type="primary" @click="openOrderDetail(row)">{{ row.sourceOrderNo }}</el-button>
              <el-button link size="small" type="info" @click="copyText(row.sourceOrderNo)">复制</el-button>
            </div>
            <span v-else class="text-gray-400">-</span>
          </template>
        </el-table-column>
        <!-- @vue-generic {StockLedger} -->
        <el-table-column prop="sourceDocNo" label="收发单号" min-width="200">
          <template #default="{ row }">
            <div v-if="row.sourceDocNo" class="flex items-center gap-1">
              <el-button link type="primary" @click="openDocDetail(row)">{{ row.sourceDocNo }}</el-button>
              <el-button link size="small" type="info" @click="copyText(row.sourceDocNo)">复制</el-button>
            </div>
            <span v-else class="text-gray-400">-</span>
          </template>
        </el-table-column>
        <el-table-column prop="operatorName" label="操作人" width="100" />
        <el-table-column prop="occurredAt" label="发生时间" width="170" />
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

    <!-- 采购订单详情抽屉 -->
    <el-drawer v-model="poDrawerVisible" :title="`采购订单详情 - ${poDetail?.orderNo || ''}`" size="65%">
      <template v-if="poDetail">
        <el-descriptions :column="2" border class="mb-4">
          <el-descriptions-item label="采购单号">{{ poDetail.orderNo }}</el-descriptions-item>
          <el-descriptions-item label="状态">{{ poStatusLabel(poDetail.status) }}</el-descriptions-item>
          <el-descriptions-item label="入库仓库">{{ poDetail.warehouseName }}</el-descriptions-item>
          <el-descriptions-item label="供应商">{{ poDetail.supplierName }}</el-descriptions-item>
          <el-descriptions-item label="总件数">{{ poDetail.totalQty }}</el-descriptions-item>
          <el-descriptions-item v-if="canViewPurchaseCost" label="总金额">¥{{ formatMoney(poDetail.totalAmount) }}</el-descriptions-item>
        </el-descriptions>
        <el-table :data="poDetail.items || []" border stripe>
          <el-table-column prop="lineNo" label="行号" width="70" align="center" />
          <el-table-column prop="skuCode" label="SKU 编码" width="160" />
          <el-table-column prop="skuName" label="SKU 名称" min-width="180" />
          <el-table-column prop="qty" label="数量" width="90" align="right" />
          <el-table-column v-if="canViewPurchaseCost" prop="unitPrice" label="单价" width="110" align="right" />
          <el-table-column v-if="canViewPurchaseCost" prop="lineAmount" label="行金额" width="120" align="right" />
        </el-table>
      </template>
    </el-drawer>

    <!-- 销售订单详情抽屉 -->
    <el-drawer v-model="soDrawerVisible" :title="`销售订单详情 - ${soDetail?.orderNo || ''}`" size="65%">
      <template v-if="soDetail">
        <el-descriptions :column="2" border class="mb-4">
          <el-descriptions-item label="销售单号">{{ soDetail.orderNo }}</el-descriptions-item>
          <el-descriptions-item label="状态">{{ soStatusLabel(soDetail.status) }}</el-descriptions-item>
          <el-descriptions-item label="发货仓库">{{ soDetail.warehouseName }}</el-descriptions-item>
          <el-descriptions-item label="客户">{{ soDetail.customerName }}</el-descriptions-item>
          <el-descriptions-item label="总件数">{{ soDetail.totalQty }}</el-descriptions-item>
          <el-descriptions-item label="总金额">¥{{ formatMoney(soDetail.totalAmount) }}</el-descriptions-item>
        </el-descriptions>
        <el-table :data="soDetail.items || []" border stripe>
          <el-table-column prop="lineNo" label="行号" width="70" align="center" />
          <el-table-column prop="skuCode" label="SKU 编码" width="160" />
          <el-table-column prop="skuName" label="SKU 名称" min-width="180" />
          <el-table-column prop="qty" label="数量" width="90" align="right" />
          <el-table-column prop="unitPrice" label="单价" width="110" align="right" />
          <el-table-column prop="lineAmount" label="行金额" width="120" align="right" />
        </el-table>
      </template>
    </el-drawer>

    <!-- 收发单详情抽屉 -->
    <el-drawer v-model="docDrawerVisible" :title="docTitle" size="60%">
      <template v-if="docDetail">
        <el-descriptions :column="2" border class="mb-4">
          <el-descriptions-item label="收发单号">{{ docDetail.receiptNo || docDetail.deliveryNo }}</el-descriptions-item>
          <el-descriptions-item label="来源订单">{{ docDetail.purchaseOrderNo || docDetail.salesOrderNo }}</el-descriptions-item>
          <el-descriptions-item label="仓库">{{ docDetail.warehouseName }}</el-descriptions-item>
          <el-descriptions-item label="往来单位">{{ docDetail.supplierName || docDetail.customerName }}</el-descriptions-item>
          <el-descriptions-item label="经办人">{{ docDetail.operatorName }}</el-descriptions-item>
          <el-descriptions-item label="发生时间">{{ docDetail.receiveTime || docDetail.deliverTime }}</el-descriptions-item>
          <el-descriptions-item label="总件数">{{ docDetail.totalQty }}</el-descriptions-item>
          <el-descriptions-item v-if="docDetail.deliveryNo || canViewPurchaseCost" label="总金额">
            ¥{{ formatMoney(docDetail.totalAmount) }}
          </el-descriptions-item>
        </el-descriptions>
        <el-table :data="docDetail.items || []" border stripe>
          <el-table-column prop="skuCode" label="SKU 编码" width="160" />
          <el-table-column prop="skuName" label="SKU 名称" min-width="180" />
          <el-table-column prop="qty" label="数量" width="100" align="right" />
          <el-table-column v-if="docDetail.deliveryNo || canViewPurchaseCost" prop="unitPrice" label="单价" width="110" align="right" />
          <el-table-column v-if="docDetail.deliveryNo || canViewPurchaseCost" prop="lineAmount" label="行金额" width="120" align="right" />
        </el-table>
      </template>
    </el-drawer>
  </div>
</template>

<script setup lang="ts">
import { ref, reactive, computed, watch, onMounted, onActivated } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { ElMessage } from 'element-plus';
import { useUserStore } from '@/store/modules/user';
import { listWarehouses, type CxWarehouse } from '@/api/cangxu/master';
import { pageStockLedgers, type StockLedger } from '@/api/cangxu/inventory';
import { getPurchaseOrderDetail, pagePurchaseReceipts, getPurchaseReceiptDetail } from '@/api/cangxu/purchase';
import { getSalesOrderDetail, pageSalesDeliveries, getSalesDeliveryDetail } from '@/api/cangxu/sales';

const route = useRoute();
const router = useRouter();
const userStore = useUserStore();
const canViewPurchaseCost = computed(() =>
  (userStore.roles || []).some((r) => ['superadmin', 'admin', 'buyer', 'manager'].includes(r))
);

const loading = ref(false);
const rows = ref<StockLedger[]>([]);
const total = ref(0);
const warehouses = ref<CxWarehouse[]>([]);
const query = reactive({ warehouseId: undefined as any, keyword: '', actionType: '', sourceOrderNo: '', pageNum: 1, pageSize: 10 });

const poDrawerVisible = ref(false);
const poDetail = ref<any>(null);
const soDrawerVisible = ref(false);
const soDetail = ref<any>(null);
const docDrawerVisible = ref(false);
const docTitle = ref('');
const docDetail = ref<any>(null);

const signed = (n: number) => (n > 0 ? `+${n}` : `${n}`);
const formatMoney = (v: any) =>
  Number(v || 0).toLocaleString('zh-CN', { minimumFractionDigits: 2, maximumFractionDigits: 2 });
const actionLabel = (a: string) =>
  ({ PURCHASE_IN: '采购入库', SALES_RESERVE: '销售预占', SALES_RELEASE: '取消释放', SALES_OUT: '销售出库' }[a] || a);
const actionTag = (a: string): any =>
  ({ PURCHASE_IN: 'success', SALES_RESERVE: 'warning', SALES_RELEASE: 'info', SALES_OUT: 'danger' }[a] || 'info');
const poStatusLabel = (s?: string) =>
  ({ DRAFT: '草稿', PENDING_APPROVAL: '待审核', PENDING_RECEIPT: '待入库', COMPLETED: '已完成', CANCELLED: '已取消' }[s || ''] || s || '');
const soStatusLabel = (s?: string) =>
  ({ DRAFT: '草稿', PENDING_APPROVAL: '待审核', PENDING_DELIVERY: '待出库', COMPLETED: '已完成', CANCELLED: '已取消' }[s || ''] || s || '');

const copyText = async (text: string) => {
  try {
    await navigator.clipboard.writeText(text);
    ElMessage.success(`已复制 ${text}`);
  } catch {
    ElMessage.info(text);
  }
};

const goStock = (row: StockLedger) => {
  router.push({
    path: '/inventory/stock',
    query: { warehouseId: String(row.warehouseId), keyword: row.skuCode }
  });
};

const openOrderDetail = async (row: StockLedger) => {
  if (!row.sourceOrderId) {
    ElMessage.warning('该流水缺少来源订单 ID，无法追溯');
    return;
  }
  const orderId = String(row.sourceOrderId);
  try {
    if (row.sourceOrderType === 'PURCHASE_ORDER') {
      const res: any = await getPurchaseOrderDetail(orderId);
      if (!res?.data) {
        ElMessage.warning('未找到对应的采购订单或历史单据已缺失');
        return;
      }
      poDetail.value = res.data;
      poDrawerVisible.value = true;
    } else if (row.sourceOrderType === 'SALES_ORDER') {
      const res: any = await getSalesOrderDetail(orderId);
      if (!res?.data) {
        ElMessage.warning('未找到对应的销售订单或历史单据已缺失');
        return;
      }
      soDetail.value = res.data;
      soDrawerVisible.value = true;
    } else {
      ElMessage.warning(`暂不支持追溯单据类型：${row.sourceOrderType}`);
    }
  } catch (e: any) {
    ElMessage.error(e?.message || '无权限或单据不存在');
  }
};

const openDocDetail = async (row: StockLedger) => {
  if (!row.sourceDocNo) {
    ElMessage.warning('该动作不生成独立收发单');
    return;
  }
  try {
    if (row.sourceOrderType === 'PURCHASE_ORDER') {
      const listRes: any = await pagePurchaseReceipts({ warehouseId: String(row.warehouseId), receiptNo: row.sourceDocNo, pageNum: 1, pageSize: 5 });
      const matched = (listRes?.data?.rows || []).find((r: any) => r.receiptNo === row.sourceDocNo) || listRes?.data?.rows?.[0];
      if (!matched) {
        ElMessage.warning(`未找到采购入库单：${row.sourceDocNo}`);
        return;
      }
      const detailRes: any = await getPurchaseReceiptDetail(String(matched.id));
      docDetail.value = detailRes.data;
      docTitle.value = `采购入库单详情 - ${row.sourceDocNo}`;
      docDrawerVisible.value = true;
    } else if (row.sourceOrderType === 'SALES_ORDER') {
      const listRes: any = await pageSalesDeliveries({ warehouseId: String(row.warehouseId), deliveryNo: row.sourceDocNo, pageNum: 1, pageSize: 5 });
      const matched = (listRes?.data?.rows || []).find((d: any) => d.deliveryNo === row.sourceDocNo) || listRes?.data?.rows?.[0];
      if (!matched) {
        ElMessage.warning(`未找到销售出库单：${row.sourceDocNo}`);
        return;
      }
      const detailRes: any = await getSalesDeliveryDetail(String(matched.id));
      docDetail.value = detailRes.data;
      docTitle.value = `销售出库单详情 - ${row.sourceDocNo}`;
      docDrawerVisible.value = true;
    }
  } catch (e: any) {
    ElMessage.error(e?.message || '无权限或收发单据不存在');
  }
};

const syncFromRoute = () => {
  const q = route.query;
  query.warehouseId = q.warehouseId ? String(q.warehouseId) : undefined;
  query.keyword = q.keyword ? String(q.keyword) : '';
  query.actionType = q.actionType ? String(q.actionType) : '';
  query.sourceOrderNo = q.sourceOrderNo ? String(q.sourceOrderNo) : '';
  query.pageNum = 1;
};

const onFilterChange = () => {
  query.pageNum = 1;
  loadData();
};

const loadData = async () => {
  loading.value = true;
  try {
    const res: any = await pageStockLedgers(query);
    rows.value = res.data?.rows || [];
    total.value = res.data?.total || 0;
  } finally {
    loading.value = false;
  }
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
