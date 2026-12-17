<template>
  <div class="p-4 space-y-4">
    <el-card shadow="never">
      <div class="flex flex-wrap items-center justify-between gap-3">
        <div class="flex items-center gap-2">
          <el-select v-model="warehouseId" placeholder="全部授权仓库" clearable class="!w-44" @change="loadReport">
            <el-option v-for="w in warehouses" :key="w.id" :label="w.name" :value="w.id!" />
          </el-select>
          <el-button v-hasPermi="['cx:reconcile:run']" type="primary" :loading="loading" @click="runCheck">执行独立对账</el-button>
        </div>
        <el-tag type="info" effect="plain">只读一致性核验 · 发现差异仅定位输出，绝不自动改库</el-tag>
      </div>
    </el-card>

    <el-card v-if="report" shadow="never">
      <el-alert
        :title="report.balanced ? '对账通过：所有库存余额、有效预占与流水重放完全一致' : `发现 ${report.discrepancies.length} 处对账差异，请核查下方定位明细`"
        :type="report.balanced ? 'success' : 'error'"
        show-icon
        :closable="false"
        class="mb-4"
      />

      <el-descriptions :column="3" border class="mb-4">
        <el-descriptions-item label="核验范围">{{ report.warehouseScope }}</el-descriptions-item>
        <el-descriptions-item label="核验时间">{{ report.checkedAt }}</el-descriptions-item>
        <el-descriptions-item label="检查结果">
          <el-tag :type="report.balanced ? 'success' : 'danger'">{{ report.balanced ? '账实一致' : '存在差异' }}</el-tag>
        </el-descriptions-item>
        <el-descriptions-item label="库存行总数">{{ report.totalInventoryRows }}</el-descriptions-item>
        <el-descriptions-item label="一致行数">{{ report.matchedRows }}</el-descriptions-item>
        <el-descriptions-item label="差异行数">{{ report.discrepancyRows }}</el-descriptions-item>
      </el-descriptions>

      <h4 class="font-semibold mb-2 text-[#1E3A5F]">差异定位明细</h4>
      <el-table :data="report.discrepancies" border stripe empty-text="无差异，账实完全一致">
        <el-table-column prop="warehouseName" label="仓库" width="130" />
        <el-table-column prop="skuCode" label="SKU 编码" width="150" />
        <el-table-column prop="skuName" label="SKU 名称" min-width="170" />
        <el-table-column prop="issueType" label="异常类型" width="210" />
        <el-table-column prop="expectedValue" label="期望值" width="180" />
        <el-table-column prop="actualValue" label="实际值" width="180" />
        <el-table-column prop="detail" label="定位说明" min-width="220" />
      </el-table>
    </el-card>
  </div>
</template>

<script setup lang="ts">
import { ref, onMounted } from 'vue';
import { ElMessage } from 'element-plus';
import { listWarehouses, type CxWarehouse } from '@/api/cangxu/master';
import { getInventoryReconcile, runInventoryReconcile, type ReconcileReport } from '@/api/cangxu/dashboard';

const loading = ref(false);
const warehouses = ref<CxWarehouse[]>([]);
const warehouseId = ref<any>(undefined);
const report = ref<ReconcileReport | null>(null);

const loadReport = async () => {
  loading.value = true;
  try {
    const res = await getInventoryReconcile(warehouseId.value);
    report.value = res.data;
  } finally {
    loading.value = false;
  }
};

const runCheck = async () => {
  loading.value = true;
  try {
    const res = await runInventoryReconcile(warehouseId.value);
    report.value = res.data;
    ElMessage[report.value.balanced ? 'success' : 'warning'](
      report.value.balanced ? '对账完成，账实完全一致' : '对账完成，发现差异，请核查定位明细'
    );
  } finally {
    loading.value = false;
  }
};

onMounted(async () => {
  const whRes = await listWarehouses({ status: '0' });
  warehouses.value = whRes.data || [];
  await loadReport();
});
</script>
