<template>
  <div class="p-4">
    <el-card shadow="never">
      <div class="flex flex-wrap items-center justify-between gap-3 mb-4">
        <div class="flex items-center gap-2">
          <el-input v-model="query.keyword" placeholder="商品编码 / 名称 / 品牌" clearable class="!w-60" @keyup.enter="loadData" />
          <el-select v-model="query.categoryId" placeholder="全部分类" clearable class="!w-40" @change="loadData">
            <el-option v-for="c in categories" :key="c.id" :label="c.name" :value="c.id!" />
          </el-select>
          <el-select v-model="query.status" placeholder="全部状态" clearable class="!w-32" @change="loadData">
            <el-option label="正常" value="0" />
            <el-option label="停用" value="1" />
          </el-select>
          <el-button type="primary" @click="loadData">查询</el-button>
        </div>
        <el-button v-hasPermi="['cx:product:add']" type="primary" @click="openDialog()">新增商品</el-button>
      </div>

      <el-table v-loading="loading" :data="rows" border stripe>
        <el-table-column prop="code" label="商品编码" width="140" />
        <el-table-column prop="name" label="商品名称" min-width="200" />
        <el-table-column prop="categoryName" label="分类" width="120" />
        <el-table-column prop="brand" label="品牌" width="120" />
        <el-table-column prop="unit" label="单位" width="80" align="center" />
        <el-table-column label="SKU 数" width="90" align="center">
          <template #default="{ row }">{{ row.skus?.length || 0 }}</template>
        </el-table-column>
        <el-table-column prop="status" label="状态" width="90" align="center">
          <template #default="{ row }">
            <el-tag :type="row.status === '0' ? 'success' : 'info'">{{ row.status === '0' ? '正常' : '停用' }}</el-tag>
          </template>
        </el-table-column>
        <!-- @vue-generic {CxProduct} -->
        <el-table-column label="操作" width="210" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openDetail(row)">详情</el-button>
            <el-button v-hasPermi="['cx:product:edit']" link type="primary" @click="openDialog(row)">编辑</el-button>
            <el-button v-hasPermi="['cx:product:status']" link :type="row.status === '0' ? 'warning' : 'success'" @click="toggleStatus(row)">
              {{ row.status === '0' ? '停用' : '启用' }}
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

    <!-- 商品详情抽屉 -->
    <el-drawer v-model="detailVisible" :title="`商品详情 - ${detailRow?.name || ''}`" size="65%">
      <el-descriptions v-if="detailRow" :column="2" border class="mb-4">
        <el-descriptions-item label="商品编码">{{ detailRow.code }}</el-descriptions-item>
        <el-descriptions-item label="商品名称">{{ detailRow.name }}</el-descriptions-item>
        <el-descriptions-item label="分类">{{ detailRow.categoryName }}</el-descriptions-item>
        <el-descriptions-item label="品牌">{{ detailRow.brand || '-' }}</el-descriptions-item>
        <el-descriptions-item label="单位">{{ detailRow.unit }}</el-descriptions-item>
        <el-descriptions-item label="状态">{{ detailRow.status === '0' ? '正常' : '停用' }}</el-descriptions-item>
      </el-descriptions>

      <h4 class="font-semibold mb-2 text-[#1E3A5F]">规格 SKU 列表</h4>
      <el-table :data="detailRow?.skus || []" border stripe class="mb-4">
        <el-table-column prop="skuCode" label="SKU 编码" width="160" />
        <el-table-column prop="skuName" label="SKU 名称" min-width="180" />
        <el-table-column prop="specText" label="规格" min-width="160" />
        <el-table-column v-if="showPurchasePrice" prop="purchasePrice" label="参考采购价" width="120" align="right" />
        <el-table-column prop="salePrice" label="参考销售价" width="120" align="right" />
        <el-table-column prop="safetyStock" label="安全库存" width="100" align="center" />
      </el-table>

      <h4 class="font-semibold mb-2 text-[#0D9488]">分仓库存（已按授权范围过滤）</h4>
      <el-table :data="detailStocks" border stripe>
        <el-table-column prop="warehouseName" label="仓库" width="150" />
        <el-table-column prop="skuCode" label="SKU 编码" width="160" />
        <el-table-column prop="onHandQty" label="实物在库" width="100" align="right" />
        <el-table-column prop="reservedQty" label="已预占" width="100" align="right" />
        <el-table-column prop="availableQty" label="可用库存" width="100" align="right" />
      </el-table>
    </el-drawer>

    <!-- 新增/编辑商品弹窗 -->
    <el-dialog v-model="dialogVisible" :title="form.id ? '编辑商品与SKU' : '新增商品与SKU'" width="860px">
      <el-form ref="formRef" :model="form" :rules="rules" label-width="90px">
        <div class="grid grid-cols-2 gap-3">
          <el-form-item label="商品编码" prop="code">
            <el-input v-model="form.code" placeholder="如 PRD-KB-87" />
          </el-form-item>
          <el-form-item label="商品名称" prop="name">
            <el-input v-model="form.name" placeholder="如 仓序星辰 87 机械键盘" />
          </el-form-item>
          <el-form-item label="商品分类" prop="categoryId">
            <el-select v-model="form.categoryId" class="w-full">
              <el-option v-for="c in categories" :key="c.id" :label="c.name" :value="c.id!" />
            </el-select>
          </el-form-item>
          <el-form-item label="品牌">
            <el-input v-model="form.brand" />
          </el-form-item>
          <el-form-item label="计量单位">
            <el-input v-model="form.unit" placeholder="件" />
          </el-form-item>
          <el-form-item label="备注">
            <el-input v-model="form.remark" />
          </el-form-item>
        </div>

        <div class="flex items-center justify-between mt-3 mb-2">
          <span class="font-semibold text-[#1E3A5F]">SKU 规格明细</span>
          <el-button size="small" type="primary" plain @click="addSkuRow">添加 SKU 行</el-button>
        </div>

        <el-table :data="form.skus" border size="small">
          <el-table-column label="SKU 编码" width="150">
            <template #default="{ row }"><el-input v-model="row.skuCode" placeholder="SKU-..." /></template>
          </el-table-column>
          <el-table-column label="SKU 名称" min-width="160">
            <template #default="{ row }"><el-input v-model="row.skuName" /></template>
          </el-table-column>
          <el-table-column label="规格" width="140">
            <template #default="{ row }"><el-input v-model="row.specText" /></template>
          </el-table-column>
          <el-table-column label="采购价" width="110">
            <template #default="{ row }"><el-input-number v-model="row.purchasePrice" :min="0" :precision="2" :controls="false" class="!w-full" /></template>
          </el-table-column>
          <el-table-column label="销售价" width="110">
            <template #default="{ row }"><el-input-number v-model="row.salePrice" :min="0" :precision="2" :controls="false" class="!w-full" /></template>
          </el-table-column>
          <el-table-column label="安全库存" width="95">
            <template #default="{ row }"><el-input-number v-model="row.safetyStock" :min="0" :controls="false" class="!w-full" /></template>
          </el-table-column>
          <el-table-column label="操作" width="70" align="center">
            <template #default="{ $index }">
              <el-button v-if="!form.skus[$index].id && form.skus.length > 1" link type="danger" @click="form.skus.splice($index, 1)">删</el-button>
            </template>
          </el-table-column>
        </el-table>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="submitForm">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { ref, reactive, computed, onMounted } from 'vue';
import { ElMessage, type FormInstance } from 'element-plus';
import { useUserStore } from '@/store/modules/user';
import {
  pageProducts,
  getProductDetail,
  createProduct,
  updateProduct,
  changeProductStatus,
  listCategories,
  type CxProduct,
  type CxCategory
} from '@/api/cangxu/master';
import { listProductStocks, type InventoryStock } from '@/api/cangxu/inventory';

const loading = ref(false);
const saving = ref(false);
const rows = ref<CxProduct[]>([]);
const total = ref(0);
const categories = ref<CxCategory[]>([]);
const query = reactive({ keyword: '', categoryId: undefined as any, status: '', pageNum: 1, pageSize: 10 });

const userStore = useUserStore();
const detailVisible = ref(false);
const detailRow = ref<CxProduct | null>(null);
const detailStocks = ref<InventoryStock[]>([]);
const showPurchasePrice = computed(
  () =>
    (userStore.roles || []).some((r) => ['superadmin', 'admin', 'buyer', 'manager'].includes(r)) &&
    (detailRow.value?.skus || []).some((s) => s.purchasePrice !== null && s.purchasePrice !== undefined)
);

const dialogVisible = ref(false);
const formRef = ref<FormInstance>();
const form = reactive<CxProduct>({
  code: '',
  name: '',
  categoryId: undefined,
  brand: '',
  unit: '件',
  status: '0',
  remark: '',
  skus: []
});
const rules = {
  code: [{ required: true, message: '请输入商品编码', trigger: 'blur' }],
  name: [{ required: true, message: '请输入商品名称', trigger: 'blur' }],
  categoryId: [{ required: true, message: '请选择商品分类', trigger: 'change' }]
};

const loadData = async () => {
  loading.value = true;
  try {
    const [prodRes, catRes]: any[] = await Promise.all([pageProducts(query), listCategories({ status: '0' })]);
    rows.value = prodRes.data?.rows || [];
    total.value = prodRes.data?.total || 0;
    categories.value = catRes.data || [];
  } finally {
    loading.value = false;
  }
};

const openDetail = async (row: CxProduct) => {
  const [res, stockRes] = await Promise.all([getProductDetail(row.id!), listProductStocks(row.id!)]);
  detailRow.value = res.data;
  detailStocks.value = stockRes.data || [];
  detailVisible.value = true;
};

const addSkuRow = () => {
  form.skus.push({ skuCode: '', skuName: '', specText: '', purchasePrice: 0, salePrice: 0, safetyStock: 0, status: '0' });
};

const openDialog = async (row?: CxProduct) => {
  if (row?.id) {
    const res = await getProductDetail(row.id);
    Object.assign(form, JSON.parse(JSON.stringify(res.data)));
  } else {
    Object.assign(form, {
      id: undefined,
      code: '',
      name: '',
      categoryId: categories.value[0]?.id,
      brand: '',
      unit: '件',
      status: '0',
      remark: '',
      skus: [{ skuCode: '', skuName: '', specText: '', purchasePrice: 0, salePrice: 0, safetyStock: 0, status: '0' }]
    });
  }
  dialogVisible.value = true;
};

const submitForm = async () => {
  await formRef.value?.validate();
  saving.value = true;
  try {
    if (form.id) {
      await updateProduct(form.id, form);
    } else {
      await createProduct(form);
    }
    ElMessage.success('保存成功');
    dialogVisible.value = false;
    await loadData();
  } finally {
    saving.value = false;
  }
};

const toggleStatus = async (row: CxProduct) => {
  const next = row.status === '0' ? '1' : '0';
  await changeProductStatus(row.id!, next);
  ElMessage.success('状态已更新');
  await loadData();
};

onMounted(loadData);
</script>
