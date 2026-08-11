<template>
  <div class="tab-pane">
    <div class="table-filter-bar">
      <el-input v-model="filter.user1" placeholder="发送人 User ID" style="width: 180px;" clearable />
      <el-input v-model="filter.user2" placeholder="接收人 User ID" style="width: 180px; margin-left: 10px;" clearable />
      <el-input v-model="filter.keyword" placeholder="消息关键词内容" style="width: 220px; margin-left: 10px;" clearable />
      <el-button type="primary" style="margin-left: 10px;" @click="onSearch">检索日志</el-button>
    </div>

    <el-table :data="messages" border stripe v-loading="loading" style="width: 100%; margin-top: 16px;">
      <el-table-column prop="id" label="日志 ID" width="90" align="center" />
      <el-table-column label="发送人" width="200">
        <template #default="scope">
          <span style="font-weight: 600;">{{ scope.row.senderNickname || scope.row.senderId }}</span>
          <div style="font-size: 12px; color: #64748b;">ID: {{ scope.row.senderId }}</div>
        </template>
      </el-table-column>
      <el-table-column label="接收人" width="200">
        <template #default="scope">
          <span style="font-weight: 600;">{{ scope.row.receiverNickname || scope.row.receiverId }}</span>
          <div style="font-size: 12px; color: #64748b;">ID: {{ scope.row.receiverId }}</div>
        </template>
      </el-table-column>
      <el-table-column prop="content" label="消息内容" min-width="260" show-overflow-tooltip />
      <el-table-column prop="createdTime" label="发送时间" width="180" />
      <el-table-column label="审计操作" width="150" fixed="right">
        <template #default="scope">
          <el-button size="small" type="primary" plain @click="$emit('openContext', scope.row.senderId, scope.row.receiverId)">
            对话调取
          </el-button>
        </template>
      </el-table-column>
    </el-table>
  </div>
</template>

<script setup>
import { reactive } from 'vue';

defineProps({
  messages: {
    type: Array,
    default: () => []
  },
  loading: {
    type: Boolean,
    default: false
  }
});

const emit = defineEmits(['search', 'openContext']);

const filter = reactive({
  user1: '',
  user2: '',
  keyword: ''
});

const onSearch = () => {
  emit('search', { ...filter });
};
</script>

<style scoped>
.table-filter-bar {
  display: flex;
  align-items: center;
  background-color: #ffffff;
  padding: 14px 20px;
  border-radius: 8px;
  border: 1px solid #e2e8f0;
}
</style>
