<template>
  <div class="p-4">
    <el-card shadow="never">
      <div class="flex flex-wrap items-center justify-between gap-3 mb-4">
        <div class="flex flex-wrap items-center gap-2">
          <el-select v-model="query.warehouseId" placeholder="全部授权仓库" clearable class="!w-44" @change="onFilterChange">
            <el-option v-for="w in warehouses" :key="w.id" :label="w.name" :value="w.id!" />
          </el-select>
          <el-select v-model="query.status" placeholder="全部状态" clearable class="!w-36" @change="onFilterChange">
            <el-option label="草稿" value="DRAFT" />
            <el-option label="待审核" value="PENDING_APPROVAL" />
            <el-option label="待入库" value="PENDING_RECEIPT" />
            <el-option label="已完成" value="COMPLETED" />
            <el-option label="已取消" value="CANCELLED" />
          </el-select>
          <el-input v-model="query.orderNo" placeholder="采购单号" clearable class="!w-52" @keyup.enter="onFilterChange" />
          <el-button type="primary" @click="onFilterChange">查询</el-button>
        </div>
        <el-button v-hasPermi="['cx:purchase:add']" type="primary" @click="openEditor()">新建采购单</el-button>
      </div>

      <el-table v-loading="loading" :data="rows" border stripe>
        <el-table-column prop="orderNo" label="采购单号" min-width="200">
          <template #default="{ row }">
            <div class="flex items-center gap-1">
              <span>{{ row.orderNo }}</span>
              <el-button link size="small" type="info" @click="copyText(row.orderNo)">复制</el-button>
            </div>
          </template>
        </el-table-column>
        <el-table-column prop="warehouseName" label="入库仓库" width="140" />
        <el-table-column prop="supplierName" label="供应商" min-width="180" />
        <el-table-column prop="totalQty" label="总件数" width="90" align="right" />
        <el-table-column v-if="canViewPurchaseCost" prop="totalAmount" label="总金额(元)" width="130" align="right">
          <template #default="{ row }">{{ formatMoney(row.totalAmount) }}</template>
        </el-table-column>
        <el-table-column prop="status" label="状态" width="110" align="center">
          <template #default="{ row }">
            <el-tag :type="statusTagType(row.status)">{{ statusLabel(row.status) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="createTime" label="创建时间" width="170" />
        <!-- @vue-generic {PurchaseOrder} -->
        <el-table-column label="操作" width="280" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openDetail(row.id)">详情</el-button>
            <el-button v-if="row.status === 'DRAFT'" v-hasPermi="['cx:purchase:edit']" link type="primary" @click="openEditor(row.id)">编辑</el-button>
            <el-button v-if="row.status === 'DRAFT'" v-hasPermi="['cx:purchase:submit']" link type="success" @click="handleSubmit(row)">提交</el-button>
            <el-button v-if="row.status === 'PENDING_APPROVAL'" v-hasPermi="['cx:purchase:approve']" link type="success" @click="handleApprove(row)">审核</el-button>
            <el-button v-if="row.status === 'PENDING_APPROVAL'" v-hasPermi="['cx:purchase:reject']" link type="warning" @click="handleReject(row)">驳回</el-button>
            <el-button v-if="row.status === 'PENDING_RECEIPT'" v-hasPermi="['cx:purchase:receive']" link type="primary" @click="handleReceive(row)">确认收货</el-button>
            <el-button
              v-if="['DRAFT', 'PENDING_APPROVAL', 'PENDING_RECEIPT'].includes(row.status)"
              v-hasPermi="['cx:purchase:cancel']"
              link
              type="danger"
              @click="handleCancel(row)"
            >
              取消
            </el-button>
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

    <!-- 新建/编辑采购单弹窗 -->
    <el-dialog v-model="editorVisible" :title="form.id ? '编辑采购草稿' : '新建采购订单'" width="860px">
      <el-form ref="formRef" :model="form" :rules="rules" label-width="90px">
        <div class="grid grid-cols-2 gap-3">
          <el-form-item label="入库仓库" prop="warehouseId">
            <el-select v-model="form.warehouseId" class="w-full" placeholder="请选择入库仓库">
              <el-option v-for="w in warehouses" :key="w.id" :label="w.name" :value="w.id!" />
            </el-select>
          </el-form-item>
          <el-form-item label="供应商" prop="supplierId">
            <el-select v-model="form.supplierId" class="w-full" placeholder="请选择供应商">
              <el-option v-for="s in suppliers" :key="s.id" :label="s.name" :value="s.id!" />
            </el-select>
          </el-form-item>
        </div>
        <el-form-item label="备注">
          <el-input v-model="form.remark" placeholder="选填" />
        </el-form-item>

        <div class="flex items-center justify-between mb-2">
          <span class="font-semibold text-[#1E3A5F]">采购明细（同一 SKU 不可重复，共 {{ form.items.length }} 行）</span>
          <el-button size="small" type="primary" plain @click="addItemRow">添加商品行</el-button>
        </div>
        <el-table :data="form.items" border size="small" max-height="380">
          <el-table-column label="SKU" min-width="260">
            <template #default="{ row }">
              <el-select
                v-model="row.skuId"
                filterable
                remote
                reserve-keyword
                :remote-method="handleSkuSearch"
                :loading="skuLoading"
                placeholder="输入 SKU/商品编码或名称搜索"
                class="w-full"
                @focus="ensureInitialSkus"
                @change="onSkuChange(row)"
              >
                <el-option v-for="sku in mergedSkuOptions(row.skuId)" :key="sku.id" :label="`${sku.skuCode} · ${sku.skuName}`" :value="sku.id!" />
                <template v-if="skuHasMore" #footer>
                  <div class="text-center py-1">
                    <el-button link type="primary" size="small" :loading="skuLoading" @click.stop="loadMoreSkus">
                      加载更多（已显示 {{ skus.length }} / {{ skuTotal }}）
                    </el-button>
                  </div>
                </template>
              </el-select>
            </template>
          </el-table-column>
          <el-table-column label="数量" width="120">
            <template #default="{ row }">
              <el-input-number v-model="row.qty" :min="1" :precision="0" :controls="false" class="!w-full" />
            </template>
          </el-table-column>
          <el-table-column label="采购单价" width="130">
            <template #default="{ row }">
              <el-input-number v-model="row.unitPrice" :min="0" :precision="2" :controls="false" class="!w-full" />
            </template>
          </el-table-column>
          <el-table-column label="行金额" width="120" align="right">
            <template #default="{ row }">{{ formatMoney((row.qty || 0) * (row.unitPrice || 0)) }}</template>
          </el-table-column>
          <el-table-column label="操作" width="70" align="center">
            <template #default="{ $index }">
              <el-button v-if="form.items.length > 1" link type="danger" @click="form.items.splice($index, 1)">删</el-button>
            </template>
          </el-table-column>
        </el-table>
        <div class="mt-3 text-right font-semibold text-[#1E3A5F]">
          合计件数：{{ draftTotalQty }} 件 ｜ 合计金额：¥{{ formatMoney(draftTotalAmount) }}
        </div>
      </el-form>
      <template #footer>
        <el-button @click="editorVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="saveDraft">保存草稿</el-button>
      </template>
    </el-dialog>

    <!-- 详情抽屉 -->
    <el-drawer v-model="detailVisible" :title="`采购订单详情 - ${detail?.orderNo || ''}`" size="70%" @close="onDetailClose">
      <template v-if="detail">
        <el-descriptions :column="2" border class="mb-4">
          <el-descriptions-item label="采购单号">{{ detail.orderNo }}</el-descriptions-item>
          <el-descriptions-item label="状态">
            <el-tag :type="statusTagType(detail.status)">{{ statusLabel(detail.status) }}</el-tag>
          </el-descriptions-item>
          <el-descriptions-item label="入库仓库">{{ detail.warehouseName }}</el-descriptions-item>
          <el-descriptions-item label="供应商">{{ detail.supplierName }}</el-descriptions-item>
          <el-descriptions-item label="总件数">{{ detail.totalQty }}</el-descriptions-item>
          <el-descriptions-item v-if="canViewPurchaseCost" label="总金额">¥{{ formatMoney(detail.totalAmount) }}</el-descriptions-item>
          <el-descriptions-item v-if="detail.rejectReason" label="驳回原因" :span="2">
            <span class="text-red-600">{{ detail.rejectReason }}</span>
          </el-descriptions-item>
        </el-descriptions>

        <h4 class="font-semibold mb-2 text-[#1E3A5F]">采购明细</h4>
        <el-table :data="detail.items || []" border stripe class="mb-4">
          <el-table-column prop="lineNo" label="行号" width="70" align="center" />
          <el-table-column prop="skuCode" label="SKU 编码" width="160" />
          <el-table-column prop="skuName" label="SKU 名称" min-width="180" />
          <el-table-column prop="qty" label="数量" width="90" align="right" />
          <el-table-column v-if="canViewPurchaseCost" prop="unitPrice" label="单价" width="110" align="right" />
          <el-table-column v-if="canViewPurchaseCost" prop="lineAmount" label="行金额" width="120" align="right" />
          <el-table-column label="库存追溯" width="140" align="center">
            <template #default="{ row }">
              <el-button link type="primary" size="small" @click="goStock(detail.warehouseId, row.skuCode)">查库存</el-button>
              <el-button link type="primary" size="small" @click="goLedger(detail.warehouseId, row.skuCode)">查流水</el-button>
            </template>
          </el-table-column>
        </el-table>

        <template v-if="detail.receipt">
          <h4 class="font-semibold mb-2 text-[#0D9488]">关联采购入库单</h4>
          <el-descriptions :column="2" border>
            <el-descriptions-item label="入库单号">{{ detail.receipt.receiptNo }}</el-descriptions-item>
            <el-descriptions-item label="收货人">{{ detail.receipt.operatorName }}</el-descriptions-item>
            <el-descriptions-item label="入库件数">{{ detail.receipt.totalQty }}</el-descriptions-item>
            <el-descriptions-item label="收货时间">{{ detail.receipt.receiveTime }}</el-descriptions-item>
          </el-descriptions>
        </template>
      </template>
    </el-drawer>
  </div>
</template>

<script setup lang="ts">
import { ref, reactive, computed, watch, onMounted, onActivated } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { ElMessage, ElMessageBox, type FormInstance } from 'element-plus';
import { useUserStore } from '@/store/modules/user';
import { listWarehouses, listSupplierOptions, searchSkus, type CxWarehouse, type PartyOption, type CxSku } from '@/api/cangxu/master';
import {
  pagePurchaseOrders,
  getPurchaseOrderDetail,
  createPurchaseOrder,
  updatePurchaseOrder,
  submitPurchaseOrder,
  approvePurchaseOrder,
  rejectPurchaseOrder,
  cancelPurchaseOrder,
  receivePurchaseOrder,
  type PurchaseOrder
} from '@/api/cangxu/purchase';

const route = useRoute();
const router = useRouter();
const userStore = useUserStore();
const canViewPurchaseCost = computed(() =>
  (userStore.roles || []).some((r) => ['superadmin', 'admin', 'buyer', 'manager'].includes(r))
);

const loading = ref(false);
const saving = ref(false);
const rows = ref<PurchaseOrder[]>([]);
const total = ref(0);
const warehouses = ref<CxWarehouse[]>([]);
const suppliers = ref<PartyOption[]>([]);
const skus = ref<CxSku[]>([]);
const skuLoading = ref(false);
const skuKeyword = ref('');
const skuPageNum = ref(1);
const skuTotal = ref(0);
const selectedSkuMap = reactive<Record<string, CxSku>>({});
let skuSearchTimer: ReturnType<typeof setTimeout> | null = null;
let skuSearchSeq = 0;
const skuHasMore = computed(() => skus.value.length < skuTotal.value);
const query = reactive({ warehouseId: undefined as any, status: '', orderNo: '', pageNum: 1, pageSize: 10 });

const editorVisible = ref(false);
const formRef = ref<FormInstance>();
const form = reactive<PurchaseOrder>({ warehouseId: undefined, supplierId: undefined, remark: '', items: [] });
const rules = {
  warehouseId: [{ required: true, message: '请选择仓库', trigger: 'change' }],
  supplierId: [{ required: true, message: '请选择供应商', trigger: 'change' }]
};

const detailVisible = ref(false);
const detail = ref<PurchaseOrder | null>(null);

const draftTotalQty = computed(() => form.items.reduce((s, i) => s + (i.qty || 0), 0));
const draftTotalAmount = computed(() => form.items.reduce((s, i) => s + (i.qty || 0) * (i.unitPrice || 0), 0));

const formatMoney = (v: any) =>
  Number(v || 0).toLocaleString('zh-CN', { minimumFractionDigits: 2, maximumFractionDigits: 2 });
const statusLabel = (s?: string) =>
  ({ DRAFT: '草稿', PENDING_APPROVAL: '待审核', PENDING_RECEIPT: '待入库', COMPLETED: '已完成', CANCELLED: '已取消' }[s || ''] || s || '');
const statusTagType = (s?: string): any =>
  ({ DRAFT: 'info', PENDING_APPROVAL: 'warning', PENDING_RECEIPT: '', COMPLETED: 'success', CANCELLED: 'danger' }[s || ''] || 'info');

const copyText = async (text: string) => {
  try {
    await navigator.clipboard.writeText(text);
    ElMessage.success(`已复制 ${text}`);
  } catch {
    ElMessage.info(text);
  }
};

const goStock = (warehouseId: any, skuCode: string) => {
  router.push({ path: '/inventory/stock', query: { warehouseId: String(warehouseId), keyword: skuCode } });
};

const goLedger = (warehouseId: any, skuCode: string) => {
  router.push({ path: '/inventory/ledger', query: { warehouseId: String(warehouseId), keyword: skuCode } });
};

const fetchSkuPage = async (keyword: string, pageNum: number, append: boolean) => {
  const seq = ++skuSearchSeq;
  skuLoading.value = true;
  try {
    const res: any = await searchSkus({ keyword: keyword || undefined, status: '0', pageNum, pageSize: 20 });
    if (seq !== skuSearchSeq) return;
    const pageRows: CxSku[] = res.data?.rows || [];
    skuTotal.value = res.data?.total || 0;
    skuPageNum.value = pageNum;
    if (append) {
      const existing = new Set(skus.value.map((s) => String(s.id)));
      skus.value = [...skus.value, ...pageRows.filter((s) => !existing.has(String(s.id)))];
    } else {
      skus.value = pageRows;
    }
    pageRows.forEach((s) => {
      if (s.id != null) selectedSkuMap[String(s.id)] = s;
    });
  } finally {
    if (seq === skuSearchSeq) skuLoading.value = false;
  }
};

const handleSkuSearch = (q: string) => {
  skuKeyword.value = q.trim();
  if (skuSearchTimer) clearTimeout(skuSearchTimer);
  skuSearchTimer = setTimeout(() => {
    fetchSkuPage(skuKeyword.value, 1, false);
  }, 250);
};

const loadMoreSkus = async () => {
  if (!skuHasMore.value || skuLoading.value) return;
  await fetchSkuPage(skuKeyword.value, skuPageNum.value + 1, true);
};

const ensureInitialSkus = () => {
  if (skus.value.length === 0 && !skuLoading.value) {
    fetchSkuPage('', 1, false);
  }
};

const mergedSkuOptions = (currentId?: string | number) => {
  const list = [...skus.value];
  if (currentId != null && currentId !== '') {
    const key = String(currentId);
    if (!list.some((s) => String(s.id) === key) && selectedSkuMap[key]) {
      list.unshift(selectedSkuMap[key]);
    }
  }
  return list;
};

const loadEditorOptions = async () => {
  const [whRes, supRes] = await Promise.all([listWarehouses({ status: '0' }), listSupplierOptions()]);
  warehouses.value = whRes.data || [];
  suppliers.value = supRes.data || [];
  await fetchSkuPage('', 1, false);
};

const loadData = async () => {
  loading.value = true;
  try {
    const res: any = await pagePurchaseOrders(query);
    rows.value = res.data?.rows || [];
    total.value = res.data?.total || 0;
  } finally {
    loading.value = false;
  }
};

const onFilterChange = () => {
  query.pageNum = 1;
  const q: Record<string, string> = {};
  if (query.warehouseId) q.warehouseId = String(query.warehouseId);
  if (query.status) q.status = query.status;
  if (query.orderNo) q.orderNo = query.orderNo;
  router.replace({ path: route.path, query: q });
  loadData();
};

const syncFromRoute = async () => {
  const q = route.query;
  query.warehouseId = q.warehouseId ? String(q.warehouseId) : undefined;
  query.status = q.status ? String(q.status) : '';
  query.orderNo = q.orderNo ? String(q.orderNo) : '';
  query.pageNum = 1;
  await loadData();
  if (q.detailId) {
    await openDetail(String(q.detailId));
  }
};

const onDetailClose = () => {
  if (route.query.detailId) {
    const nextQuery = { ...route.query };
    delete nextQuery.detailId;
    router.replace({ path: route.path, query: nextQuery });
  }
};

const addItemRow = () => {
  form.items.push({ skuId: '', qty: 1, unitPrice: 0 });
};

const onSkuChange = (row: any) => {
  const key = String(row.skuId);
  const found = selectedSkuMap[key] || skus.value.find((s) => String(s.id) === key);
  if (found) {
    selectedSkuMap[key] = found;
    if (found.purchasePrice != null) {
      row.unitPrice = Number(found.purchasePrice);
    }
  }
};

const openEditor = async (id?: string | number) => {
  skuKeyword.value = '';
  await loadEditorOptions();
  if (id) {
    const res = await getPurchaseOrderDetail(String(id));
    const items = res.data.items || [];
    items.forEach((i: any) => {
      if (i.skuId != null) {
        selectedSkuMap[String(i.skuId)] = {
          id: i.skuId,
          skuCode: i.skuCode,
          skuName: i.skuName,
          specText: i.specText,
          purchasePrice: i.unitPrice != null ? Number(i.unitPrice) : null,
          salePrice: 0,
          safetyStock: 0,
          status: '0'
        };
      }
    });
    const ids = items.map((i: any) => i.skuId).filter(Boolean);
    for (let i = 0; i < ids.length; i += 50) {
      const batch = ids.slice(i, i + 50);
      const echoRes: any = await searchSkus({ ids: batch.join(',') });
      (echoRes.data?.rows || []).forEach((s: CxSku) => {
        if (s.id != null) selectedSkuMap[String(s.id)] = s;
      });
    }
    Object.assign(form, {
      id: res.data.id,
      warehouseId: res.data.warehouseId,
      supplierId: res.data.supplierId,
      remark: res.data.remark,
      items: items.map((i: any) => ({ skuId: i.skuId, qty: i.qty, unitPrice: Number(i.unitPrice || 0) }))
    });
  } else {
    Object.assign(form, {
      id: undefined,
      warehouseId: warehouses.value[0]?.id,
      supplierId: suppliers.value[0]?.id,
      remark: '',
      items: [{ skuId: skus.value[0]?.id || '', qty: 10, unitPrice: Number(skus.value[0]?.purchasePrice || 0) }]
    });
  }
  editorVisible.value = true;
};

const saveDraft = async () => {
  await formRef.value?.validate();
  saving.value = true;
  try {
    if (form.id) await updatePurchaseOrder(form.id, form);
    else await createPurchaseOrder(form);
    ElMessage.success('草稿已保存');
    editorVisible.value = false;
    await loadData();
  } finally {
    saving.value = false;
  }
};

const openDetail = async (id: string | number) => {
  try {
    const res = await getPurchaseOrderDetail(String(id));
    detail.value = res.data;
    detailVisible.value = true;
  } catch (e: any) {
    ElMessage.error(e?.message || '无权限或采购订单不存在');
  }
};

const handleSubmit = async (row: PurchaseOrder) => {
  await submitPurchaseOrder(row.id!);
  ElMessage.success('已提交审核');
  await loadData();
};

const handleApprove = async (row: PurchaseOrder) => {
  await ElMessageBox.confirm(`确认审核通过采购订单 ${row.orderNo}？审核后待仓管收货。`, '确认审核');
  await approvePurchaseOrder(row.id!);
  ElMessage.success('审核通过');
  await loadData();
};

const handleReject = async (row: PurchaseOrder) => {
  const { value } = await ElMessageBox.prompt('请输入驳回原因', '驳回采购订单', { inputValidator: (v) => !!v?.trim() || '驳回原因不能为空' });
  await rejectPurchaseOrder(row.id!, value);
  ElMessage.success('已驳回至草稿');
  await loadData();
};

const handleCancel = async (row: PurchaseOrder) => {
  await ElMessageBox.confirm(`确认取消采购订单 ${row.orderNo}？`, '确认取消', { type: 'warning' });
  await cancelPurchaseOrder(row.id!);
  ElMessage.success('已取消');
  await loadData();
};

const handleReceive = async (row: PurchaseOrder) => {
  await ElMessageBox.confirm(`确认整单收货入库 ${row.orderNo}（共 ${row.totalQty} 件）？`, '整单确认收货', { type: 'warning' });
  const key = `po-receive-${row.id}-${Date.now()}-${Math.random().toString(36).slice(2, 8)}`;
  const res = await receivePurchaseOrder(row.id!, key);
  ElMessage.success(`收货完成，生成入库单 ${res.data?.receiptNo}`);
  await loadData();
};

watch(
  () => route.query,
  () => {
    syncFromRoute();
  }
);

onActivated(() => {
  syncFromRoute();
});

onMounted(async () => {
  const whRes = await listWarehouses({ status: '0' });
  warehouses.value = whRes.data || [];
  await syncFromRoute();
});
</script>
