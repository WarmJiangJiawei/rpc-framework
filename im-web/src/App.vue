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
        />
        <ChatArea 
          :current-chat="currentChat"
        />
        <CreateGroupModal 
          v-if="showCreateGroupModal"
          @close="showCreateGroupModal = false"
        />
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
import LoginPanel from './components/LoginPanel.vue';
import Sidebar from './components/Sidebar.vue';
import ChatArea from './components/ChatArea.vue';
import CreateGroupModal from './components/CreateGroupModal.vue';

export default {
  name: 'App',
  components: {
    LoginPanel,
    Sidebar,
    ChatArea,
    CreateGroupModal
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

    const selectChat = ({ type, id }) => {
      currentChat.value = { type, id };
      const key = `${type}:${id}`;
      unreadCount.value[key] = 0;
      imClient.sendHistoryRequest(id, type === 'single' ? 0 : 1);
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

    return {
      isInitializing,
      isLoggedIn,
      unreadCount,
      currentChat,
      showCreateGroupModal,
      selectChat,
      toasts: toast.toasts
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
</style>
