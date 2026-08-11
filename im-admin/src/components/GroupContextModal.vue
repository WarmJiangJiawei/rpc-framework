<template>
  <el-dialog 
    :model-value="visible" 
    title="群聊历史讨论记录调取" 
    width="650px"
    @update:model-value="$emit('update:visible', $event)"
  >
    <div class="bubble-chat-box">
      <div 
        v-for="msg in messages" 
        :key="msg.id" 
        class="chat-bubble-row"
      >
        <div class="bubble-content-wrapper">
          <span class="bubble-sender">{{ msg.senderNickname || msg.senderId }} ({{ msg.createdTime }})</span>
          <div class="bubble-text">{{ msg.content }}</div>
        </div>
      </div>
      <div v-if="messages.length === 0" class="empty-txt">该群聊暂无发言记录</div>
    </div>
  </el-dialog>
</template>

<script setup>
defineProps({
  visible: {
    type: Boolean,
    default: false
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

.bubble-content-wrapper {
  display: flex;
  flex-direction: column;
  max-width: 75%;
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

.empty-txt {
  color: #94a3b8;
  font-size: 12px;
  text-align: center;
  padding: 20px 0;
}
</style>
