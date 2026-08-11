<template>
  <div class="tab-pane">
    <div class="table-filter-bar">
      <span style="font-weight: 600; color: #0f172a;">管理系统用户配置</span>
      <el-button type="primary" size="small" style="margin-left: auto;" @click="openAddModal">
        新增管理员账号
      </el-button>
    </div>

    <el-table :data="admins" border stripe v-loading="loading" style="width: 100%; margin-top: 16px;">
      <el-table-column prop="id" label="ID" width="80" align="center" />
      <el-table-column prop="username" label="登录账号" width="160">
        <template #default="scope">
          <span style="font-weight: 600; color: #0f172a;">{{ scope.row.username }}</span>
        </template>
      </el-table-column>
      <el-table-column prop="nickname" label="管理员姓名" width="160" />
      <el-table-column label="登录密码" width="140">
        <template #default="scope">
          <code style="background-color: #f1f5f9; padding: 2px 6px; border-radius: 4px; color: #dc2626; font-weight: bold;">
            {{ scope.row.password }}
          </code>
        </template>
      </el-table-column>
      <el-table-column label="所属角色" width="160" align="center">
        <template #default="scope">
          <el-tag :type="scope.row.roleCode === 'SUPER_ADMIN' ? 'danger' : 'info'" effect="light">
            {{ scope.row.roleName || scope.row.roleCode }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="账号状态" width="100" align="center">
        <template #default="scope">
          <el-tag :type="scope.row.status === 1 ? 'success' : 'danger'" effect="light">
            {{ scope.row.status === 1 ? '正常' : '已禁用' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="createdTime" label="创建时间" min-width="170" />
      <el-table-column label="操作" width="180" fixed="right" align="center">
        <template #default="scope">
          <el-button size="small" type="primary" link @click="openEditModal(scope.row)">
            编辑
          </el-button>
          <el-button 
            v-if="scope.row.username !== 'admin'"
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

    <!-- 新建/编辑管理员 Dialog -->
    <el-dialog v-model="showModal" :title="isEdit ? '编辑管理员账号' : '新建管理员账号'" width="480px">
      <el-form :model="userForm" label-width="110px">
        <el-form-item label="登录账号">
          <el-input v-model="userForm.username" :disabled="isEdit" placeholder="请输入管理员登录账号" />
        </el-form-item>
        <el-form-item label="登录密码">
          <el-input v-model="userForm.password" type="password" show-password placeholder="请输入新密码" />
        </el-form-item>
        <el-form-item label="管理员姓名">
          <el-input v-model="userForm.nickname" placeholder="请输入姓名" />
        </el-form-item>
        <el-form-item label="分配角色">
          <el-select v-model="userForm.role" placeholder="选择权限角色" style="width: 100%;">
            <el-option 
              v-for="r in roleOptions" 
              :key="r.roleCode" 
              :label="r.roleName + ' (' + r.roleCode + ')'" 
              :value="r.roleCode" 
            />
          </el-select>
        </el-form-item>
        <el-form-item label="账号状态" v-if="isEdit">
          <el-radio-group v-model="userForm.status">
            <el-radio :label="1">正常</el-radio>
            <el-radio :label="0">禁用</el-radio>
          </el-radio-group>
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

const admins = ref([]);
const roleOptions = ref([]);
const loading = ref(false);

const showModal = ref(false);
const isEdit = ref(false);
const submitLoading = ref(false);

const userForm = reactive({
  id: null,
  username: '',
  password: '',
  nickname: '',
  role: 'AUDITOR',
  status: 1
});

const fetchAdminUsers = async () => {
  loading.value = true;
  try {
    const res = await api.get('/api/admin/rbac/admin-users');
    loading.value = false;
    if (res.data.success) {
      admins.value = res.data.users;
    }
  } catch (e) {
    loading.value = false;
  }
};

const fetchRoles = async () => {
  try {
    const res = await api.get('/api/admin/rbac/roles');
    if (res.data.success) {
      roleOptions.value = res.data.roles;
    }
  } catch (e) {}
};

const openAddModal = () => {
  isEdit.value = false;
  userForm.id = null;
  userForm.username = '';
  userForm.password = '';
  userForm.nickname = '';
  userForm.role = 'AUDITOR';
  userForm.status = 1;
  showModal.value = true;
};

const openEditModal = (row) => {
  isEdit.value = true;
  userForm.id = row.id;
  userForm.username = row.username;
  userForm.password = row.password;
  userForm.nickname = row.nickname;
  userForm.role = row.roleCode;
  userForm.status = row.status;
  showModal.value = true;
};

const submitSave = async () => {
  if (!userForm.username) {
    ElMessage.warning('账号不能为空');
    return;
  }
  submitLoading.value = true;
  try {
    const res = await api.post('/api/admin/rbac/admin-users/save', userForm);
    submitLoading.value = false;
    if (res.data.success) {
      ElMessage.success(res.data.message);
      showModal.value = false;
      fetchAdminUsers();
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
    await ElMessageBox.confirm('确定要删除该管理员账号吗？', '提示', {
      confirmButtonText: '删除',
      cancelButtonText: '取消',
      type: 'warning'
    });
    const res = await api.delete(`/api/admin/rbac/admin-users/${id}`);
    if (res.data.success) {
      ElMessage.success(res.data.message);
      fetchAdminUsers();
    } else {
      ElMessage.error(res.data.message);
    }
  } catch (e) {}
};

onMounted(() => {
  fetchAdminUsers();
  fetchRoles();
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
