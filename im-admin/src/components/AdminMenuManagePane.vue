<template>
  <div class="tab-pane">
    <div class="table-filter-bar">
      <span style="font-weight: 600; color: #0f172a;">控制台菜单与权限节点管理</span>
      <el-button type="primary" size="small" style="margin-left: auto;" @click="openAddModal(0)">
        新增根菜单
      </el-button>
    </div>

    <el-table 
      :data="menuTree" 
      row-key="id" 
      border 
      stripe 
      default-expand-all 
      v-loading="loading" 
      style="width: 100%; margin-top: 16px;"
    >
      <el-table-column prop="title" label="菜单/节点名称" min-width="220">
        <template #default="scope">
          <span style="font-weight: 600; color: #0f172a;">{{ scope.row.title }}</span>
        </template>
      </el-table-column>
      <el-table-column prop="path" label="前端路由 Path" width="220">
        <template #default="scope">
          <code>{{ scope.row.path || '-' }}</code>
        </template>
      </el-table-column>
      <el-table-column prop="permCode" label="权限标识 (Perm Code)" width="200">
        <template #default="scope">
          <el-tag type="info" size="small" effect="plain">{{ scope.row.permCode || '-' }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="sortOrder" label="排序号" width="100" align="center" />
      <el-table-column label="操作" width="220" fixed="right" align="center">
        <template #default="scope">
          <el-button size="small" type="primary" link @click="openAddModal(scope.row.id)">
            添加子节点
          </el-button>
          <el-button size="small" type="warning" link @click="openEditModal(scope.row)">
            编辑
          </el-button>
          <el-button size="small" type="danger" link @click="handleDelete(scope.row.id)">
            删除
          </el-button>
        </template>
      </el-table-column>
    </el-table>

    <!-- 新建/编辑菜单 Dialog -->
    <el-dialog v-model="showModal" :title="isEdit ? '编辑菜单节点' : '新增菜单节点'" width="500px">
      <el-form :model="menuForm" label-width="110px">
        <el-form-item label="父节点 ID">
          <el-input-number v-model="menuForm.parentId" :min="0" />
        </el-form-item>
        <el-form-item label="菜单名称">
          <el-input v-model="menuForm.title" placeholder="例如: 智能风控" />
        </el-form-item>
        <el-form-item label="路由 Path">
          <el-input v-model="menuForm.path" placeholder="例如: /risk/rules" />
        </el-form-item>
        <el-form-item label="权限标识">
          <el-input v-model="menuForm.permCode" placeholder="例如: risk:rule:view" />
        </el-form-item>
        <el-form-item label="排序权重">
          <el-input-number v-model="menuForm.sortOrder" :min="0" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="showModal = false">取消</el-button>
        <el-button type="primary" :loading="submitLoading" @click="submitSave">确认保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, reactive, onMounted } from 'vue';
import { ElMessage, ElMessageBox } from 'element-plus';
import api from '../services/adminApi';

const menuTree = ref([]);
const loading = ref(false);

const showModal = ref(false);
const isEdit = ref(false);
const submitLoading = ref(false);

const menuForm = reactive({
  id: null,
  parentId: 0,
  title: '',
  path: '',
  permCode: '',
  sortOrder: 1
});

const fetchMenus = async () => {
  loading.value = true;
  try {
    const res = await api.get('/api/admin/rbac/menus');
    loading.value = false;
    if (res.data.success) {
      menuTree.value = res.data.menus;
    }
  } catch (e) {
    loading.value = false;
  }
};

const openAddModal = (parentId) => {
  isEdit.value = false;
  menuForm.id = null;
  menuForm.parentId = parentId;
  menuForm.title = '';
  menuForm.path = '';
  menuForm.permCode = '';
  menuForm.sortOrder = 1;
  showModal.value = true;
};

const openEditModal = (row) => {
  isEdit.value = true;
  menuForm.id = row.id;
  menuForm.parentId = row.parentId;
  menuForm.title = row.title;
  menuForm.path = row.path;
  menuForm.permCode = row.permCode;
  menuForm.sortOrder = row.sortOrder;
  showModal.value = true;
};

const submitSave = async () => {
  if (!menuForm.title) {
    ElMessage.warning('菜单名称不能为空');
    return;
  }
  submitLoading.value = true;
  try {
    const res = await api.post('/api/admin/rbac/menus/save', menuForm);
    submitLoading.value = false;
    if (res.data.success) {
      ElMessage.success(res.data.message);
      showModal.value = false;
      fetchMenus();
    } else {
      ElMessage.error(res.data.message);
    }
  } catch (e) {
    submitLoading.value = false;
    ElMessage.error('保存失败');
  }
};

const handleDelete = async (id) => {
  try {
    await ElMessageBox.confirm('确定要删除该菜单节点及其下属所有子节点吗？', '提示', {
      confirmButtonText: '删除',
      cancelButtonText: '取消',
      type: 'warning'
    });
    const res = await api.delete(`/api/admin/rbac/menus/${id}`);
    if (res.data.success) {
      ElMessage.success(res.data.message);
      fetchMenus();
    } else {
      ElMessage.error(res.data.message);
    }
  } catch (e) {}
};

onMounted(() => {
  fetchMenus();
});
</script>

<style scoped>
.table-filter-bar {
  display: flex;
  align-items: center;
  background-color: #ffffff;
  padding: 14px 20px;
  border-radius: 8px;
  border: 1px solid #e2e8f0;
}
</style>
