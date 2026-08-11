<template>
  <div class="console-layout">
    <!-- 侧边栏组件 (手风琴折叠菜单，自动跟随路由) -->
    <Sidebar 
      :admin-info="adminInfo" 
    />

    <!-- 右侧主区域 -->
    <main class="main-content">
      <!-- 顶部 Header 组件 -->
      <TopHeader 
        :title="route.meta.title || '运营管理控制台'" 
        @logout="handleLogout" 
      />

      <!-- 动态 Vue Router 视图渲染区 -->
      <div class="content-body">
        <router-view 
          :stats="stats"
          :users="imUsers"
          :loading="loadingUsers"
          :messages="friendMessages"
          :group-messages="groupMessages"
          :all-group-list="allGroupList"
          :loading-friend-msgs="loadingFriendMsgs"
          :loading-group-msgs="loadingGroupMsgs"
          @refresh-stats="fetchDashboardStats"
          @search="handleChildSearch"
          @open-detail="openUserDetailDrawer"
          @reset-password="handleResetPassword"
          @toggle-status="toggleUserStatus"
          @open-context="openFriendContextModal"
          @open-group-context="openGroupContextModal"
          @open-manage="openGroupManageModal"
        />
      </div>
    </main>

    <!-- 抽屉与弹窗组件 (全局弹层) -->
    <UserDetailDrawer 
      v-model:visible="showUserDrawer" 
      :detail="selectedUserDetail" 
      @reset-password="handleResetPassword" 
      @remove-friend="handleRemoveFriend" 
      @remove-group-member="handleRemoveGroupMember" 
      @open-friend-chat="openFriendContextModal" 
      @refresh-detail="openUserDetailDrawer" 
    />

    <GroupManageModal 
      v-model:visible="showGroupManageModal" 
      :group="activeGroupDetail" 
      :announcement="activeGroupAnnouncement" 
      :members="activeGroupMembers" 
      @update-announcement="handleUpdateAnnouncement" 
      @update-member-role="handleUpdateMemberRole" 
      @remove-member="handleRemoveGroupMember" 
      @disband="handleDisbandGroup" 
    />

    <FriendContextModal 
      v-model:visible="showContextModal" 
      :user1="contextUser1" 
      :messages="contextMessages" 
    />

    <GroupContextModal 
      v-model:visible="showGroupContextModal" 
      :messages="groupContextMessages" 
    />
  </div>
</template>

<script setup>
import { ref, reactive, onMounted, watch } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { ElMessage, ElMessageBox } from 'element-plus';
import api from '../services/adminApi';

import Sidebar from '../components/Sidebar.vue';
import TopHeader from '../components/TopHeader.vue';
import UserDetailDrawer from '../components/UserDetailDrawer.vue';
import GroupManageModal from '../components/GroupManageModal.vue';
import FriendContextModal from '../components/FriendContextModal.vue';
import GroupContextModal from '../components/GroupContextModal.vue';

const route = useRoute();
const router = useRouter();

const adminInfo = reactive({
  username: localStorage.getItem('admin_username') || 'admin',
  nickname: localStorage.getItem('admin_nickname') || '超级管理员',
  role: localStorage.getItem('admin_role') || 'SUPER_ADMIN'
});

const stats = reactive({
  totalUsers: 0,
  totalFriends: 0,
  totalGroups: 0,
  totalMessages: 0,
  todayMessages: 0,
  todayActiveUsers: 0
});

// IM User state
const imUsers = ref([]);
const loadingUsers = ref(false);
const showUserDrawer = ref(false);
const selectedUserDetail = ref(null);

// Friend Chat state
const friendMessages = ref([]);
const loadingFriendMsgs = ref(false);

// Context Modal state
const showContextModal = ref(false);
const contextUser1 = ref('');
const contextMessages = ref([]);

// Group Chat state
const allGroupList = ref([]);
const groupMessages = ref([]);
const loadingGroupMsgs = ref(false);

const showGroupContextModal = ref(false);
const groupContextMessages = ref([]);

// Group Advanced Management Modal state
const showGroupManageModal = ref(false);
const activeGroupDetail = ref(null);
const activeGroupAnnouncement = ref('');
const activeGroupMembers = ref([]);

const handleLogout = async () => {
  try {
    await api.post('/api/admin/auth/logout');
  } catch (e) {}
  localStorage.removeItem('admin_token');
  localStorage.removeItem('admin_username');
  localStorage.removeItem('admin_nickname');
  localStorage.removeItem('admin_role');
  ElMessage.info('已安全退出控制台');
  router.push('/login');
};

const fetchAuthInfo = async () => {
  try {
    const res = await api.get('/api/admin/auth/info');
    if (res.data.success) {
      adminInfo.username = res.data.username;
      adminInfo.nickname = res.data.nickname;
      adminInfo.role = res.data.role;
      localStorage.setItem('admin_username', res.data.username);
      localStorage.setItem('admin_nickname', res.data.nickname);
      localStorage.setItem('admin_role', res.data.role);
    }
  } catch (e) {}
};

const fetchDashboardStats = async () => {
  try {
    const res = await api.get('/api/admin/dashboard/stats');
    if (res.data.success) {
      Object.assign(stats, res.data.stats);
    }
  } catch (e) {}
};

const fetchImUsers = async (query = '') => {
  loadingUsers.value = true;
  try {
    const res = await api.get('/api/admin/im/user/list', { params: { query } });
    loadingUsers.value = false;
    if (res.data.success) {
      imUsers.value = res.data.users;
    }
  } catch (e) {
    loadingUsers.value = false;
  }
};

const openUserDetailDrawer = async (userId) => {
  try {
    const res = await api.get('/api/admin/im/user/detail', { params: { userId } });
    if (res.data.success) {
      selectedUserDetail.value = res.data;
      showUserDrawer.value = true;
    }
  } catch (e) {}
};

const handleResetPassword = async (userId) => {
  try {
    const { value: newPassword } = await ElMessageBox.prompt(`请输入用户 [${userId}] 的新登录密码`, '修改/重置用户密码', {
      confirmButtonText: '确定保存',
      cancelButtonText: '取消',
      inputPattern: /\S+/,
      inputErrorMessage: '密码不能为空'
    });
    const res = await api.post(`/api/admin/im/user/reset-password?userId=${userId}&newPassword=${encodeURIComponent(newPassword)}`);
    if (res.data.success) {
      ElMessage.success(res.data.message);
      fetchImUsers();
      if (selectedUserDetail.value && selectedUserDetail.value.user.userId === userId) {
        openUserDetailDrawer(userId);
      }
    }
  } catch (e) {}
};

const handleRemoveFriend = async (userId, friendId) => {
  try {
    await ElMessageBox.confirm(`确定要解除 [${userId}] 与 [${friendId}] 的好友关系吗？`, '二次确认', {
      confirmButtonText: '解除关系',
      cancelButtonText: '取消',
      type: 'warning'
    });
    const res = await api.post(`/api/admin/im/user/remove-friend?userId=${userId}&friendId=${friendId}`);
    if (res.data.success) {
      ElMessage.success(res.data.message);
      openUserDetailDrawer(userId);
      fetchImUsers();
    }
  } catch (e) {}
};

const toggleUserStatus = async (userId, status) => {
  const actionText = status === 1 ? '解冻' : '冻结';
  try {
    await ElMessageBox.confirm(`确定要 ${actionText} 用户 [${userId}] 吗？`, '二次确认', {
      confirmButtonText: '确定',
      cancelButtonText: '取消',
      type: 'warning'
    });
    const res = await api.post(`/api/admin/im/user/status?userId=${userId}&status=${status}`);
    if (res.data.success) {
      ElMessage.success(res.data.message);
      fetchImUsers();
    }
  } catch (e) {}
};

const fetchFriendChatMessages = async (filterParams = {}) => {
  loadingFriendMsgs.value = true;
  try {
    const res = await api.get('/api/admin/im/friend-chat/messages', { params: filterParams });
    loadingFriendMsgs.value = false;
    if (res.data.success) {
      friendMessages.value = res.data.messages;
    }
  } catch (e) {
    loadingFriendMsgs.value = false;
  }
};

const openFriendContextModal = async (u1, u2) => {
  contextUser1.value = u1;
  try {
    const res = await api.get('/api/admin/im/friend-chat/messages', {
      params: { user1: u1, user2: u2, size: 50 }
    });
    if (res.data.success) {
      contextMessages.value = (res.data.messages || []).reverse();
      showContextModal.value = true;
    }
  } catch (e) {}
};

const fetchGroups = async () => {
  try {
    const res = await api.get('/api/admin/im/group-chat/list', { params: { size: 100 } });
    if (res.data.success) {
      allGroupList.value = res.data.groups;
    }
  } catch (e) {}
};

const fetchGroupChatMessages = async (filterParams = {}) => {
  loadingGroupMsgs.value = true;
  try {
    const res = await api.get('/api/admin/im/group-chat/messages', { params: filterParams });
    loadingGroupMsgs.value = false;
    if (res.data.success) {
      groupMessages.value = res.data.messages;
    }
  } catch (e) {
    loadingGroupMsgs.value = false;
  }
};

const openGroupContextModal = async (groupId) => {
  try {
    const res = await api.get('/api/admin/im/group-chat/messages', { params: { groupId, size: 50 } });
    if (res.data.success) {
      groupContextMessages.value = (res.data.messages || []).reverse();
      showGroupContextModal.value = true;
    }
  } catch (e) {}
};

const openGroupManageModal = async (groupId) => {
  const gFound = allGroupList.value.find(g => g.groupId === groupId);
  activeGroupDetail.value = gFound || { groupId };
  activeGroupAnnouncement.value = gFound ? gFound.announcement : '';
  try {
    const res = await api.get('/api/admin/im/group-chat/members', { params: { groupId } });
    if (res.data.success) {
      activeGroupMembers.value = res.data.members || [];
      showGroupManageModal.value = true;
    }
  } catch (e) {}
};

const handleUpdateAnnouncement = async (groupId, announcement) => {
  try {
    const res = await api.post(`/api/admin/im/group-chat/update-announcement?groupId=${groupId}&announcement=${encodeURIComponent(announcement)}`);
    if (res.data.success) {
      ElMessage.success(res.data.message);
      fetchGroups();
    }
  } catch (e) {}
};

const handleRemoveGroupMember = async (groupId, userId) => {
  try {
    await ElMessageBox.confirm(`确定要将成员 [${userId}] 移出群聊 [${groupId}] 吗？`, '二次确认', {
      confirmButtonText: '移出群聊',
      cancelButtonText: '取消',
      type: 'warning'
    });
    const res = await api.post(`/api/admin/im/group-chat/remove-member?groupId=${groupId}&userId=${userId}`);
    if (res.data.success) {
      ElMessage.success(res.data.message);
      openGroupManageModal(groupId);
      if (selectedUserDetail.value) openUserDetailDrawer(selectedUserDetail.value.user.userId);
    }
  } catch (e) {}
};

const handleUpdateMemberRole = async (groupId, userId, role) => {
  try {
    const res = await api.post(`/api/admin/im/group-chat/update-member-role?groupId=${groupId}&userId=${userId}&role=${role}`);
    if (res.data.success) {
      ElMessage.success(res.data.message);
      openGroupManageModal(groupId);
    }
  } catch (e) {}
};

const handleDisbandGroup = async (groupId) => {
  try {
    await ElMessageBox.confirm(`确定要强制解散群组 [${groupId}] 吗？此操作无法撤销。`, '警告', {
      confirmButtonText: '确定解散',
      cancelButtonText: '取消',
      type: 'error'
    });
    const res = await api.post(`/api/admin/im/group-chat/disband?groupId=${groupId}`);
    if (res.data.success) {
      ElMessage.success(res.data.message);
      showGroupManageModal.value = false;
      fetchGroups();
      fetchGroupChatMessages();
    }
  } catch (e) {}
};

const handleChildSearch = (param) => {
  if (route.path === '/users') fetchImUsers(param);
  else if (route.path === '/friend-audit') fetchFriendChatMessages(param);
  else if (route.path === '/group-audit') fetchGroupChatMessages(param);
};

const loadDataForCurrentRoute = () => {
  if (route.path === '/dashboard') fetchDashboardStats();
  else if (route.path === '/users') fetchImUsers();
  else if (route.path === '/friend-audit') fetchFriendChatMessages();
  else if (route.path === '/group-audit' || route.path === '/retention-tools') {
    fetchGroups();
    if (route.path === '/group-audit') fetchGroupChatMessages();
  }
};

watch(() => route.path, () => {
  loadDataForCurrentRoute();
});

onMounted(() => {
  fetchAuthInfo();
  loadDataForCurrentRoute();
});
</script>

<style scoped>
.console-layout {
  display: flex;
  height: 100vh;
  width: 100vw;
  overflow: hidden;
}

.main-content {
  flex: 1;
  display: flex;
  flex-direction: column;
  background-color: #f8fafc;
  overflow: hidden;
}

.content-body {
  flex: 1;
  padding: 24px;
  overflow-y: auto;
}
</style>
