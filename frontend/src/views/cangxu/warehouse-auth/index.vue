<template>
  <div class="p-4">
    <el-card shadow="never">
      <template #header>
        <div class="flex items-center justify-between">
          <span class="font-semibold text-[#1E3A5F]">用户仓库权限授权</span>
          <el-tag type="info" effect="plain">超级管理员默认拥有全部仓库权限</el-tag>
        </div>
      </template>

      <el-table v-loading="loading" :data="rows" border stripe>
        <el-table-column prop="userName" label="登录账号" width="150" />
        <el-table-column prop="nickName" label="姓名" width="140" />
        <el-table-column label="已授权仓库" min-width="260">
          <template #default="{ row }">
            <template v-if="row.userName === 'admin'">
              <el-tag type="success">全部仓库（超级管理员）</el-tag>
            </template>
            <template v-else-if="row.warehouseNames?.length">
              <el-tag v-for="name in row.warehouseNames" :key="name" class="mr-1">{{ name }}</el-tag>
            </template>
            <span v-else class="text-gray-400">未授权任何仓库</span>
          </template>
        </el-table-column>
        <!-- @vue-generic {UserWarehouseAuth} -->
        <el-table-column label="操作" width="140" fixed="right">
          <template #default="{ row }">
            <el-button
              v-if="row.userName !== 'admin'"
              v-hasPermi="['cx:warehouseAuth:edit']"
              link
              type="primary"
              @click="openAuthDialog(row)"
            >
              配置仓库
            </el-button>
          </template>
        </el-table-column>
      </el-table>
    </el-card>

    <el-dialog v-model="dialogVisible" :title="`配置仓库权限 - ${currentRow?.nickName || ''}`" width="460px">
      <el-checkbox-group v-model="selectedWarehouseIds" class="flex flex-col gap-2">
        <el-checkbox v-for="wh in warehouses" :key="wh.id" :value="wh.id">
          {{ wh.name }}（{{ wh.code }}）
        </el-checkbox>
      </el-checkbox-group>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="submitAuth">保存授权</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { ref, onMounted } from 'vue';
import { ElMessage } from 'element-plus';
import { listWarehouseAuths, saveWarehouseAuths, listWarehouses, type UserWarehouseAuth, type CxWarehouse } from '@/api/cangxu/master';

const loading = ref(false);
const saving = ref(false);
const rows = ref<UserWarehouseAuth[]>([]);
const warehouses = ref<CxWarehouse[]>([]);

const dialogVisible = ref(false);
const currentRow = ref<UserWarehouseAuth | null>(null);
const selectedWarehouseIds = ref<(string | number)[]>([]);

const loadData = async () => {
  loading.value = true;
  try {
    const [authRes, whRes] = await Promise.all([listWarehouseAuths(), listWarehouses({ status: '0' })]);
    rows.value = authRes.data || [];
    warehouses.value = whRes.data || [];
  } finally {
    loading.value = false;
  }
};

const openAuthDialog = (row: UserWarehouseAuth) => {
  currentRow.value = row;
  selectedWarehouseIds.value = [...(row.warehouseIds || [])];
  dialogVisible.value = true;
};

const submitAuth = async () => {
  if (!currentRow.value) return;
  saving.value = true;
  try {
    await saveWarehouseAuths({
      userId: currentRow.value.userId,
      warehouseIds: selectedWarehouseIds.value
    });
    ElMessage.success('仓库权限已更新');
    dialogVisible.value = false;
    await loadData();
  } finally {
    saving.value = false;
  }
};

onMounted(loadData);
</script>
