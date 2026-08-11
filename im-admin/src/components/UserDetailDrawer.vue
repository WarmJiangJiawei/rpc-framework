<template>
  <el-drawer 
    :model-value="visible" 
    title="用户详细档案与治理控制台" 
    size="680px"
    @update:model-value="$emit('update:visible', $event)"
  >
    <div v-if="detail" class="drawer-user-detail">
      <div class="user-profile-header">
        <el-avatar 
          :src="detail.user.avatar || defaultAvatar(detail.user.userId)" 
          shape="circle" 
          :size="48" 
        />
        <div class="info" style="margin-left: 14px; flex: 1;">
          <h3>{{ detail.user.nickname || detail.user.userId }}</h3>
          <p>User ID: <code>{{ detail.user.userId }}</code></p>
        </div>
        <div class="profile-actions">
          <el-button type="warning" plain size="small" @click="$emit('resetPassword', detail.user.userId)">
            修改密码
          </el-button>
        </div>
      </div>

      <div class="section-title-bar">
        <span>好友关系与私聊审计 ({{ detail.friends.length }}人)</span>
        <el-button type="success" size="small" plain @click="openAddFriendModal">
          ➕ 添加好友
        </el-button>
      </div>

      <el-table :data="detail.friends" border size="small" style="width: 100%; margin-top: 10px;">
        <el-table-column label="头像" width="60" align="center">
          <template #default="scope">
            <el-avatar 
              :src="scope.row.avatar || defaultAvatar(scope.row.userId)" 
              shape="circle" 
              :size="28" 
              style="vertical-align: middle;"
            />
          </template>
        </el-table-column>
        <el-table-column prop="userId" label="好友 User ID" width="140" />
        <el-table-column label="好友昵称" min-width="140">
          <template #default="scope">
            <span style="font-weight: 600;">{{ scope.row.nickname }}</span>
          </template>
        </el-table-column>
        <el-table-column label="聊天调阅与治理" width="180" align="center">
          <template #default="scope">
            <el-button 
              type="primary" 
              size="small" 
              link 
              @click="$emit('openFriendChat', detail.user.userId, scope.row.userId)"
            >
              聊天记录
            </el-button>
            <el-button 
              type="danger" 
              size="small" 
              link 
              @click="$emit('removeFriend', detail.user.userId, scope.row.userId)"
            >
              解除关系
            </el-button>
          </template>
        </el-table-column>
      </el-table>

      <div class="section-title-bar" style="margin-top: 24px;">
        <span>所属群组列表 ({{ detail.groups.length }}个)</span>
      </div>

      <el-table :data="detail.groups" border size="small" style="width: 100%; margin-top: 10px;">
        <el-table-column prop="groupId" label="群 ID" width="150" />
        <el-table-column label="群名称" min-width="140">
          <template #default="scope">
            <span>{{ scope.row.groupName }}</span>
          </template>
        </el-table-column>
        <el-table-column label="群身份" width="100" align="center">
          <template #default="scope">
            <el-tag :type="scope.row.role === 2 ? 'danger' : (scope.row.role === 1 ? 'warning' : 'info')" size="small">
              {{ scope.row.role === 2 ? '群主' : (scope.row.role === 1 ? '管理员' : '成员') }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="110" align="center">
          <template #default="scope">
            <el-button 
              type="danger" 
              size="small" 
              link 
              @click="$emit('removeGroupMember', scope.row.groupId, detail.user.userId)"
            >
              移出本群
            </el-button>
          </template>
        </el-table-column>
      </el-table>
    </div>

    <!-- 添加好友 Dialog -->
    <el-dialog v-model="showAddFriendDialog" title="强制添加好友" width="420px" append-to-body>
      <el-form :model="friendForm" label-width="110px">
        <el-form-item label="好友 User ID">
          <el-input v-model="friendForm.friendId" placeholder="输入要添加的好友 User ID" />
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
  </el-drawer>
</template>

<script setup>
import { ref, reactive } from 'vue';
import { ElMessage } from 'element-plus';
import api from '../services/adminApi';

const props = defineProps({
  visible: {
    type: Boolean,
    default: false
  },
  detail: {
    type: Object,
    default: null
  }
});

const emit = defineEmits(['update:visible', 'resetPassword', 'removeFriend', 'removeGroupMember', 'openFriendChat', 'refreshDetail']);

const showAddFriendDialog = ref(false);
const submitLoading = ref(false);

const friendForm = reactive({
  friendId: '',
  remark: '官方客服'
});

const defaultAvatar = (seed) => {
  return `https://api.dicebear.com/7.x/identicon/svg?seed=${seed || 'user'}`;
};

const openAddFriendModal = () => {
  friendForm.friendId = '';
  showAddFriendDialog.value = true;
};

const submitAddFriend = async () => {
  if (!friendForm.friendId) {
    ElMessage.warning('请输入好友 User ID');
    return;
  }
  if (!props.detail || !props.detail.user) return;
  const currentUserId = props.detail.user.userId;
  submitLoading.value = true;
  try {
    const res = await api.post(`/api/admin/im/tools/add-friend?userId=${currentUserId}&friendId=${friendForm.friendId.trim()}&remark=${encodeURIComponent(friendForm.remark)}`);
    submitLoading.value = false;
    if (res.data.success) {
      ElMessage.success(res.data.message);
      showAddFriendDialog.value = false;
      emit('refreshDetail', currentUserId);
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
.user-profile-header {
  display: flex;
  align-items: center;
  padding-bottom: 16px;
  border-bottom: 1px solid #e2e8f0;
}

.user-profile-header h3 {
  margin: 0;
  font-size: 18px;
  color: #0f172a;
}

.user-profile-header p {
  margin: 4px 0 0 0;
  font-size: 13px;
  color: #64748b;
}

.section-title-bar {
  display: flex;
  justify-content: space-between;
  align-items: center;
  font-weight: 600;
  font-size: 14px;
  color: #0f172a;
  margin-top: 20px;
}
</style>
