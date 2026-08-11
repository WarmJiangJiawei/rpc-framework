<template>
  <div class="tab-pane">
    <div class="table-filter-bar">
      <span style="font-weight: 600; color: #0f172a;">角色权限管理</span>
      <el-button type="primary" size="small" style="margin-left: auto;" @click="openAddModal">
        新增角色
      </el-button>
    </div>

    <el-table :data="roles" border stripe v-loading="loading" style="width: 100%; margin-top: 16px;">
      <el-table-column prop="id" label="ID" width="80" align="center" />
      <el-table-column prop="roleCode" label="角色编码" width="180">
        <template #default="scope">
          <code>{{ scope.row.roleCode }}</code>
        </template>
      </el-table-column>
      <el-table-column prop="roleName" label="角色名称" width="180">
        <template #default="scope">
          <span style="font-weight: 600; color: #0f172a;">{{ scope.row.roleName }}</span>
        </template>
      </el-table-column>
      <el-table-column prop="description" label="描述说明" min-width="260" />
      <el-table-column label="包含菜单节点" width="140" align="center">
        <template #default="scope">
          <el-tag type="success" effect="light">{{ (scope.row.menuIds || []).length }} 个节点</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="180" fixed="right" align="center">
        <template #default="scope">
          <el-button size="small" type="primary" link @click="openEditModal(scope.row)">
            编辑与授权
          </el-button>
          <el-button 
            v-if="scope.row.roleCode !== 'SUPER_ADMIN'"
            size="small" 
            type="danger" 
            link
            @click="handleDelete(scope.row.id)"
          >
            删除
          </el-button>
        </template>
      </el-table-column>
    </el-table>

    <!-- 新建/编辑角色及配置菜单 Dialog -->
    <el-dialog v-model="showModal" :title="isEdit ? '编辑角色与授权菜单' : '新增角色'" width="560px">
      <el-form :model="roleForm" label-width="110px">
        <el-form-item label="角色编码">
          <el-input v-model="roleForm.roleCode" :disabled="isEdit" placeholder="例如: FINANCE_AUDITOR" />
        </el-form-item>
        <el-form-item label="角色名称">
          <el-input v-model="roleForm.roleName" placeholder="例如: 财务审计专员" />
        </el-form-item>
        <el-form-item label="角色描述">
          <el-input v-model="roleForm.description" type="textarea" placeholder="说明该角色的业务与权限范围" />
        </el-form-item>
        <el-form-item label="分配菜单权限">
          <div style="border: 1px solid #e2e8f0; border-radius: 6px; padding: 10px; width: 100%; max-height: 240px; overflow-y: auto;">
            <el-tree
              ref="menuTreeRef"
              :data="menuTree"
              show-checkbox
              node-key="id"
              default-expand-all
              :props="{ label: 'title', children: 'children' }"
            />
          </div>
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
import { ref, reactive, onMounted, nextTick } from 'vue';
import { ElMessage, ElMessageBox } from 'element-plus';
import api from '../services/adminApi';

const roles = ref([]);
const menuTree = ref([]);
const menuTreeRef = ref(null);
const loading = ref(false);

const showModal = ref(false);
const isEdit = ref(false);
const submitLoading = ref(false);

const roleForm = reactive({
  id: null,
  roleCode: '',
  roleName: '',
  description: ''
});

const fetchRoles = async () => {
  loading.value = true;
  try {
    const res = await api.get('/api/admin/rbac/roles');
    loading.value = false;
    if (res.data.success) {
      roles.value = res.data.roles;
    }
  } catch (e) {
    loading.value = false;
  }
};

const fetchMenus = async () => {
  try {
    const res = await api.get('/api/admin/rbac/menus');
    if (res.data.success) {
      menuTree.value = res.data.menus;
    }
  } catch (e) {}
};

const openAddModal = () => {
  isEdit.value = false;
  roleForm.id = null;
  roleForm.roleCode = '';
  roleForm.roleName = '';
  roleForm.description = '';
  showModal.value = true;
  nextTick(() => {
    if (menuTreeRef.value) menuTreeRef.value.setCheckedKeys([]);
  });
};

const openEditModal = (row) => {
  isEdit.value = true;
  roleForm.id = row.id;
  roleForm.roleCode = row.roleCode;
  roleForm.roleName = row.roleName;
  roleForm.description = row.description;
  showModal.value = true;
  nextTick(() => {
    if (menuTreeRef.value) {
      menuTreeRef.value.setCheckedKeys(row.menuIds || []);
    }
  });
};

const submitSave = async () => {
  if (!roleForm.roleCode || !roleForm.roleName) {
    ElMessage.warning('角色编码与角色名称不能为空');
    return;
  }
  const checkedKeys = menuTreeRef.value ? menuTreeRef.value.getCheckedKeys() : [];
  submitLoading.value = true;
  try {
    const payload = {
      id: roleForm.id,
      roleCode: roleForm.roleCode,
      roleName: roleForm.roleName,
      description: roleForm.description,
      menuIds: checkedKeys
    };
    const res = await api.post('/api/admin/rbac/roles/save', payload);
    submitLoading.value = false;
    if (res.data.success) {
      ElMessage.success(res.data.message);
      showModal.value = false;
      fetchRoles();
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
    await ElMessageBox.confirm('确定要删除该角色及其权限配置吗？', '提示', {
      confirmButtonText: '删除',
      cancelButtonText: '取消',
      type: 'warning'
    });
    const res = await api.delete(`/api/admin/rbac/roles/${id}`);
    if (res.data.success) {
      ElMessage.success(res.data.message);
      fetchRoles();
    } else {
      ElMessage.error(res.data.message);
    }
  } catch (e) {}
};

onMounted(() => {
  fetchRoles();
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
