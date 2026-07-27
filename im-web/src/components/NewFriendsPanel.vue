<template>
  <div class="chat-area">
    <div class="chat-wrapper">
      <div class="chat-header">
        <h2>新的朋友</h2>
        <span class="session-info">待处理申请</span>
      </div>

      <div class="requests-list">
        <div v-for="req in pendingRequests" :key="req.userId" class="request-item">
          <div class="user-info">
            <div class="avatar">{{ req.avatar }}</div>
            <div class="details">
              <div class="name-row">
                <span class="username">{{ req.username }}</span>
                <span class="user-id">({{ req.userId }})</span>
              </div>
              <div class="signature">{{ req.signature || '该用户很懒，什么都没写~' }}</div>
            </div>
          </div>
          <div class="actions">
            <button class="accept-btn" @click="handleAccept(req.userId)">同意</button>
          </div>
        </div>

        <div v-if="pendingRequests.length === 0" class="empty-state">
          <div class="empty-icon">👥</div>
          <p>暂无新朋友的好友申请</p>
        </div>
      </div>
    </div>
  </div>
</template>

<script>
import { computed } from 'vue';
import imClient from '../services/imClient';
import { toast } from '../services/toast';

export default {
  name: 'NewFriendsPanel',
  setup() {
    const pendingRequests = computed(() => imClient.pendingRequests.value);

    const handleAccept = async (userId) => {
      try {
        imClient.addFriend(userId);
        toast.info('正在处理同意申请...');
      } catch (err) {
        toast.error('操作失败，请重试！');
      }
    };

    return {
      pendingRequests,
      handleAccept
    };
  }
};
</script>

<style scoped>
.chat-area {
  flex: 1;
  background: var(--bg-chat);
  display: flex;
  flex-direction: column;
  overflow: hidden;
  border-left: 1px solid var(--border-chat);
}

.chat-wrapper {
  display: flex;
  flex-direction: column;
  height: 100%;
}

.chat-header {
  padding: 22px 24px;
  border-bottom: 1px solid var(--border-chat);
  display: flex;
  align-items: center;
  background: var(--bg-chat-header);
}

.chat-header h2 {
  font-size: 16px;
  font-weight: 600;
  color: var(--text-chat-primary);
  margin: 0;
}

.session-info {
  font-size: 11px;
  color: #818cf8;
  margin-left: 12px;
  background: rgba(99, 102, 241, 0.15);
  padding: 2px 8px;
  border-radius: 6px;
}

.requests-list {
  flex: 1;
  overflow-y: auto;
  padding: 24px;
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.request-item {
  display: flex;
  justify-content: space-between;
  align-items: center;
  background: rgba(255, 255, 255, 0.03);
  border: 1px solid rgba(255, 255, 255, 0.05);
  border-radius: 12px;
  padding: 16px 20px;
  backdrop-filter: blur(10px);
  transition: transform 0.2s, background 0.2s;
}

.request-item:hover {
  transform: translateY(-2px);
  background: rgba(255, 255, 255, 0.05);
}

.user-info {
  display: flex;
  align-items: center;
  gap: 16px;
}

.avatar {
  width: 48px;
  height: 48px;
  border-radius: 50%;
  background: rgba(129, 140, 248, 0.2);
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 24px;
  border: 2px solid rgba(129, 140, 248, 0.3);
}

.details {
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.name-row {
  display: flex;
  align-items: baseline;
  gap: 8px;
}

.username {
  font-size: 15px;
  font-weight: 600;
  color: var(--text-chat-primary);
}

.user-id {
  font-size: 12px;
  color: var(--text-login-secondary);
}

.signature {
  font-size: 13px;
  color: var(--text-login-secondary);
}

.actions {
  display: flex;
  gap: 12px;
}

.accept-btn {
  background: linear-gradient(135deg, #6366f1 0%, #4f46e5 100%);
  color: white;
  border: none;
  padding: 8px 20px;
  border-radius: 8px;
  font-weight: 600;
  font-size: 14px;
  cursor: pointer;
  box-shadow: 0 4px 12px rgba(99, 102, 241, 0.3);
  transition: all 0.2s;
}

.accept-btn:hover {
  transform: translateY(-1px);
  box-shadow: 0 6px 16px rgba(99, 102, 241, 0.4);
}

.empty-state {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  flex: 1;
  color: var(--text-login-secondary);
  gap: 16px;
}

.empty-icon {
  font-size: 64px;
  opacity: 0.6;
}

.empty-state p {
  font-size: 15px;
  margin: 0;
}
</style>
