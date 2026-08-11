<template>
  <aside class="sidebar-container">
    <!-- 1. Left Narrow Navigation Bar (WeChat Sidebar) -->
    <div class="nav-bar">
      <!-- User Avatar at the top -->
      <div class="nav-avatar-wrapper" @click="openProfileModal" style="cursor: pointer;" title="修改个人资料">
        <div class="nav-avatar">{{ myAvatar }}</div>
        <span class="nav-status-dot" :class="{ online: true }"></span>
      </div>

      <!-- Navigation Tabs -->
      <div class="nav-tabs">
        <button 
          class="nav-tab-btn" 
          :class="{ active: activeTab === 'friends' }" 
          @click="activeTab = 'friends'"
          :title="t('tab_friends')"
        >
          <!-- Chat / Friends Icon -->
          <svg viewBox="0 0 24 24" class="nav-icon">
            <path fill="currentColor" d="M12 2C6.48 2 2 6.48 2 12c0 2.2.73 4.22 1.96 5.86L3 22l4.3-1.12C8.75 21.52 10.33 22 12 22c5.52 0 10-4.48 10-10S17.52 2 12 2zm1 14h-2v-2h2v2zm0-4h-2V7h2v5z"/>
          </svg>
        </button>
        <button 
          class="nav-tab-btn" 
          :class="{ active: activeTab === 'groups' }" 
          @click="activeTab = 'groups'"
          :title="t('tab_groups')"
        >
          <!-- Groups Icon -->
          <svg viewBox="0 0 24 24" class="nav-icon">
            <path fill="currentColor" d="M16 11c1.66 0 2.99-1.34 2.99-3S17.66 5 16 5s-3 1.34-3 3 1.34 3 3 3zm-8 0c1.66 0 2.99-1.34 2.99-3S9.66 5 8 5 5 6.34 5 8s1.34 3 3 3zm0 2c-2.33 0-7 1.17-7 3.5V19h14v-2.5c0-2.33-4.67-3.5-7-3.5zm8 0c-.29 0-.62.02-.97.05 1.16.84 1.97 1.97 1.97 3.45V19h6v-2.5c0-2.33-4.67-3.5-7-3.5z"/>
          </svg>
        </button>
      </div>

      <!-- Settings / Theme / Logout at the bottom -->
      <div style="display: flex; flex-direction: column; gap: 12px; align-items: center;">
        <!-- Theme Toggle Button -->
        <button class="nav-tab-btn" @click="toggleTheme" :title="isLightTheme ? 'Switch to Dark Mode' : 'Switch to Light Mode'">
          <!-- Sun Icon (Active in Light Mode) -->
          <svg v-if="isLightTheme" viewBox="0 0 24 24" class="nav-icon sun-icon-style">
            <circle cx="12" cy="12" r="5" fill="currentColor"/>
            <path stroke="currentColor" stroke-width="2" d="M12 1v2M12 21v2M4.22 4.22l1.42 1.42M18.36 18.36l1.42 1.42M1 12h2M21 12h2M4.22 19.78l1.42-1.42M18.36 5.64l1.42-1.42"/>
          </svg>
          <!-- Moon Icon (Active in Dark Mode) -->
          <svg v-else viewBox="0 0 24 24" class="nav-icon moon-icon-style">
            <path fill="currentColor" d="M12 3c.132 0 .263 0 .393.007a7.5 7.5 0 0 0 7.92 12.446A9 9 0 1 1 12 2.999z"/>
          </svg>
        </button>

        <!-- Logout Button -->
        <button class="nav-logout-btn" @click="handleLogout" :title="t('sidebar_logout')">
          <svg viewBox="0 0 24 24" class="nav-icon">
            <path fill="currentColor" d="M10.09 15.59L11.5 17l5-5-5-5-1.41 1.41L12.67 11H3v2h9.67l-2.58 2.59zM19 3H5c-1.11 0-2 .9-2 2v4h2V5h14v14H5v-4H3v4c0 1.1.89 2 2 2h14c1.1 0 2-.9 2-2V5c0-1.1-.9-2-2-2z"/>
          </svg>
        </button>
      </div>
    </div>

    <!-- 2. Right List Panel (Chat / Contacts list) -->
    <div class="list-panel">
      <!-- Search Box / Header actions -->
      <div class="header-search-box">
        <div class="search-input-wrapper">
          <div class="search-field-container">
            <input 
              type="text" 
              v-model="friendIdInput" 
              :placeholder="activeTab === 'friends' ? t('placeholder_add_friend') : t('tab_groups')" 
              @keyup.enter="handleAddFriend"
            >
            <!-- Clear Input Button (Cross) -->
            <button 
              v-if="friendIdInput" 
              class="search-clear-btn" 
              @click="friendIdInput = ''" 
              title="Clear"
            >
              &times;
            </button>
          </div>
          <button v-if="activeTab === 'friends'" class="search-add-btn" @click="handleAddFriend" title="Add Friend">+</button>
          <button v-else class="search-add-btn" @click="$emit('showCreateGroup')" title="Create Group">+</button>
        </div>
      </div>

      <!-- Friends List scroll list -->
      <div v-if="activeTab === 'friends'" class="list-items-container">
        <!-- 新的朋友入口 -->
        <div 
          class="list-item new-friends-item"
          :class="{ active: currentChat && currentChat.type === 'new_friends' }"
          @click="selectChat('new_friends', 'new_friends')"
        >
          <div class="item-avatar-wrapper">
            <div class="item-avatar new-friends-avatar">👥</div>
          </div>
          <div class="item-content">
            <div class="item-header-row">
              <span class="item-name">新的朋友</span>
            </div>
            <span class="item-msg-snippet">查看收到的好友申请</span>
          </div>
          <span v-if="pendingRequests.length > 0" class="item-unread-badge pending-badge">
            {{ pendingRequests.length }}
          </span>
        </div>

        <div 
          v-for="friend in sortedFriends" 
          :key="friend" 
          class="list-item"
          :class="{ 
            active: currentChat && currentChat.type === 'single' && currentChat.id === friend, 
            offline: !getFriendProfile(friend).online,
            pinned: isPinned(friend)
          }"
          @click="selectChat('single', friend)"
          @contextmenu.prevent="openContextMenu($event, friend)"
        >
          <div class="item-avatar-wrapper">
            <div class="item-avatar">{{ getFriendProfile(friend).avatar }}</div>
            <span class="item-status-dot" :class="{ online: getFriendProfile(friend).online }"></span>
          </div>
          <div class="item-content">
            <div class="item-header-row">
              <span class="item-name">
                {{ getFriendProfile(friend).remark || getFriendProfile(friend).username }}
                <span v-if="isPinned(friend)" class="pin-indicator">📌</span>
              </span>
              <span class="item-time">12:30</span>
            </div>
            <span class="item-msg-snippet">{{ getFriendProfile(friend).signature || '[个性签名]' }}</span>
          </div>
          <span v-if="unreadCount['single:' + friend]" class="item-unread-badge">
            {{ unreadCount['single:' + friend] }}
          </span>
        </div>
        <div v-if="friends.size === 0" class="empty-list-text">{{ t('empty_friends') }}</div>
      </div>

      <!-- Groups List scroll list -->
      <div v-if="activeTab === 'groups'" class="list-items-container">
        <div 
          v-for="group in groups" 
          :key="group.id || group.groupId" 
          class="list-item"
          :class="{ active: currentChat && currentChat.type === 'group' && (currentChat.id === group.id || currentChat.id === group.groupId) }"
          @click="selectChat('group', group.id || group.groupId)"
        >
          <div class="item-avatar-wrapper">
            <div class="item-avatar group-avatar-style">{{ (group.name || group.groupName || '群聊').substring(0, 2).toUpperCase() }}</div>
          </div>
          <div class="item-content">
            <div class="item-header-row">
              <span class="item-name">{{ group.name || group.groupName || (group.id || group.groupId) }}</span>
              <span class="item-time">12:30</span>
            </div>
            <span class="item-msg-snippet">群聊已开启</span>
          </div>
          <span v-if="unreadCount['group:' + (group.id || group.groupId)]" class="item-unread-badge">
            {{ unreadCount['group:' + (group.id || group.groupId)] }}
          </span>
        </div>
        <div v-if="groups.length === 0" class="empty-list-text">{{ t('empty_groups') }}</div>
      </div>
    </div>

    <!-- Custom Context Menu for Friend Item Options -->
    <div 
      v-if="showContextMenu" 
      class="context-menu" 
      :style="{ top: menuY + 'px', left: menuX + 'px' }"
      @click.stop
    >
      <div class="context-menu-item" @click="handleTogglePin(menuFriendId)">
        <span>📌</span> {{ isPinned(menuFriendId) ? '取消置顶' : '置顶会话' }}
      </div>
      <div class="context-menu-item" @click="handleEditRemark(menuFriendId)">
        <span>✏️</span> 修改备注
      </div>
      <div class="context-menu-divider"></div>
      <div class="context-menu-item delete" @click="handleDeleteFriend(menuFriendId)">
        <span>🗑️</span> 删除好友
      </div>
    </div>
  </aside>
</template>

<script>
import { ref, computed, onMounted, onUnmounted } from 'vue';
import imClient from '../services/imClient';
import { i18n } from '../services/i18n';
import { toast } from '../services/toast';

export default {
  name: 'Sidebar',
  props: {
    currentChat: Object,
    unreadCount: Object
  },
  emits: ['selectChat', 'showCreateGroup', 'showProfile', 'editRemark'],
  setup(props, { emit }) {
    const myUserId = imClient.myUserId;
    const myUsername = imClient.myUsername;
    const myAvatar = imClient.myAvatar;
    const friends = imClient.friends;
    const friendProfilesMap = imClient.friendProfilesMap;
    const pendingRequests = imClient.pendingRequests;
    const groups = imClient.groups;

    const activeTab = ref('friends');
    const friendIdInput = ref('');

    const handleAddFriend = () => {
      const id = friendIdInput.value.trim();
      if (!id) return;
      if (id === myUserId.value) {
        toast.error(i18n.t('alert_add_self'));
        return;
      }
      imClient.addFriend(id);
      // 点击添加后不清除输入框，允许无此用户时保留输入内容。用户可通过输入框内的叉叉手动清除。
    };

    const getFriendProfile = (friendId) => {
      if (!friendId) return { userId: '', username: '', avatar: '👤' };
      const p = friendProfilesMap.value[friendId.toLowerCase()];
      return p ? p : { userId: friendId, username: friendId, avatar: '👤' };
    };

    const selectChat = (type, id) => {
      emit('selectChat', { type, id });
    };

    const handleLogout = () => {
      imClient.disconnect();
    };

    const openProfileModal = () => {
      emit('showProfile');
    };

    const handleEditRemark = (friendId) => {
      closeContextMenu();
      emit('editRemark', friendId);
    };

    const isLightTheme = ref(document.body.classList.contains('light-theme'));
    const toggleTheme = () => {
      isLightTheme.value = !isLightTheme.value;
      if (isLightTheme.value) {
        document.body.classList.add('light-theme');
        localStorage.setItem('im_theme', 'light');
      } else {
        document.body.classList.remove('light-theme');
        localStorage.setItem('im_theme', 'dark');
      }
    };

    // --- Right-Click Context Menu, Pin, and Delete logic ---
    const pinnedChats = ref(new Set(JSON.parse(localStorage.getItem('im_pinned_chats:' + myUserId.value) || '[]')));

    const savePinnedChats = () => {
      localStorage.setItem('im_pinned_chats:' + myUserId.value, JSON.stringify(Array.from(pinnedChats.value)));
    };

    const isPinned = (friendId) => {
      return pinnedChats.value.has(friendId);
    };

    const handleTogglePin = (friendId) => {
      if (pinnedChats.value.has(friendId)) {
        pinnedChats.value.delete(friendId);
        toast.info('已取消置顶');
      } else {
        pinnedChats.value.add(friendId);
        toast.success('会话已置顶');
      }
      savePinnedChats();
      closeContextMenu();
    };

    const handleDeleteFriend = async (friendId) => {
      closeContextMenu();
      const agree = confirm(`确定要删除好友【${friendId}】吗？删除后双方关系解除。`);
      if (!agree) return;

      const success = await imClient.deleteFriend(friendId);
      if (success) {
        toast.success('删除好友成功');
        // 如果当前正好选中了这个好友，清除聊天框
        if (props.currentChat && props.currentChat.type === 'single' && props.currentChat.id === friendId) {
          emit('selectChat', { type: null, id: null });
        }
      } else {
        toast.error('删除好友失败，请重试');
      }
    };

    const showContextMenu = ref(false);
    const menuX = ref(0);
    const menuY = ref(0);
    const menuFriendId = ref(null);

    const openContextMenu = (e, friendId) => {
      const container = document.querySelector('.sidebar-container');
      if (container) {
        const rect = container.getBoundingClientRect();
        menuX.value = e.clientX - rect.left;
        menuY.value = e.clientY - rect.top;
      } else {
        menuX.value = e.clientX;
        menuY.value = e.clientY;
      }
      menuFriendId.value = friendId;
      showContextMenu.value = true;
    };

    const closeContextMenu = () => {
      showContextMenu.value = false;
    };

    const sortedFriends = computed(() => {
      const list = Array.from(friends.value);
      return list.sort((a, b) => {
        // 1. 置顶状态优先级最高
        const aPinned = isPinned(a) ? 1 : 0;
        const bPinned = isPinned(b) ? 1 : 0;
        if (aPinned !== bPinned) {
          return bPinned - aPinned;
        }

        // 2. 在线状态优先级次之（在线人员排在前面）
        const aOnline = getFriendProfile(a).online ? 1 : 0;
        const bOnline = getFriendProfile(b).online ? 1 : 0;
        return bOnline - aOnline;
      });
    });

    onMounted(() => {
      window.addEventListener('click', closeContextMenu);
    });

    onUnmounted(() => {
      window.removeEventListener('click', closeContextMenu);
    });

    return {
      t: i18n.t,
      myUserId,
      myUsername,
      myAvatar,
      friends,
      friendProfilesMap,
      pendingRequests,
      groups,
      activeTab,
      friendIdInput,
      handleAddFriend,
      getFriendProfile,
      selectChat,
      handleLogout,
      isLightTheme,
      toggleTheme,
      sortedFriends,
      isPinned,
      pinnedChats,
      handleTogglePin,
      handleDeleteFriend,
      showContextMenu,
      menuX,
      menuY,
      menuFriendId,
      openContextMenu,
      closeContextMenu,
      openProfileModal,
      handleEditRemark
    };
  }
};
</script>

<style scoped>
.sidebar-container {
  display: flex;
  width: 320px;
  height: 100%;
  background: var(--bg-sidebar);
  border-right: 1px solid var(--border-sidebar);
  position: relative;
}

/* 1. Left Narrow Menu Bar */
.nav-bar {
  width: 68px;
  height: 100%;
  background: var(--bg-nav);
  display: flex;
  flex-direction: column;
  align-items: center;
  padding: 24px 0 20px 0;
  gap: 32px;
  border-right: 1px solid rgba(255, 255, 255, 0.03);
}

.nav-avatar-wrapper {
  position: relative;
  margin-bottom: 8px;
}

.nav-avatar {
  width: 40px;
  height: 40px;
  border-radius: 8px; /* Smooth square */
  background: linear-gradient(135deg, #6366f1 0%, #4f46e5 100%);
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 22px;
  color: #ffffff;
  font-weight: bold;
  box-shadow: 0 4px 12px rgba(99, 102, 241, 0.4);
}

.nav-status-dot {
  position: absolute;
  bottom: -2px;
  right: -2px;
  width: 9px;
  height: 9px;
  border-radius: 50%;
  background: #10b981;
  border: 1.5px solid #0a0f1e;
  box-shadow: 0 0 8px #10b981;
}

.nav-tabs {
  flex: 1;
  display: flex;
  flex-direction: column;
  gap: 20px;
  align-items: center;
}

.nav-tab-btn {
  background: none;
  border: none;
  color: var(--text-nav-inactive);
  cursor: pointer;
  padding: 10px;
  border-radius: 10px;
  transition: all 0.3s cubic-bezier(0.4, 0, 0.2, 1);
  display: flex;
  align-items: center;
  justify-content: center;
}

.nav-tab-btn:hover {
  color: #ffffff;
  background: rgba(255, 255, 255, 0.05);
}

.nav-tab-btn.active {
  color: #ffffff !important;
  background: rgba(99, 102, 241, 0.2) !important;
  box-shadow: inset 0 0 10px rgba(99, 102, 241, 0.25);
  border-left: 2px solid #818cf8;
  border-radius: 4px 10px 10px 4px;
}

.nav-icon {
  width: 22px;
  height: 22px;
}

.nav-logout-btn {
  background: none;
  border: none;
  color: var(--text-nav-inactive);
  cursor: pointer;
  padding: 10px;
  border-radius: 10px;
  transition: all 0.2s ease;
  display: flex;
  align-items: center;
  justify-content: center;
}

.nav-logout-btn:hover {
  color: #f43f5e;
  background: rgba(244, 63, 94, 0.1);
}


/* 2. Right List Panel */
.list-panel {
  flex: 1;
  display: flex;
  flex-direction: column;
  height: 100%;
}

.header-search-box {
  padding: 24px 16px 14px 16px;
}

.search-input-wrapper {
  display: flex;
  gap: 8px;
}

.search-field-container {
  position: relative;
  flex: 1;
  display: flex;
  align-items: center;
}

.search-field-container input {
  width: 100%;
  height: 32px;
  background: var(--bg-sidebar-input);
  border: 1px solid var(--border-sidebar-input);
  border-radius: 6px;
  padding: 6px 28px 6px 12px;
  font-size: 13px;
  color: var(--text-sidebar-primary);
  outline: none;
  transition: all 0.25s ease;
}

.search-field-container input:focus {
  background: var(--bg-sidebar-input);
  border-color: #6366f1;
  box-shadow: 0 0 8px rgba(99, 102, 241, 0.3);
}

.search-clear-btn {
  position: absolute;
  right: 8px;
  background: none;
  border: none;
  color: var(--text-sidebar-secondary);
  font-size: 18px;
  font-weight: bold;
  cursor: pointer;
  padding: 0;
  display: flex;
  align-items: center;
  justify-content: center;
  height: 100%;
  transition: color 0.2s ease;
}

.search-clear-btn:hover {
  color: #ef4444;
}

.search-add-btn {
  width: 32px;
  height: 32px;
  background: var(--bg-sidebar-input);
  border: 1px solid var(--border-sidebar-input);
  border-radius: 6px;
  color: #9ca3af;
  font-size: 18px;
  font-weight: 500;
  cursor: pointer;
  display: flex;
  align-items: center;
  justify-content: center;
  transition: all 0.2s ease;
}

.search-add-btn:hover {
  background: #6366f1;
  color: #ffffff;
  border-color: #6366f1;
  box-shadow: 0 4px 10px rgba(99, 102, 241, 0.3);
}

.list-items-container {
  flex: 1;
  overflow-y: auto;
  padding: 0 8px;
}

/* Premium List Items */
.list-item {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 10px 12px;
  margin-bottom: 4px;
  border-radius: 8px;
  cursor: pointer;
  transition: all 0.2s cubic-bezier(0.4, 0, 0.2, 1);
  position: relative;
  border: 1px solid transparent;
}

.list-item:hover {
  background: var(--bg-sidebar-item-hover);
}

.list-item.active {
  background: var(--bg-sidebar-item-active);
  border-color: rgba(99, 102, 241, 0.15);
}

.item-avatar-wrapper {
  position: relative;
}

.item-avatar {
  width: 42px;
  height: 42px;
  border-radius: 6px; /* Smooth square */
  background: rgba(31, 41, 55, 0.7);
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 22px;
  border: 1px solid rgba(255, 255, 255, 0.05);
}

.group-avatar-style {
  background: linear-gradient(135deg, #3b82f6 0%, #1d4ed8 100%);
  color: #ffffff;
  font-size: 13px;
  font-weight: bold;
}

.new-friends-avatar {
  background: linear-gradient(135deg, #10b981 0%, #059669 100%);
  color: #ffffff;
}

.item-status-dot {
  position: absolute;
  bottom: -2px;
  right: -2px;
  width: 9px;
  height: 9px;
  border-radius: 50%;
  background: #4b5563;
  border: 1.5px solid #111827;
  transition: background 0.3s;
}

@keyframes pulse-emerald {
  0% { box-shadow: 0 0 0 0 rgba(16, 185, 129, 0.6); }
  70% { box-shadow: 0 0 0 6px rgba(16, 185, 129, 0); }
  100% { box-shadow: 0 0 0 0 rgba(16, 185, 129, 0); }
}

.item-status-dot.online {
  background: #10b981;
  animation: pulse-emerald 2.5s infinite;
  box-shadow: 0 0 4px #10b981;
}

.item-content {
  flex: 1;
  display: flex;
  flex-direction: column;
  gap: 5px;
  min-width: 0;
}

.item-header-row {
  display: flex;
  justify-content: space-between;
  align-items: baseline;
}

.item-name {
  font-size: 14px;
  color: var(--text-sidebar-primary);
  font-weight: 500;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.item-time {
  font-size: 11px;
  color: #6b7280;
}

.item-msg-snippet {
  font-size: 12px;
  color: var(--text-sidebar-secondary);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.item-unread-badge {
  position: absolute;
  bottom: 10px;
  right: 12px;
  background: linear-gradient(135deg, #f43f5e 0%, #e11d48 100%);
  color: #ffffff;
  font-size: 10px;
  font-weight: bold;
  border-radius: 10px;
  padding: 1px 6px;
  box-shadow: 0 2px 6px rgba(225, 29, 72, 0.4);
}

.empty-list-text {
  text-align: center;
  color: var(--text-sidebar-secondary);
  font-size: 12px;
  margin-top: 48px;
}

.list-item.offline {
  opacity: 0.55;
}

.list-item.offline:hover {
  opacity: 0.95;
}

/* ========================================================
   CUSTOM CONTEXT MENU & PINNING STYLES
   ======================================================== */
.context-menu {
  position: absolute;
  background: rgba(30, 41, 59, 0.92);
  backdrop-filter: blur(12px);
  -webkit-backdrop-filter: blur(12px);
  border: 1px solid rgba(255, 255, 255, 0.08);
  box-shadow: 0 10px 30px rgba(0, 0, 0, 0.4);
  border-radius: 8px;
  width: 140px;
  padding: 4px 0;
  z-index: 99999;
  animation: contextMenuFade 0.15s ease-out;
}

body.light-theme .context-menu {
  background: rgba(255, 255, 255, 0.96);
  border-color: rgba(0, 0, 0, 0.08);
  box-shadow: 0 10px 30px rgba(0, 0, 0, 0.08);
}

.context-menu-item {
  padding: 8px 16px;
  font-size: 12px;
  color: #f3f4f6;
  cursor: pointer;
  display: flex;
  align-items: center;
  gap: 8px;
  transition: background 0.2s ease;
  user-select: none;
}

body.light-theme .context-menu-item {
  color: #1e293b;
}

.context-menu-item:hover {
  background: rgba(99, 102, 241, 0.15);
}

body.light-theme .context-menu-item:hover {
  background: rgba(99, 102, 241, 0.08);
}

.context-menu-item.delete {
  color: #ef4444;
}

.context-menu-item.delete:hover {
  background: rgba(239, 68, 68, 0.15);
}

.context-menu-divider {
  height: 1px;
  background: rgba(255, 255, 255, 0.08);
  margin: 4px 0;
}

body.light-theme .context-menu-divider {
  background: rgba(0, 0, 0, 0.05);
}

.pin-indicator {
  font-size: 10px;
  margin-left: 6px;
  display: inline-block;
  transform: rotate(45deg);
  opacity: 0.8;
}

.list-item.pinned {
  background: rgba(99, 102, 241, 0.07);
}

body.light-theme .list-item.pinned {
  background: rgba(99, 102, 241, 0.04);
}

@keyframes contextMenuFade {
  from {
    opacity: 0;
    transform: scale(0.95);
  }
  to {
    opacity: 1;
    transform: scale(1);
  }
}
</style>
