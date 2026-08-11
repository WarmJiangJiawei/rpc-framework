<template>
  <div class="modal-backdrop">
    <div class="modal">
      <header class="modal-header">
        <h3>发起群聊</h3>
        <button class="close-btn" @click="$emit('close')">×</button>
      </header>
      
      <div class="modal-body">
        <div class="form-group">
          <label>群聊名称</label>
          <input 
            type="text" 
            v-model="groupName" 
            placeholder="群聊名称（选填，留空自动以成员昵称命名）"
            @keydown.enter.prevent="handleCreate"
          >
        </div>
        
        <div class="form-group">
          <label>选择拉入的好友 (已选 {{ selectedMembers.length }} 人，至少选择 2 人)</label>
          <div class="members-select-list">
            <div 
              v-for="friend in Array.from(friends)" 
              :key="friend" 
              class="select-item"
              :class="{ selected: selectedMembers.includes(friend) }"
              @click="toggleMember(friend)"
            >
              <span class="chk"></span>
              <div class="friend-info">
                <span class="friend-avatar">{{ getFriendAvatar(friend) }}</span>
                <span class="member-id">{{ getFriendName(friend) }}</span>
              </div>
            </div>
            <div v-if="friends.size === 0" class="empty-select">暂无好友可拉入</div>
          </div>
        </div>
      </div>
      
      <footer class="modal-footer">
        <button class="btn-cancel" @click="$emit('close')">取消</button>
        <button class="btn-confirm" @click="handleCreate" :disabled="selectedMembers.length < 2">立即建群</button>
      </footer>
    </div>
  </div>
</template>

<script>
import { ref } from 'vue';
import imClient from '../services/imClient';
import { i18n } from '../services/i18n';
import { toast } from '../services/toast';

export default {
  name: 'CreateGroupModal',
  emits: ['close', 'create'],
  setup(props, { emit }) {
    const friends = imClient.friends;
    const friendProfilesMap = imClient.friendProfilesMap;

    const groupName = ref('');
    const selectedMembers = ref([]);

    const toggleMember = (friendId) => {
      const idx = selectedMembers.value.indexOf(friendId);
      if (idx === -1) {
        selectedMembers.value.push(friendId);
      } else {
        selectedMembers.value.splice(idx, 1);
      }
    };

    const getFriendName = (friendId) => {
      const profile = friendProfilesMap.value[friendId];
      return (profile && profile.username) ? profile.username : friendId;
    };

    const getFriendAvatar = (friendId) => {
      const profile = friendProfilesMap.value[friendId];
      return (profile && profile.avatar) ? profile.avatar : '👤';
    };

    const handleCreate = async () => {
      if (selectedMembers.value.length < 2) {
        toast.error('发起群聊至少需要选择 2 位好友 (含群主共 3 人以上)');
        return;
      }

      const groupRes = await imClient.createGroup(groupName.value.trim(), selectedMembers.value);
      if (groupRes) {
        emit('create', groupRes);
        emit('close');
      }
    };

    return {
      t: i18n.t,
      friends,
      groupName,
      selectedMembers,
      toggleMember,
      getFriendName,
      getFriendAvatar,
      handleCreate
    };
  }
};
</script>

<style scoped>
.modal-backdrop {
  position: fixed;
  top: 0;
  left: 0;
  width: 100vw;
  height: 100vh;
  background: rgba(9, 14, 26, 0.75);
  backdrop-filter: blur(4px);
  display: flex;
  justify-content: center;
  align-items: center;
  z-index: 999;
}

.modal {
  background: rgba(30, 41, 59, 0.95);
  backdrop-filter: blur(20px);
  -webkit-backdrop-filter: blur(20px);
  border: 1px solid rgba(255, 255, 255, 0.08);
  border-radius: 12px;
  width: 100%;
  max-width: 400px;
  box-shadow: 0 25px 50px -12px rgba(0, 0, 0, 0.5);
  overflow: hidden;
  animation: slideUp 0.2s ease-out;
}

.modal-header {
  padding: 16px 20px;
  border-bottom: 1px solid rgba(255, 255, 255, 0.06);
  display: flex;
  justify-content: space-between;
  align-items: center;
}

.modal-header h3 {
  font-size: 14px;
  font-weight: 600;
  color: var(--text-sidebar-primary);
  margin: 0;
}

.close-btn {
  background: none;
  border: none;
  font-size: 20px;
  color: var(--text-sidebar-secondary);
  cursor: pointer;
}

.modal-body {
  padding: 20px;
}

.form-group {
  margin-bottom: 16px;
}

.form-group label {
  display: block;
  font-size: 12px;
  font-weight: 600;
  color: var(--text-sidebar-secondary);
  margin-bottom: 6px;
  text-transform: uppercase;
}

.form-group input {
  width: 100%;
  background: rgba(15, 23, 42, 0.4);
  border: 1px solid rgba(255, 255, 255, 0.08);
  border-radius: 6px;
  padding: 8px 12px;
  font-size: 13px;
  color: var(--text-sidebar-primary);
  outline: none;
  transition: all 0.2s;
}

.form-group input:focus {
  border-color: #818cf8;
  box-shadow: 0 0 8px rgba(99, 102, 241, 0.25);
}

.members-select-list {
  max-height: 150px;
  overflow-y: auto;
  border: 1px solid rgba(255, 255, 255, 0.08);
  border-radius: 6px;
  padding: 4px;
  display: flex;
  flex-direction: column;
  gap: 2px;
  background: rgba(15, 23, 42, 0.4);
}

.friend-info {
  display: flex;
  align-items: center;
  gap: 8px;
}

.friend-avatar {
  font-size: 16px;
}

.select-item {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 6px 10px;
  border-radius: 4px;
  cursor: pointer;
  font-size: 12px;
  color: var(--text-sidebar-secondary);
  transition: all 0.2s;
}

.select-item:hover {
  background: rgba(255, 255, 255, 0.05);
}

.select-item .chk {
  display: inline-block;
  width: 14px;
  height: 14px;
  border: 1px solid rgba(255, 255, 255, 0.15);
  border-radius: 3px;
  position: relative;
  transition: all 0.1s;
}

.select-item.selected {
  background: var(--bg-sidebar-item-active);
  color: var(--text-sidebar-primary);
  font-weight: 600;
}

.select-item.selected .chk {
  background: var(--primary-accent);
  border-color: var(--primary-accent);
}

.select-item.selected .chk::after {
  content: '';
  position: absolute;
  left: 4px;
  top: 1px;
  width: 4px;
  height: 7px;
  border: solid #ffffff;
  border-width: 0 2px 2px 0;
  transform: rotate(45deg);
}

.empty-select {
  text-align: center;
  color: var(--text-sidebar-secondary);
  font-size: 11px;
  padding: 16px 0;
}

.modal-footer {
  padding: 16px 20px;
  border-top: 1px solid rgba(255, 255, 255, 0.06);
  display: flex;
  justify-content: flex-end;
  gap: 8px;
}

.modal-footer button {
  padding: 8px 16px;
  border-radius: 6px;
  border: none;
  font-size: 12px;
  font-weight: 600;
  cursor: pointer;
  transition: all 0.2s;
}

.btn-cancel {
  background: rgba(255, 255, 255, 0.08);
  color: var(--text-sidebar-primary);
}

.btn-cancel:hover {
  background: rgba(255, 255, 255, 0.15);
}

.btn-confirm {
  background: linear-gradient(135deg, #6366f1 0%, #4f46e5 100%);
  color: #ffffff;
}

.btn-confirm:hover:not(:disabled) {
  background: linear-gradient(135deg, #818cf8 0%, #6366f1 100%);
}

.btn-confirm:disabled {
  background: rgba(255, 255, 255, 0.04);
  color: rgba(255, 255, 255, 0.2);
  cursor: not-allowed;
}

@keyframes slideUp {
  from { transform: translateY(10px); opacity: 0; }
  to { transform: translateY(0); opacity: 1; }
}
</style>
