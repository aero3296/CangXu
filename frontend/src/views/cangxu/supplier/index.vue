<template>
  <div class="p-4">
    <el-card shadow="never">
      <div class="flex flex-wrap items-center justify-between gap-3 mb-4">
        <div class="flex items-center gap-2">
          <el-input v-model="query.keyword" placeholder="供应商编码 / 名称" clearable class="!w-60" @keyup.enter="loadData" />
          <el-select v-model="query.status" placeholder="全部状态" clearable class="!w-32" @change="loadData">
            <el-option label="正常" value="0" />
            <el-option label="停用" value="1" />
          </el-select>
          <el-button type="primary" @click="loadData">查询</el-button>
        </div>
        <el-button v-hasPermi="['cx:supplier:add']" type="primary" @click="openDialog()">新增供应商</el-button>
      </div>

      <el-table v-loading="loading" :data="rows" border stripe>
        <el-table-column prop="code" label="供应商编码" width="150" />
        <el-table-column prop="name" label="供应商名称" min-width="200" />
        <el-table-column prop="contact" label="联系人" width="110" />
        <el-table-column prop="phone" label="联系电话" width="140" />
        <el-table-column prop="address" label="地址" min-width="200" show-overflow-tooltip />
        <el-table-column prop="status" label="状态" width="90" align="center">
          <template #default="{ row }">
            <el-tag :type="row.status === '0' ? 'success' : 'info'">{{ row.status === '0' ? '正常' : '停用' }}</el-tag>
          </template>
        </el-table-column>
        <!-- @vue-generic {CxParty} -->
        <el-table-column label="操作" width="160" fixed="right">
          <template #default="{ row }">
            <el-button v-hasPermi="['cx:supplier:edit']" link type="primary" @click="openDialog(row)">编辑</el-button>
            <el-button v-hasPermi="['cx:supplier:edit']" link :type="row.status === '0' ? 'warning' : 'success'" @click="toggleStatus(row)">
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

    <el-dialog v-model="dialogVisible" :title="form.id ? '编辑供应商' : '新增供应商'" width="520px">
      <el-form ref="formRef" :model="form" :rules="rules" label-width="95px">
        <el-form-item label="供应商编码" prop="code"><el-input v-model="form.code" /></el-form-item>
        <el-form-item label="供应商名称" prop="name"><el-input v-model="form.name" /></el-form-item>
        <el-form-item label="联系人"><el-input v-model="form.contact" /></el-form-item>
        <el-form-item label="联系电话"><el-input v-model="form.phone" /></el-form-item>
        <el-form-item label="地址"><el-input v-model="form.address" /></el-form-item>
        <el-form-item label="备注"><el-input v-model="form.remark" type="textarea" :rows="2" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="submitForm">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { ref, reactive, onMounted } from 'vue';
import { ElMessage, type FormInstance } from 'element-plus';
import { pageSuppliers, createSupplier, updateSupplier, changeSupplierStatus, type CxParty } from '@/api/cangxu/master';

const loading = ref(false);
const saving = ref(false);
const rows = ref<CxParty[]>([]);
const total = ref(0);
const query = reactive({ keyword: '', status: '', pageNum: 1, pageSize: 10 });

const dialogVisible = ref(false);
const formRef = ref<FormInstance>();
const form = reactive<CxParty>({ code: '', name: '', contact: '', phone: '', address: '', status: '0', remark: '' });
const rules = {
  code: [{ required: true, message: '请输入编码', trigger: 'blur' }],
  name: [{ required: true, message: '请输入名称', trigger: 'blur' }]
};

const loadData = async () => {
  loading.value = true;
  try {
    const res: any = await pageSuppliers(query);
    rows.value = res.data?.rows || [];
    total.value = res.data?.total || 0;
  } finally {
    loading.value = false;
  }
};

const openDialog = (row?: CxParty) => {
  Object.assign(form, row || { id: undefined, code: '', name: '', contact: '', phone: '', address: '', status: '0', remark: '' });
  dialogVisible.value = true;
};

const submitForm = async () => {
  await formRef.value?.validate();
  saving.value = true;
  try {
    if (form.id) await updateSupplier(form.id, form);
    else await createSupplier(form);
    ElMessage.success('保存成功');
    dialogVisible.value = false;
    await loadData();
  } finally {
    saving.value = false;
  }
};

const toggleStatus = async (row: CxParty) => {
  await changeSupplierStatus(row.id!, row.status === '0' ? '1' : '0');
  ElMessage.success('状态已更新');
  await loadData();
};

onMounted(loadData);
</script>
