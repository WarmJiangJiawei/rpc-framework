<template>
  <main class="chat-area">
    <div v-if="currentChat" class="chat-wrapper">
      <!-- Chat Header -->
      <header class="chat-header">
        <div class="header-info">
          <h2>
            {{ currentChat.type === 'single' 
                ? getFriendProfile(currentChat.id).avatar + ' ' + (getFriendProfile(currentChat.id).remark ? getFriendProfile(currentChat.id).remark + ' (' + getFriendProfile(currentChat.id).username + ')' : getFriendProfile(currentChat.id).username)
                : '👥 ' + getGroupName(currentChat.id) }}
          </h2>
          <span class="session-info" v-if="currentChat.type === 'group'">
            {{ getGroupMembers(currentChat.id).length }} 人
            <button class="btn-group-detail-header" @click="showGroupDetailModal = true" title="群详情与成员列表">⚙️ 群详情</button>
          </span>
          <span class="session-info profile-info" v-else>
            <span class="status-badge" :class="{ online: getFriendProfile(currentChat.id).online }">
              {{ getFriendProfile(currentChat.id).online ? '在线' : '离线' }}
            </span>
            <span v-if="getFriendProfile(currentChat.id).signature" class="sig-text" :title="getFriendProfile(currentChat.id).signature">
              - “{{ getFriendProfile(currentChat.id).signature }}”
            </span>
          </span>
        </div>
      </header>

      <!-- Message History -->
      <div class="message-history" ref="messageBox">
        <div 
          v-for="(msg, idx) in activeMessages" 
          :key="idx" 
        >
          <!-- 系统进群/退群等提示消息 -->
          <div v-if="isSystemNotice(msg)" class="system-notice-row">
            <span class="system-notice-pill">{{ getNoticeText(msg) }}</span>
          </div>

          <!-- 普通聊天消息 -->
          <div v-else class="message-row" :class="{ self: msg.fromUserId === myUserId }">
            <div class="msg-avatar">
              {{ getSenderAvatar(msg.fromUserId) }}
            </div>
            <div class="msg-bubble-wrapper">
              <span class="sender-name" v-if="msg.fromUserId !== myUserId">{{ getSenderName(msg.fromUserId) }}</span>
              <div class="msg-bubble" :class="'msg-type-' + msg.msgType">
                <!-- Text -->
                <div v-if="msg.msgType === 0">{{ msg.message || msg.content }}</div>
                <!-- Emoji -->
                <div v-else-if="msg.msgType === 1" class="emoji-message">{{ msg.message || msg.content }}</div>
                <!-- Voice -->
                <div v-else-if="msg.msgType === 2" class="voice-message">
                  <button class="btn-play-voice" @click="playVoice(msg.message || msg.content)">
                    🔊 {{ t('btn_play_voice') }}
                  </button>
                </div>
              </div>
            </div>
          </div>
        </div>
      </div>

      <!-- Chat Footer / Inputs -->
      <footer class="chat-footer">
        <div class="toolbar">
          <!-- Emoji Picker -->
          <div class="emoji-picker-container">
            <button class="tool-btn" @click="toggleEmojiPicker">{{ t('tool_emoji') }}</button>
            <div v-if="showEmojiPicker" class="emoji-picker-dropdown">
              <span v-for="emoji in emojiList" :key="emoji" @click="sendEmoji(emoji)">{{ emoji }}</span>
            </div>
          </div>

          <!-- Voice Recorder -->
          <button 
            class="tool-btn btn-record" 
            :class="{ recording: isRecording }"
            @mousedown="startRecording"
            @mouseup="stopRecording"
            @mouseleave="stopRecording"
          >
            <span v-if="isRecording">{{ t('tool_voice_release') }}</span>
            <span v-else>{{ t('tool_voice_hold') }}</span>
          </button>
        </div>

        <!-- WeChat Input Box -->
        <div class="wechat-input-wrapper">
          <textarea 
            class="wechat-textarea"
            v-model="inputText" 
            :placeholder="t('placeholder_chat_input')" 
            @keydown.enter.exact.prevent="sendTextMessage"
            rows="3"
          ></textarea>
          <div class="wechat-send-actions">
            <span class="send-shortcut-tip">Enter 发送，Ctrl+Enter 换行</span>
            <button class="btn-send-wechat" @click="sendTextMessage" :disabled="!inputText.trim()">{{ t('btn_send') }}</button>
          </div>
        </div>
      </footer>
    </div>

    <!-- Default Placeholder -->
    <div v-else class="chat-placeholder">
      <span class="placeholder-icon">💬</span>
      <h2>{{ t('placeholder_title') }}</h2>
      <p>{{ t('placeholder_desc') }}</p>
    </div>

    <!-- Group Details Modal -->
    <div v-if="showGroupDetailModal && currentChat && currentChat.type === 'group'" class="modal-backdrop" @click="showGroupDetailModal = false">
      <div class="modal-card group-detail-card" @click.stop>
        <div class="modal-header">
          <h3>群聊详情 - {{ getGroupName(currentChat.id) }}</h3>
          <button class="modal-close-btn" @click="showGroupDetailModal = false">&times;</button>
        </div>
        <div class="modal-body">
          <div class="group-members-section">
            <div class="section-title">
              <span>群成员 ({{ getGroupMembers(currentChat.id).length }}人)</span>
              <button class="btn-add-member" @click="openAddMemberModal">+ 邀请好友</button>
            </div>
            <div class="members-grid">
              <div 
                v-for="mId in getGroupMembers(currentChat.id)" 
                :key="mId" 
                class="member-card"
              >
                <span class="member-avatar">{{ getSenderAvatar(mId) }}</span>
                <span class="member-name">{{ getSenderName(mId) }}</span>
              </div>
            </div>
          </div>

          <div class="group-actions-section">
            <button class="btn-leave-group" @click="handleLeaveGroup">退出群聊</button>
          </div>
        </div>
      </div>
    </div>

    <!-- Invite Friends to Group Modal -->
    <div v-if="showAddMemberModal" class="modal-backdrop" @click="showAddMemberModal = false">
      <div class="modal-card invite-card" @click.stop>
        <div class="modal-header">
          <h3>邀请好友加入群聊</h3>
          <button class="modal-close-btn" @click="showAddMemberModal = false">&times;</button>
        </div>
        <div class="modal-body">
          <div class="members-select-list">
            <div 
              v-for="friend in availableFriendsToInvite" 
              :key="friend" 
              class="select-item"
              :class="{ selected: selectedMembersToInvite.includes(friend) }"
              @click="toggleInviteMember(friend)"
            >
              <span class="chk"></span>
              <div class="friend-info">
                <span class="friend-avatar">{{ getFriendProfile(friend).avatar }}</span>
                <span class="member-id">{{ getFriendProfile(friend).remark || getFriendProfile(friend).username }}</span>
              </div>
            </div>
            <div v-if="availableFriendsToInvite.length === 0" class="empty-select">暂无其他好友可拉入</div>
          </div>
        </div>
        <div class="modal-footer">
          <button class="btn-cancel" @click="showAddMemberModal = false">取消</button>
          <button class="btn-confirm" @click="confirmAddMembers" :disabled="selectedMembersToInvite.length === 0">直接拉入</button>
        </div>
      </div>
    </div>
  </main>
</template>

<script>
import { ref, computed, nextTick, watch } from 'vue';
import imClient from '../services/imClient';
import { i18n } from '../services/i18n';

export default {
  name: 'ChatArea',
  props: {
    currentChat: Object
  },
  setup(props) {
    const myUserId = imClient.myUserId;
    const myUsername = imClient.myUsername;
    const myAvatar = imClient.myAvatar;
    const friendProfilesMap = imClient.friendProfilesMap;
    const groups = imClient.groups;
    const allMessages = imClient.allMessages;

    const inputText = ref('');
    const showEmojiPicker = ref(false);
    const isRecording = ref(false);
    const messageBox = ref(null);

    let mediaRecorder = null;
    let audioChunks = [];

    const emojiList = [
      '😀', '😂', '🤣', '😊', '😍', '🤔', '😎', '😭', 
      '👍', '👎', '👏', '🎉', '🔥', '❤️', '🌟', '🚀',
      '👀', '💤', '🤯', '👻', '👑', '🎂', '🍻', '🎈'
    ];

    // Compute active messages
    const activeMessages = computed(() => {
      if (!props.currentChat) return [];
      const key = `${props.currentChat.type}:${props.currentChat.id}`;
      return allMessages.value[key] || [];
    });

    // Auto scroll to bottom
    watch(activeMessages, () => {
      nextTick(() => {
        if (messageBox.value) {
          messageBox.value.scrollTop = messageBox.value.scrollHeight;
        }
      });
    }, { deep: true });

    // Group utilities
    const getGroupName = (groupId) => {
      if (!groupId) return '';
      const g = groups.value.find(item => item.id === groupId || item.groupId === groupId);
      if (g && (g.name || g.groupName)) {
        return g.name || g.groupName;
      }
      return groupId;
    };

    const getGroupMembers = (groupId) => {
      if (!groupId) return [];
      const g = groups.value.find(item => item.id === groupId || item.groupId === groupId);
      return g ? (g.members || g.memberIds || []) : [];
    };

    watch(() => props.currentChat, (newChat) => {
      if (newChat && newChat.type === 'group') {
        imClient.fetchGroupDetail(newChat.id);
      }
    }, { immediate: true });

    watch(showGroupDetailModal, (newVal) => {
      if (newVal && props.currentChat && props.currentChat.type === 'group') {
        imClient.fetchGroupDetail(props.currentChat.id);
      }
    });

    const getFriendProfile = (friendId) => {
      if (!friendId) return { userId: '', username: '', avatar: '👤', signature: '', online: false };
      const p = friendProfilesMap.value[friendId.trim().toLowerCase()];
      return p ? p : { userId: friendId, username: friendId, avatar: '👤', signature: '', online: false };
    };

    const getSenderAvatar = (senderId) => {
      if (senderId === myUserId.value) return myAvatar.value;
      return getFriendProfile(senderId).avatar;
    };

    const getSenderName = (senderId) => {
      if (senderId === myUserId.value) return myUsername.value;
      const p = getFriendProfile(senderId);
      return p.remark || p.username;
    };
    const showGroupDetailModal = ref(false);
    const showAddMemberModal = ref(false);
    const selectedMembersToInvite = ref([]);

    const availableFriendsToInvite = computed(() => {
      if (!props.currentChat || props.currentChat.type !== 'group') return [];
      const currentMembers = getGroupMembers(props.currentChat.id);
      return Array.from(imClient.friends.value).filter(f => !currentMembers.includes(f));
    });

    const toggleInviteMember = (friendId) => {
      const idx = selectedMembersToInvite.value.indexOf(friendId);
      if (idx === -1) {
        selectedMembersToInvite.value.push(friendId);
      } else {
        selectedMembersToInvite.value.splice(idx, 1);
      }
    };

    const openAddMemberModal = () => {
      selectedMembersToInvite.value = [];
      showAddMemberModal.value = true;
    };

    const confirmAddMembers = async () => {
      if (!props.currentChat || props.currentChat.type !== 'group' || selectedMembersToInvite.value.length === 0) return;
      const ok = await imClient.addMembersToGroup(props.currentChat.id, selectedMembersToInvite.value);
      if (ok) {
        showAddMemberModal.value = false;
        selectedMembersToInvite.value = [];
        imClient.fetchGroupDetail(props.currentChat.id);
      }
    };

    const handleLeaveGroup = async () => {
      if (!props.currentChat || props.currentChat.type !== 'group') return;
      if (confirm('确定要退出该群聊吗？')) {
        const ok = await imClient.leaveGroup(props.currentChat.id);
        if (ok) {
          showGroupDetailModal.value = false;
        }
      }
    };

    const isSystemNotice = (msg) => {
      if (!msg) return false;
      const sender = msg.fromUserId || msg.senderId;
      const text = msg.message || msg.content || '';
      return sender === 'system' || msg.msgType === 99 || text.includes('邀请了') || text.includes('退出了') || text.includes('创建了群聊');
    };

    const getNoticeText = (msg) => {
      return msg.message || msg.content || '';
    };
    // Actions
    const sendTextMessage = () => {
      const text = inputText.value.trim();
      if (!text || !props.currentChat) return;

      if (props.currentChat.type === 'single') {
        imClient.sendPrivateMessage(props.currentChat.id, text, 0);
      } else {
        imClient.sendGroupMessage(props.currentChat.id, text, 0);
      }
      inputText.value = '';
    };

    const toggleEmojiPicker = () => {
      showEmojiPicker.value = !showEmojiPicker.value;
    };

    const sendEmoji = (emoji) => {
      if (!props.currentChat) return;
      if (props.currentChat.type === 'single') {
        imClient.sendPrivateMessage(props.currentChat.id, emoji, 1);
      } else {
        imClient.sendGroupMessage(props.currentChat.id, emoji, 1);
      }
      showEmojiPicker.value = false;
    };

    // Voice record
    const startRecording = () => {
      if (isRecording.value) return;
      audioChunks = [];

      navigator.mediaDevices.getUserMedia({ audio: true })
        .then(stream => {
          mediaRecorder = new MediaRecorder(stream);
          mediaRecorder.ondataavailable = (event) => {
            audioChunks.push(event.data);
          };
          mediaRecorder.onstop = () => {
            const audioBlob = new Blob(audioChunks, { type: 'audio/webm' });
            const reader = new FileReader();
            reader.readAsDataURL(audioBlob);
            reader.onloadend = () => {
              const base64Audio = reader.result;
              if (props.currentChat.type === 'single') {
                imClient.sendPrivateMessage(props.currentChat.id, base64Audio, 2);
              } else {
                imClient.sendGroupMessage(props.currentChat.id, base64Audio, 2);
              }
            };
            stream.getTracks().forEach(track => track.stop());
          };
          mediaRecorder.start();
          isRecording.value = true;
        })
        .catch(err => {
          console.error('[IM-Web] Microphone error', err);
          alert(i18n.t('alert_mic_permission'));
        });
    };

    const stopRecording = () => {
      if (!isRecording.value) return;
      if (mediaRecorder && mediaRecorder.state !== 'inactive') {
        mediaRecorder.stop();
      }
      isRecording.value = false;
    };

    const playVoice = (base64Audio) => {
      try {
        const audio = new Audio(base64Audio);
        audio.play();
      } catch (e) {
        console.error('[IM-Web] Audio playback error', e);
      }
    };

    return {
      t: i18n.t,
      myUserId,
      inputText,
      showEmojiPicker,
      isRecording,
      messageBox,
      emojiList,
      activeMessages,
      getGroupName,
      getGroupMembers,
      getFriendProfile,
      getSenderAvatar,
      getSenderName,
      sendTextMessage,
      toggleEmojiPicker,
      sendEmoji,
      startRecording,
      stopRecording,
      playVoice,
      showGroupDetailModal,
      showAddMemberModal,
      selectedMembersToInvite,
      availableFriendsToInvite,
      toggleInviteMember,
      openAddMemberModal,
      confirmAddMembers,
      handleLeaveGroup,
      isSystemNotice,
      getNoticeText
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
  font-weight: 500;
}

.profile-info {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  background: none !important;
  padding: 0 !important;
  margin-left: 12px;
}

.status-badge {
  font-size: 11px;
  color: #94a3b8;
  background: rgba(148, 163, 184, 0.1);
  padding: 2px 8px;
  border-radius: 6px;
  font-weight: 600;
}

.status-badge.online {
  color: #10b981;
  background: rgba(16, 185, 129, 0.15);
}

.sig-text {
  font-size: 12px;
  color: var(--text-chat-secondary);
  font-style: italic;
  max-width: 250px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

/* History */
.message-history {
  flex: 1;
  overflow-y: auto;
  padding: 24px;
  background: var(--bg-chat-history);
  display: flex;
  flex-direction: column;
  gap: 20px;
}

.message-row {
  display: flex;
  gap: 12px;
  align-items: flex-start;
  max-width: 85%;
}

.message-row.self {
  align-self: flex-end;
  flex-direction: row-reverse;
}

.msg-avatar {
  width: 38px;
  height: 38px;
  border-radius: 6px; /* Smooth square */
  background: rgba(255, 255, 255, 0.05);
  border: 1px solid rgba(255, 255, 255, 0.08);
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 20px;
}

.msg-bubble-wrapper {
  display: flex;
  flex-direction: column;
}

.sender-name {
  font-size: 11px;
  color: var(--text-chat-secondary);
  margin-bottom: 4px;
  margin-left: 2px;
}

.msg-bubble {
  background: var(--bg-bubble-other);
  border-radius: 8px;
  padding: 10px 14px;
  font-size: 14px;
  color: var(--text-bubble-other);
  line-height: 1.6;
  word-break: break-all;
  position: relative;
  border: 1px solid var(--border-bubble-other);
}

.message-row.self .msg-bubble {
  background: var(--bg-bubble-self);
  color: var(--text-bubble-self);
  border-radius: 8px;
  border: none;
  box-shadow: 0 4px 14px rgba(99, 102, 241, 0.25);
}

/* Custom Message Types */
.msg-bubble.msg-type-1 {
  background: none !important;
  border: none !important;
  box-shadow: none !important;
  padding: 0 !important;
}

.emoji-message {
  font-size: 32px;
}

.btn-play-voice {
  background: rgba(255, 255, 255, 0.05);
  border: 1px solid rgba(255, 255, 255, 0.08);
  color: #f3f4f6;
  padding: 6px 14px;
  border-radius: 6px;
  font-size: 12px;
  cursor: pointer;
  display: flex;
  align-items: center;
  gap: 6px;
  transition: all 0.2s ease;
}

.btn-play-voice:hover {
  background: rgba(255, 255, 255, 0.1);
  border-color: rgba(255, 255, 255, 0.15);
}

.message-row.self .btn-play-voice {
  background: rgba(255, 255, 255, 0.15);
  border-color: rgba(255, 255, 255, 0.25);
  color: #ffffff;
}

.message-row.self .btn-play-voice:hover {
  background: rgba(255, 255, 255, 0.25);
}


/* Chat Footer / Toolbar */
.chat-footer {
  padding: 12px 24px 20px 24px;
  border-top: 1px solid var(--border-chat);
  background: var(--bg-chat-footer);
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.toolbar {
  display: flex;
  gap: 12px;
  position: relative;
  align-items: center;
}

.tool-btn {
  background: none;
  border: none;
  color: #9ca3af;
  font-size: 13px;
  font-weight: 500;
  cursor: pointer;
  padding: 4px 8px;
  border-radius: 4px;
  transition: all 0.2s ease;
}

.tool-btn:hover {
  color: #818cf8;
  background: rgba(255, 255, 255, 0.05);
}

.btn-record.recording {
  color: #f43f5e;
  font-weight: 700;
  animation: pulse 1s infinite alternate;
}

/* Emoji picker - Glassy Dark */
.emoji-picker-container {
  position: relative;
}

.emoji-picker-dropdown {
  position: absolute;
  bottom: 34px;
  left: 0;
  background: var(--bg-sidebar-input);
  backdrop-filter: blur(10px);
  border: 1px solid var(--border-sidebar-input);
  border-radius: 8px;
  padding: 10px;
  display: grid;
  grid-template-columns: repeat(8, 1fr);
  gap: 6px;
  box-shadow: 0 10px 25px rgba(0, 0, 0, 0.4);
  z-index: 100;
}

.emoji-picker-dropdown span {
  font-size: 20px;
  cursor: pointer;
  padding: 4px;
  border-radius: 6px;
  transition: all 0.15s ease;
  text-align: center;
}

.emoji-picker-dropdown span:hover {
  background: rgba(255, 255, 255, 0.1);
  transform: scale(1.15);
}

/* Input Area */
.wechat-input-wrapper {
  display: flex;
  flex-direction: column;
  gap: 8px;
  width: 100%;
}

.wechat-textarea {
  width: 100%;
  background: transparent;
  border: none;
  resize: none;
  outline: none;
  font-size: 14px;
  color: var(--text-chat-primary);
  font-family: inherit;
  line-height: 1.6;
}

.wechat-textarea::placeholder {
  color: rgba(255, 255, 255, 0.25);
}

.wechat-send-actions {
  display: flex;
  justify-content: flex-end;
  align-items: center;
  gap: 16px;
}

.send-shortcut-tip {
  font-size: 11px;
  color: #6b7280;
}

.btn-send-wechat {
  background: linear-gradient(135deg, #6366f1 0%, #4f46e5 100%);
  border: none;
  color: #ffffff;
  padding: 7px 20px;
  border-radius: 6px;
  font-size: 13px;
  font-weight: 500;
  cursor: pointer;
  transition: all 0.25s ease;
  box-shadow: 0 4px 12px rgba(99, 102, 241, 0.35);
}

.btn-send-wechat:hover:not(:disabled) {
  background: linear-gradient(135deg, #818cf8 0%, #6366f1 100%);
  box-shadow: 0 4px 16px rgba(99, 102, 241, 0.5);
}

.btn-send-wechat:disabled {
  background: var(--bg-btn-disabled);
  border: 1px solid var(--border-btn-disabled);
  color: var(--text-btn-disabled);
  box-shadow: none;
  cursor: not-allowed;
}

/* Placeholder */
.chat-placeholder {
  display: flex;
  flex-direction: column;
  justify-content: center;
  align-items: center;
  height: 100%;
  color: #4b5563;
  background: var(--bg-chat-history);
}

.placeholder-icon {
  font-size: 80px;
  margin-bottom: 20px;
  opacity: 0.15;
  filter: drop-shadow(0 0 10px rgba(99, 102, 241, 0.2));
}

.chat-placeholder h2 {
  font-size: 18px;
  font-weight: 500;
  color: #9ca3af;
  margin: 0;
}

.chat-placeholder p {
  font-size: 13px;
  color: #6b7280;
  margin-top: 8px;
}

@keyframes pulse {
  from { opacity: 1; }
  to { opacity: 0.5; }
}

.btn-group-detail-header {
  background: rgba(255, 255, 255, 0.08);
  border: 1px solid rgba(255, 255, 255, 0.12);
  color: var(--text-sidebar-secondary);
  border-radius: 4px;
  padding: 2px 8px;
  font-size: 11px;
  margin-left: 10px;
  cursor: pointer;
  transition: all 0.2s;
}

.btn-group-detail-header:hover {
  background: rgba(255, 255, 255, 0.18);
  color: #fff;
}

.system-notice-row {
  display: flex;
  justify-content: center;
  margin: 12px 0;
}

.system-notice-pill {
  background: rgba(0, 0, 0, 0.35);
  color: rgba(255, 255, 255, 0.65);
  font-size: 12px;
  padding: 4px 12px;
  border-radius: 12px;
  backdrop-filter: blur(4px);
}

.group-detail-card {
  width: 90%;
  max-width: 460px;
}

.group-members-section {
  margin-bottom: 20px;
}

.section-title {
  display: flex;
  justify-content: space-between;
  align-items: center;
  font-size: 13px;
  font-weight: 600;
  color: var(--text-sidebar-primary);
  margin-bottom: 12px;
}

.btn-add-member {
  background: rgba(99, 102, 241, 0.2);
  border: 1px solid rgba(99, 102, 241, 0.4);
  color: #818cf8;
  padding: 4px 10px;
  border-radius: 4px;
  font-size: 12px;
  cursor: pointer;
}

.members-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(70px, 1fr));
  gap: 12px;
  max-height: 240px;
  overflow-y: auto;
  padding-right: 4px;
}

.member-card {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 4px;
  padding: 8px 4px;
  background: rgba(255, 255, 255, 0.03);
  border-radius: 8px;
}

.member-avatar {
  font-size: 24px;
}

.member-name {
  font-size: 11px;
  color: var(--text-sidebar-secondary);
  text-overflow: ellipsis;
  overflow: hidden;
  white-space: nowrap;
  max-width: 60px;
}

.group-actions-section {
  display: flex;
  justify-content: center;
  padding-top: 10px;
  border-top: 1px solid rgba(255, 255, 255, 0.08);
}

.btn-leave-group {
  background: rgba(239, 68, 68, 0.15);
  border: 1px solid rgba(239, 68, 68, 0.3);
  color: #f87171;
  width: 100%;
  padding: 8px;
  border-radius: 6px;
  font-size: 13px;
  font-weight: 600;
  cursor: pointer;
  transition: all 0.2s;
}

.btn-leave-group:hover {
  background: rgba(239, 68, 68, 0.25);
}
</style>
