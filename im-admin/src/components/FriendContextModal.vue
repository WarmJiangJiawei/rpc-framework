<template>
  <el-dialog 
    :model-value="visible" 
    title="私聊历史对话调取还原" 
    width="600px"
    @update:model-value="$emit('update:visible', $event)"
  >
    <div class="bubble-chat-box">
      <div 
        v-for="msg in messages" 
        :key="msg.id" 
        class="chat-bubble-row"
        :class="{ self: msg.senderId === user1 }"
      >
        <div class="bubble-content-wrapper">
          <span class="bubble-sender">{{ msg.senderNickname || msg.senderId }} ({{ msg.createdTime }})</span>
          <div class="bubble-text">{{ msg.content }}</div>
        </div>
      </div>
      <div v-if="messages.length === 0" class="empty-txt">暂无历史记录</div>
    </div>
  </el-dialog>
</template>

<script setup>
defineProps({
  visible: {
    type: Boolean,
    default: false
  },
  user1: {
    type: String,
    default: ''
  },
  messages: {
    type: Array,
    default: () => []
  }
});

defineEmits(['update:visible']);
</script>

<style scoped>
.bubble-chat-box {
  max-height: 420px;
  overflow-y: auto;
  padding: 16px;
  background-color: #f8fafc;
  border-radius: 8px;
  border: 1px solid #e2e8f0;
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.chat-bubble-row {
  display: flex;
}

.chat-bubble-row.self {
  flex-direction: row-reverse;
}

.bubble-content-wrapper {
  display: flex;
  flex-direction: column;
  max-width: 75%;
}

.chat-bubble-row.self .bubble-content-wrapper {
  align-items: flex-end;
}

.bubble-sender {
  font-size: 11px;
  color: #64748b;
  margin-bottom: 4px;
}

.bubble-text {
  background-color: #ffffff;
  color: #0f172a;
  border: 1px solid #e2e8f0;
  padding: 8px 14px;
  border-radius: 8px;
  font-size: 13px;
  line-height: 1.5;
  word-break: break-word;
  box-shadow: 0 1px 2px rgba(0, 0, 0, 0.03);
}

.chat-bubble-row.self .bubble-text {
  background-color: #2563eb;
  color: #ffffff;
  border: none;
}

.empty-txt {
  color: #94a3b8;
  font-size: 12px;
  text-align: center;
  padding: 20px 0;
}
</style>
