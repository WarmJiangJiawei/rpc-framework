<template>
  <div class="tab-pane">
    <div class="table-filter-bar">
      <el-input 
        v-model="searchQuery" 
        placeholder="输入 User ID 或昵称检索" 
        style="width: 280px;" 
        clearable 
        @clear="onSearch"
        @keyup.enter="onSearch"
      />
      <el-button type="primary" style="margin-left: 12px;" @click="onSearch">查询用户</el-button>
      
      <el-button type="success" style="margin-left: auto;" @click="openCreateUserModal">
        ➕ 新建 IM 登录用户
      </el-button>
    </div>

    <el-table :data="users" border stripe v-loading="loading" style="width: 100%; margin-top: 16px;">
      <el-table-column label="头像" width="70" align="center">
        <template #default="scope">
          <el-avatar 
            :src="scope.row.avatar || defaultAvatar(scope.row.user_id)" 
            shape="circle" 
            :size="34" 
            style="vertical-align: middle;"
          />
        </template>
      </el-table-column>
      <el-table-column prop="user_id" label="User ID (账号)" width="150" />
      <el-table-column label="用户昵称" width="150">
        <template #default="scope">
          <span style="font-weight: 600; color: #0f172a;">{{ scope.row.nickname || scope.row.user_id }}</span>
        </template>
      </el-table-column>
      <el-table-column label="在线状态" width="110" align="center">
        <template #default="scope">
          <el-tag :type="scope.row.online ? 'success' : 'info'" effect="light">
            {{ scope.row.online ? '● 在线' : '○ 离线' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="账号状态" width="100" align="center">
        <template #default="scope">
          <el-tag :type="scope.row.status === 1 ? 'success' : 'danger'" effect="light">
            {{ scope.row.status === 1 ? '正常' : '已冻结' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="好友数" width="80" align="center">
        <template #default="scope">
          <el-tag type="info" effect="light">{{ scope.row.friendCount }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="群组数" width="80" align="center">
        <template #default="scope">
          <el-tag type="warning" effect="light">{{ scope.row.groupCount }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="created_time" label="注册时间" min-width="160" />
      <el-table-column label="运维与治理操作" width="340" fixed="right">
        <template #default="scope">
          <el-button size="small" type="primary" plain @click="$emit('openDetail', scope.row.user_id)">
            详情
          </el-button>
          <el-button size="small" type="warning" plain @click="openEditUserModal(scope.row)">
            编辑
          </el-button>
          <el-button size="small" type="success" plain @click="openAddFriendModal(scope.row.user_id)">
            加好友
          </el-button>
          <el-button 
            v-if="scope.row.online"
            size="small" 
            type="warning" 
            plain 
            @click="handleKickOffline(scope.row.user_id)"
          >
            踢下线
          </el-button>
          <el-button 
            size="small" 
            :type="scope.row.status === 1 ? 'danger' : 'success'"
            plain
            @click="$emit('toggleStatus', scope.row.user_id, scope.row.status === 1 ? 0 : 1)"
          >
            {{ scope.row.status === 1 ? '冻结' : '解冻' }}
          </el-button>
        </template>
      </el-table-column>
    </el-table>

    <!-- 1. 新建 IM 登录用户 Dialog -->
    <el-dialog v-model="showCreateUserDialog" title="➕ 新建 IM 登录用户" width="500px">
      <el-form :model="createForm" label-width="110px">
        <el-form-item label="头像设置">
          <div style="display: flex; align-items: center; gap: 12px; flex-wrap: wrap;">
            <el-avatar 
              :src="createForm.avatar || defaultAvatar(createForm.userId || 'new')" 
              shape="circle" 
              :size="54" 
            />
            <el-button size="small" type="primary" plain @click="triggerAvatarUpload('create')">
              📁 上传图片至 MinIO
            </el-button>
            <el-button size="small" type="info" plain @click="createForm.avatar = defaultAvatar(createForm.userId || 'new')">
              🎲 随机生成图形
            </el-button>
            <input type="file" ref="createAvatarFileInput" style="display: none" accept="image/*" @change="handleAvatarFileSelected($event, 'create')" />
          </div>
        </el-form-item>
        <el-form-item label="User ID (账号)">
          <el-input v-model="createForm.userId" placeholder="例如: user03" />
        </el-form-item>
        <el-form-item label="登录密码">
          <el-input v-model="createForm.password" type="password" show-password placeholder="密码长度至少 6 位" />
        </el-form-item>
        <el-form-item label="用户昵称">
          <el-input v-model="createForm.nickname" placeholder="例如: 李四" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="showCreateUserDialog = false">取消</el-button>
        <el-button type="primary" :loading="submitLoading" @click="submitCreateUser">确认创建</el-button>
      </template>
    </el-dialog>

    <!-- 2. 编辑 IM 用户基础信息 Dialog -->
    <el-dialog v-model="showEditUserDialog" :title="'编辑 IM 用户 [' + editForm.userId + '] 基础档案'" width="500px">
      <el-form :model="editForm" label-width="110px">
        <el-form-item label="头像设置">
          <div style="display: flex; align-items: center; gap: 12px; flex-wrap: wrap;">
            <el-avatar 
              :src="editForm.avatar || defaultAvatar(editForm.userId)" 
              shape="circle" 
              :size="54" 
            />
            <el-button size="small" type="primary" plain @click="triggerAvatarUpload('edit')">
              📁 上传新头像至 MinIO
            </el-button>
            <el-button size="small" type="info" plain @click="editForm.avatar = defaultAvatar(editForm.userId)">
              🎲 随机换一个
            </el-button>
            <input type="file" ref="editAvatarFileInput" style="display: none" accept="image/*" @change="handleAvatarFileSelected($event, 'edit')" />
          </div>
        </el-form-item>
        <el-form-item label="User ID">
          <el-input v-model="editForm.userId" disabled />
        </el-form-item>
        <el-form-item label="用户昵称">
          <el-input v-model="editForm.nickname" placeholder="输入新昵称" />
        </el-form-item>
        <el-form-item label="重置新密码">
          <el-input v-model="editForm.password" type="password" show-password placeholder="不修改请留空" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="showEditUserDialog = false">取消</el-button>
        <el-button type="primary" :loading="submitLoading" @click="submitEditUser">保存修改</el-button>
      </template>
    </el-dialog>

    <!-- 3. 快捷给该用户添加好友 Dialog -->
    <el-dialog v-model="showAddFriendDialog" :title="'为用户 [' + currentUserId + '] 强制添加好友'" width="450px">
      <el-form :model="friendForm" label-width="110px">
        <el-form-item label="好友 User ID">
          <el-input v-model="friendForm.friendId" placeholder="输入要添加的好友 User ID (如: user02)" />
        </el-form-item>
        <el-form-item label="设置备注">
          <el-input v-model="friendForm.remark" placeholder="备注 (例如: 官方客服)" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="showAddFriendDialog = false">取消</el-button>
        <el-button type="primary" :loading="submitLoading" @click="submitAddFriend">确认添加</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, reactive } from 'vue';
import { ElMessage, ElMessageBox } from 'element-plus';
import api from '../services/adminApi';

const props = defineProps({
  users: {
    type: Array,
    default: () => []
  },
  loading: {
    type: Boolean,
    default: false
  }
});

const emit = defineEmits(['search', 'openDetail', 'resetPassword', 'toggleStatus']);

const searchQuery = ref('');

// 新建用户 Dialog State
const showCreateUserDialog = ref(false);
const createForm = reactive({
  userId: '',
  password: '',
  nickname: '',
  avatar: ''
});

// 编辑用户 Dialog State
const showEditUserDialog = ref(false);
const editForm = reactive({
  userId: '',
  nickname: '',
  avatar: '',
  password: ''
});

// 添加好友 Dialog State
const showAddFriendDialog = ref(false);
const currentUserId = ref('');
const submitLoading = ref(false);

const friendForm = reactive({
  friendId: '',
  remark: '官方客服'
});

import axios from 'axios';

const createAvatarFileInput = ref(null);
const editAvatarFileInput = ref(null);

const triggerAvatarUpload = (target) => {
  if (target === 'create' && createAvatarFileInput.value) {
    createAvatarFileInput.value.click();
  } else if (target === 'edit' && editAvatarFileInput.value) {
    editAvatarFileInput.value.click();
  }
};

const handleAvatarFileSelected = async (event, target) => {
  const file = event.target.files[0];
  if (!file) return;

  const formData = new FormData();
  formData.append('file', file);
  formData.append('folder', 'avatars');

  try {
    ElMessage.info('正在上传头像文件至 MinIO...');
    const res = await axios.post('/api/business/file/upload', formData, {
      headers: { 'Content-Type': 'multipart/form-data' }
    });
    if (res.data && res.data.success) {
      if (target === 'create') {
        createForm.avatar = res.data.url;
      } else {
        editForm.avatar = res.data.url;
      }
      ElMessage.success('头像文件成功直传至 MinIO！');
    } else {
      ElMessage.error(res.data.message || '上传 MinIO 失败');
    }
  } catch (err) {
    ElMessage.error('上传 MinIO 发生网络异常: ' + err.message);
  } finally {
    event.target.value = '';
  }
};

const defaultAvatar = (seed) => {
  return `https://api.dicebear.com/7.x/identicon/svg?seed=${seed || 'user'}`;
};

const onSearch = () => {
  emit('search', searchQuery.value);
};

const openCreateUserModal = () => {
  createForm.userId = '';
  createForm.password = '';
  createForm.nickname = '';
  createForm.avatar = '';
  showCreateUserDialog.value = true;
};

const submitCreateUser = async () => {
  if (!createForm.userId || !createForm.password) {
    ElMessage.warning('User ID 与密码不能为空');
    return;
  }
  submitLoading.value = true;
  try {
    const res = await api.post(`/api/admin/im/user/create?userId=${createForm.userId.trim()}&password=${encodeURIComponent(createForm.password)}&nickname=${encodeURIComponent(createForm.nickname)}&avatar=${encodeURIComponent(createForm.avatar)}`);
    submitLoading.value = false;
    if (res.data.success) {
      ElMessage.success(res.data.message);
      showCreateUserDialog.value = false;
      onSearch();
    } else {
      ElMessage.error(res.data.message);
    }
  } catch (e) {
    submitLoading.value = false;
    ElMessage.error('创建失败');
  }
};

const openEditUserModal = (row) => {
  editForm.userId = row.user_id;
  editForm.nickname = row.nickname || '';
  editForm.avatar = row.avatar || '';
  editForm.password = '';
  showEditUserDialog.value = true;
};

const submitEditUser = async () => {
  submitLoading.value = true;
  try {
    const res = await api.post(`/api/admin/im/user/update-info?userId=${editForm.userId}&nickname=${encodeURIComponent(editForm.nickname)}&avatar=${encodeURIComponent(editForm.avatar)}&password=${encodeURIComponent(editForm.password)}`);
    submitLoading.value = false;
    if (res.data.success) {
      ElMessage.success(res.data.message);
      showEditUserDialog.value = false;
      onSearch();
    } else {
      ElMessage.error(res.data.message);
    }
  } catch (e) {
    submitLoading.value = false;
    ElMessage.error('更新失败');
  }
};

const handleKickOffline = async (userId) => {
  try {
    const { value: reason } = await ElMessageBox.prompt(
      `请输入将在线用户 [${userId}] 强制下线的原因:`,
      '⚠️ 强制下线合规处理',
      {
        confirmButtonText: '确定强制踢下线',
        cancelButtonText: '取消',
        inputValue: '违反企业安全合规协议，发布违规违法敏感信息',
        inputPattern: /\S+/,
        inputErrorMessage: '强踢原因不能为空'
      }
    );

    const res = await api.post(`/api/admin/im/user/kick-offline?userId=${userId}&reason=${encodeURIComponent(reason)}`);
    if (res.data.success) {
      ElMessage.success(res.data.message);
      onSearch();
    } else {
      ElMessage.error(res.data.message);
    }
  } catch (e) {}
};

const openAddFriendModal = (userId) => {
  currentUserId.value = userId;
  friendForm.friendId = '';
  showAddFriendDialog.value = true;
};

const submitAddFriend = async () => {
  if (!friendForm.friendId) {
    ElMessage.warning('请输入好友 User ID');
    return;
  }
  submitLoading.value = true;
  try {
    const res = await api.post(`/api/admin/im/tools/add-friend?userId=${currentUserId.value}&friendId=${friendForm.friendId.trim()}&remark=${encodeURIComponent(friendForm.remark)}`);
    submitLoading.value = false;
    if (res.data.success) {
      ElMessage.success(res.data.message);
      showAddFriendDialog.value = false;
      emit('search', searchQuery.value);
    } else {
      ElMessage.error(res.data.message);
    }
  } catch (e) {
    submitLoading.value = false;
    ElMessage.error('添加失败');
  }
};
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
