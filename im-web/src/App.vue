<template>
  <div id="app-container">
    <!-- 正在检测登录缓存，展示加载动画 -->
    <div v-if="isInitializing" class="splash-screen">
      <div class="spinner"></div>
      <p class="splash-text">正在恢复会话 / Restoring session...</p>
    </div>
    
    <!-- 检测完成，根据登录态分流 -->
    <template v-else>
      <LoginPanel v-if="!isLoggedIn" />
      <div v-else class="im-container">
        <Sidebar 
          :current-chat="currentChat"
          :unread-count="unreadCount"
          @select-chat="selectChat"
          @show-create-group="showCreateGroupModal = true"
          @show-profile="openProfileModal"
          @edit-remark="openRemarkModal"
        />
        <NewFriendsPanel 
          v-if="currentChat && currentChat.type === 'new_friends'"
        />
        <ChatArea 
          v-else
          :current-chat="currentChat"
        />
        <CreateGroupModal 
          v-if="showCreateGroupModal"
          @close="showCreateGroupModal = false"
          @create="handleGroupCreated"
        />

        <!-- Edit Profile Modal (Centered globally at root viewport level) -->
        <div v-if="showProfileModal" class="modal-backdrop" @click="showProfileModal = false">
          <div class="modal-card" @click.stop>
            <div class="modal-header">
              <h3>个人资料设置</h3>
              <button class="modal-close-btn" @click="showProfileModal = false">&times;</button>
            </div>
            <div class="modal-body">
              <!-- Avatar Preview & Picker -->
              <div class="profile-avatar-section">
                <div class="profile-avatar-preview">{{ editAvatar }}</div>
                <div class="profile-avatar-picker">
                  <span 
                    v-for="item in ['🐱', '🐶', '🦊', '🦁', '🐼', '🐨', '🐰', '🐯', '🦄', '🐸', '🐹', '🐷']" 
                    :key="item" 
                    class="profile-avatar-item"
                    :class="{ active: editAvatar === item }"
                    @click="editAvatar = item"
                  >
                    {{ item }}
                  </span>
                </div>
              </div>

              <!-- Profile Form -->
              <div class="modal-form-group">
                <label>账号 ID (不可修改)</label>
                <input type="text" :value="myUserId" disabled class="profile-input disabled">
              </div>

              <div class="modal-form-group">
                <label>用户昵称</label>
                <input type="text" v-model="editUsername" class="profile-input" placeholder="请输入您的昵称">
              </div>

              <div class="modal-form-group">
                <label>个性签名</label>
                <textarea 
                  v-model="editSignature" 
                  class="profile-textarea" 
                  placeholder="编辑您的个性签名，介绍一下自己吧..."
                  rows="3"
                ></textarea>
              </div>
            </div>
            <div class="modal-footer">
              <button class="modal-btn cancel" @click="showProfileModal = false">取消</button>
              <button class="modal-btn confirm" @click="handleSaveProfile">保存修改</button>
            </div>
          </div>
        </div>

        <!-- Edit Remark Modal (Centered globally at root viewport level) -->
        <div v-if="showRemarkModal" class="modal-backdrop" @click="showRemarkModal = false">
          <div class="modal-card" @click.stop>
            <div class="modal-header">
              <h3>修改好友备注</h3>
              <button class="modal-close-btn" @click="showRemarkModal = false">&times;</button>
            </div>
            <div class="modal-body">
              <div class="modal-form-group">
                <label>好友账号 ID</label>
                <input type="text" :value="remarkFriendId" disabled class="profile-input disabled">
              </div>
              <div class="modal-form-group">
                <label>备注名称</label>
                <input type="text" v-model="editRemark" class="profile-input" placeholder="请输入好友备注，留空则显示默认昵称" @keyup.enter="handleSaveRemark">
              </div>
            </div>
            <div class="modal-footer">
              <button class="modal-btn cancel" @click="showRemarkModal = false">取消</button>
              <button class="modal-btn confirm" @click="handleSaveRemark">保存备注</button>
            </div>
          </div>
        </div>
      </div>
    </template>

    <!-- Global Toast Notifications -->
    <div class="toast-container">
      <div v-for="t in toasts" :key="t.id" :class="['toast-item', t.type]">
        <span class="toast-icon">{{ t.type === 'success' ? '✅' : t.type === 'error' ? '❌' : 'ℹ️' }}</span>
        <span class="toast-message">{{ t.message }}</span>
      </div>
    </div>
  </div>
</template>

<script>
import { ref, onMounted, onUnmounted } from 'vue';
import imClient from './services/imClient';
import { toast } from './services/toast';
import api from './services/api.js';
import LoginPanel from './components/LoginPanel.vue';
import Sidebar from './components/Sidebar.vue';
import ChatArea from './components/ChatArea.vue';
import CreateGroupModal from './components/CreateGroupModal.vue';
import NewFriendsPanel from './components/NewFriendsPanel.vue';

export default {
  name: 'App',
  components: {
    LoginPanel,
    Sidebar,
    ChatArea,
    CreateGroupModal,
    NewFriendsPanel
  },
  setup() {
    // 页面初始化时优先恢复皮肤主题缓存，防止暗黑闪烁
    const initialLightTheme = localStorage.getItem('im_theme') === 'light';
    if (initialLightTheme) {
      document.body.classList.add('light-theme');
    } else {
      document.body.classList.remove('light-theme');
    }

    const isInitializing = ref(true);
    const isLoggedIn = imClient.isLoggedIn;
    const unreadCount = imClient.unreadCount;

    const currentChat = ref(null);
    const showCreateGroupModal = ref(false);

    // Profile Settings States
    const myUserId = imClient.myUserId;
    const myUsername = imClient.myUsername;
    const myAvatar = imClient.myAvatar;
    const mySignature = imClient.mySignature;

    const showProfileModal = ref(false);
    const editUsername = ref('');
    const editAvatar = ref('');
    const editSignature = ref('');

    const openProfileModal = () => {
      editUsername.value = myUsername.value;
      editAvatar.value = myAvatar.value;
      editSignature.value = mySignature.value;
      showProfileModal.value = true;
    };

    const handleSaveProfile = async () => {
      const usernameTrimmed = editUsername.value.trim();
      if (!usernameTrimmed) {
        toast.error('用户昵称不能为空！');
        return;
      }
      const success = await imClient.updateProfile(usernameTrimmed, editAvatar.value, editSignature.value);
      if (success) {
        showProfileModal.value = false;
      }
    };

    // Remark Settings States
    const showRemarkModal = ref(false);
    const remarkFriendId = ref('');
    const editRemark = ref('');

    const openRemarkModal = (friendId) => {
      remarkFriendId.value = friendId;
      editRemark.value = imClient.friendProfilesMap.value[friendId]?.remark || '';
      showRemarkModal.value = true;
    };

    const handleSaveRemark = async () => {
      const success = await imClient.updateFriendRemark(remarkFriendId.value, editRemark.value.trim());
      if (success) {
        showRemarkModal.value = false;
      }
    };

    const selectChat = ({ type, id }) => {
      currentChat.value = { type, id };
      const key = `${type}:${id}`;
      unreadCount.value[key] = 0;
      if (type !== 'new_friends') {
        imClient.sendHistoryRequest(id, type === 'single' ? 0 : 1);
      }

      if (type === 'single') {
        api.get(`/api/user/profile?userId=${id}&currentUserId=${imClient.myUserId.value}`)
          .then(res => {
            const data = res.data;
            if (data.success) {
              imClient.updateProfileInMap(id, data);
            }
          })
          .catch(err => console.error('[IM-Web] Sync friend profile failed', err));
      }
    };

    const imListener = {
      message({ type, sessionId, message }) {
        if (!currentChat.value || currentChat.value.type !== type || currentChat.value.id !== sessionId) {
          const key = `${type}:${sessionId}`;
          unreadCount.value[key] = (unreadCount.value[key] || 0) + 1;
        }
      },
      addFriend(packet) {
        if (packet.success) {
          toast.success(`成功发送好友申请给: ${packet.friendId}`);
        } else {
          toast.error(`好友操作失败: ${packet.message}`);
        }
      },
      createGroup(packet) {
        if (packet.success) {
          toast.success(`群聊【${packet.groupName}】操作成功！`);
        } else {
          toast.error(`群聊操作失败: ${packet.message}`);
        }
      }
    };

    onMounted(async () => {
      imClient.registerListener(imListener);
      try {
        await imClient.tryAutoLogin();
      } catch (err) {
        console.error('[IM-Web] Auto login check failed', err);
      } finally {
        isInitializing.value = false;
      }
    });

    onUnmounted(() => {
      imClient.unregisterListener(imListener);
    });

    const handleGroupCreated = (groupRes) => {
      if (groupRes && (groupRes.groupId || groupRes.id)) {
        const gId = groupRes.groupId || groupRes.id;
        selectChat({ type: 'group', id: gId });
      }
    };

    return {
      isInitializing,
      isLoggedIn,
      unreadCount,
      currentChat,
      showCreateGroupModal,
      selectChat,
      handleGroupCreated,
      toasts: toast.toasts,
      
      // Profile Exports
      myUserId,
      showProfileModal,
      editUsername,
      editAvatar,
      editSignature,
      openProfileModal,
      handleSaveProfile,
      
      // Remark Exports
      showRemarkModal,
      remarkFriendId,
      editRemark,
      openRemarkModal,
      handleSaveRemark
    };
  }
};
</script>

<style>
/* Reset and Global Styles */
* {
  margin: 0;
  padding: 0;
  box-sizing: border-box;
}

body {
  font-family: 'Inter', -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif;
  background-color: #f1f5f9;
  color: #0f172a;
  min-height: 100vh;
  display: flex;
  align-items: center;
  justify-content: center;
  overflow: hidden;
}

#app {
  width: 100vw;
  height: 100vh;
  display: flex;
  align-items: center;
  justify-content: center;
}

#app-container {
  width: 100%;
  height: 100%;
  display: flex;
  align-items: center;
  justify-content: center;
}

.im-container {
  display: flex;
  width: 100%;
  height: 100%;
  max-width: 1000px;
  max-height: 680px;
  background: var(--bg-app);
  backdrop-filter: blur(20px);
  -webkit-backdrop-filter: blur(20px);
  border-radius: 12px;
  overflow: hidden;
  box-shadow: 0 20px 50px rgba(0, 0, 0, 0.5);
  border: 1px solid rgba(255, 255, 255, 0.08);
  position: relative;
}

@media (max-width: 768px) {
  .im-container {
    flex-direction: row;
    height: 100%;
  }
}

/* Premium Loading Splash Screen */
.splash-screen {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 16px;
  color: var(--text-sidebar-secondary);
}

.spinner {
  width: 36px;
  height: 36px;
  border: 3px solid #1e293b;
  border-top-color: var(--primary-accent);
  border-radius: 50%;
  animation: spin 0.8s linear infinite;
}

.splash-text {
  font-size: 13px;
  font-weight: 500;
  letter-spacing: 0.5px;
}

@keyframes spin {
  to { transform: rotate(360deg); }
}

/* ========================================================
   GLOBAL PROFILE EDITING MODAL STYLES (Glassmorphism)
   ======================================================== */
.modal-backdrop {
  position: absolute;
  top: 0;
  left: 0;
  width: 100%;
  height: 100%;
  background: rgba(9, 14, 26, 0.75);
  backdrop-filter: blur(6px);
  -webkit-backdrop-filter: blur(6px);
  display: flex;
  justify-content: center;
  align-items: center;
  z-index: 99999;
}

body.light-theme .modal-backdrop {
  background: rgba(241, 245, 249, 0.75);
}

.modal-card {
  background: var(--bg-login-card);
  backdrop-filter: blur(25px);
  -webkit-backdrop-filter: blur(25px);
  border: 1px solid var(--border-login-card);
  border-radius: 16px;
  width: 100%;
  max-width: 400px;
  box-shadow: var(--shadow-login-card);
  overflow: hidden;
  animation: modalSlideUp 0.2s ease-out;
}

@keyframes modalSlideUp {
  from {
    opacity: 0;
    transform: translateY(20px);
  }
  to {
    opacity: 1;
    transform: translateY(0);
  }
}

.modal-header {
  padding: 16px 20px;
  border-bottom: 1px solid var(--border-login-card);
  display: flex;
  justify-content: space-between;
  align-items: center;
}

.modal-header h3 {
  font-size: 15px;
  font-weight: 600;
  color: var(--text-login-primary);
  margin: 0;
}

.modal-close-btn {
  background: none;
  border: none;
  font-size: 20px;
  color: var(--text-login-secondary);
  cursor: pointer;
  padding: 0 4px;
}

.modal-close-btn:hover {
  color: var(--text-login-primary);
}

.modal-body {
  padding: 20px;
}

.modal-form-group {
  margin-bottom: 16px;
}

.modal-form-group label {
  display: block;
  font-size: 11px;
  font-weight: 600;
  color: var(--text-login-secondary);
  margin-bottom: 6px;
  text-transform: uppercase;
  letter-spacing: 0.5px;
}

.profile-input, .profile-textarea {
  width: 100%;
  background: var(--bg-login-input);
  border: 1px solid var(--border-login-input);
  border-radius: 8px;
  padding: 10px 12px;
  font-size: 13px;
  color: var(--text-login-primary);
  outline: none;
  transition: all 0.2s;
}

.profile-textarea {
  resize: none;
  font-family: inherit;
}

.profile-input:focus, .profile-textarea:focus {
  border-color: #818cf8;
  box-shadow: 0 0 8px rgba(99, 102, 241, 0.25);
}

.profile-input.disabled {
  background: var(--bg-btn-disabled);
  border-color: var(--border-btn-disabled);
  color: var(--text-btn-disabled);
  cursor: not-allowed;
}

/* Avatar Selection Grid in Modal */
.profile-avatar-section {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 12px;
  margin-bottom: 20px;
}

.profile-avatar-preview {
  font-size: 48px;
  width: 80px;
  height: 80px;
  background: var(--bg-login-avatar-active);
  border-radius: 50%;
  display: flex;
  align-items: center;
  justify-content: center;
  box-shadow: 0 4px 12px rgba(99, 102, 241, 0.15);
}

.profile-avatar-picker {
  display: grid;
  grid-template-columns: repeat(6, 1fr);
  gap: 6px;
  width: 100%;
}

.profile-avatar-item {
  font-size: 20px;
  padding: 6px;
  text-align: center;
  border: 1px solid var(--border-login-avatar);
  border-radius: 6px;
  cursor: pointer;
  transition: all 0.2s;
  background: var(--bg-login-avatar);
  display: inline-flex;
  align-items: center;
  justify-content: center;
}

.profile-avatar-item:hover {
  background: var(--bg-login-avatar-hover);
  transform: scale(1.05);
}

.profile-avatar-item.active {
  border-color: #818cf8;
  background: var(--bg-login-avatar-active);
  box-shadow: 0 0 8px rgba(99, 102, 241, 0.3);
}

/* Modal Footer Buttons */
.modal-footer {
  padding: 12px 20px 20px 20px;
  display: flex;
  justify-content: flex-end;
  gap: 12px;
  border-top: 1px solid var(--border-login-card);
}

.modal-btn {
  padding: 8px 16px;
  font-size: 13px;
  font-weight: 600;
  border-radius: 6px;
  cursor: pointer;
  transition: all 0.2s;
}

.modal-btn.cancel {
  background: none;
  border: 1px solid var(--border-login-input);
  color: var(--text-login-secondary);
}

.modal-btn.cancel:hover {
  background: var(--bg-login-avatar-hover);
  color: var(--text-login-primary);
}

.modal-btn.confirm {
  background: linear-gradient(135deg, #6366f1 0%, #4f46e5 100%);
  border: none;
  color: #ffffff;
  box-shadow: 0 4px 12px rgba(99, 102, 241, 0.3);
}

.modal-btn.confirm:hover:not(:disabled) {
  background: linear-gradient(135deg, #818cf8 0%, #6366f1 100%);
  box-shadow: 0 4px 16px rgba(99, 102, 241, 0.4);
}

.modal-btn.confirm:disabled {
  background: var(--bg-btn-disabled);
  color: var(--text-btn-disabled);
  box-shadow: none;
  cursor: not-allowed;
}
</style>
