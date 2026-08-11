<template>
  <div class="tab-pane">
    <div class="table-filter-bar">
      <span style="font-weight: 600; color: #0f172a;">控制台管理员账号配置</span>
      <el-button type="primary" size="small" style="margin-left: auto;" @click="showAddDialog = true">
        新建管理员
      </el-button>
    </div>

    <el-table :data="admins" border stripe v-loading="loading" style="width: 100%; margin-top: 16px;">
      <el-table-column prop="id" label="ID" width="80" align="center" />
      <el-table-column prop="username" label="管理员账号" width="180">
        <template #default="scope">
          <span style="font-weight: 600; color: #0f172a;">{{ scope.row.username }}</span>
        </template>
      </el-table-column>
      <el-table-column prop="nickname" label="管理员姓名/昵称" width="180" />
      <el-table-column label="角色类型" width="160" align="center">
        <template #default="scope">
          <el-tag :type="scope.row.role === 'SUPER_ADMIN' ? 'danger' : 'info'" effect="light">
            {{ scope.row.role === 'SUPER_ADMIN' ? '超级管理员' : (scope.row.role === 'AUDITOR' ? '风控审计员' : '运营专员') }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="账号状态" width="120" align="center">
        <template #default="scope">
          <el-tag :type="scope.row.status === 1 ? 'success' : 'danger'" effect="light">
            {{ scope.row.status === 1 ? '正常' : '已禁用' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="createdTime" label="创建时间" min-width="180" />
      <el-table-column label="操作" width="140" fixed="right" align="center">
        <template #default="scope">
          <el-button 
            v-if="scope.row.username !== 'admin'"
            size="small" 
            :type="scope.row.status === 1 ? 'danger' : 'success'"
            link
            @click="toggleStatus(scope.row.id, scope.row.status === 1 ? 0 : 1)"
          >
            {{ scope.row.status === 1 ? '禁用' : '启用' }}
          </el-button>
          <span v-else style="font-size: 12px; color: #94a3b8;">主账号</span>
        </template>
      </el-table-column>
    </el-table>

    <!-- 新建管理员 Dialog -->
    <el-dialog v-model="showAddDialog" title="新建控制台管理员账号" width="480px">
      <el-form :model="addForm" label-width="110px">
        <el-form-item label="登录账号">
          <el-input v-model="addForm.username" placeholder="请输入管理员登录账号" />
        </el-form-item>
        <el-form-item label="登录密码">
          <el-input v-model="addForm.password" type="password" show-password placeholder="请输入初始密码" />
        </el-form-item>
        <el-form-item label="管理员姓名">
          <el-input v-model="addForm.nickname" placeholder="请输入管理员姓名" />
        </el-form-item>
        <el-form-item label="分配角色">
          <el-select v-model="addForm.role" placeholder="选择权限角色" style="width: 100%;">
            <el-option label="超级管理员 (SUPER_ADMIN)" value="SUPER_ADMIN" />
            <el-option label="风控审计员 (AUDITOR)" value="AUDITOR" />
            <el-option label="运营留存专员 (RETENTION_OPERATOR)" value="RETENTION_OPERATOR" />
          </el-select>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="showAddDialog = false">取消</el-button>
        <el-button type="primary" :loading="submitLoading" @click="submitCreateAdmin">确认创建</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, reactive, onMounted } from 'vue';
import { ElMessage } from 'element-plus';
import api from '../services/adminApi';

const admins = ref([]);
const loading = ref(false);

const showAddDialog = ref(false);
const submitLoading = ref(false);
const addForm = reactive({
  username: '',
  password: '',
  nickname: '',
  role: 'AUDITOR'
});

const fetchAdminUsers = async () => {
  loading.value = true;
  try {
    const res = await api.get('/api/admin/system/admin-users');
    loading.value = false;
    if (res.data.success) {
      admins.value = res.data.admins;
    }
  } catch (e) {
    loading.value = false;
  }
};

const submitCreateAdmin = async () => {
  if (!addForm.username || !addForm.password) {
    ElMessage.warning('账号与密码不能为空');
    return;
  }
  submitLoading.value = true;
  try {
    const res = await api.post('/api/admin/system/create-admin', addForm);
    submitLoading.value = false;
    if (res.data.success) {
      ElMessage.success(res.data.message);
      showAddDialog.value = false;
      addForm.username = '';
      addForm.password = '';
      addForm.nickname = '';
      fetchAdminUsers();
    } else {
      ElMessage.error(res.data.message);
    }
  } catch (e) {
    submitLoading.value = false;
    ElMessage.error('创建失败');
  }
};

const toggleStatus = async (adminId, status) => {
  try {
    const res = await api.post(`/api/admin/system/toggle-admin-status?adminId=${adminId}&status=${status}`);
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
