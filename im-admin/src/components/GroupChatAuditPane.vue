<template>
  <div class="tab-pane">
    <div class="table-filter-bar">
      <el-select v-model="filter.groupId" placeholder="选择或输入群组 ID" style="width: 240px;" filterable clearable>
        <el-option 
          v-for="grp in allGroupList" 
          :key="grp.groupId" 
          :label="grp.groupName + ' (' + grp.groupId + ')'" 
          :value="grp.groupId" 
        />
      </el-select>
      <el-input v-model="filter.senderId" placeholder="发言人 ID" style="width: 180px; margin-left: 10px;" clearable />
      <el-input v-model="filter.keyword" placeholder="消息内容关键词" style="width: 220px; margin-left: 10px;" clearable />
      <el-button type="primary" style="margin-left: 10px;" @click="onSearch">检索日志</el-button>
    </div>

    <el-table :data="messages" border stripe v-loading="loading" style="width: 100%; margin-top: 16px;">
      <el-table-column prop="id" label="日志 ID" width="90" align="center" />
      <el-table-column label="目标群组" width="200">
        <template #default="scope">
          <span style="font-weight: 600; color: #2563eb;">{{ scope.row.groupName || scope.row.groupId }}</span>
          <div style="font-size: 12px; color: #64748b;">ID: {{ scope.row.groupId }}</div>
        </template>
      </el-table-column>
      <el-table-column label="发言成员" width="200">
        <template #default="scope">
          <span style="font-weight: 600;">{{ scope.row.senderNickname || scope.row.senderId }}</span>
          <div style="font-size: 12px; color: #64748b;">ID: {{ scope.row.senderId }}</div>
        </template>
      </el-table-column>
      <el-table-column prop="content" label="群聊内容" min-width="260" show-overflow-tooltip />
      <el-table-column prop="createdTime" label="发言时间" width="180" />
      <el-table-column label="审计与治理" width="220" fixed="right">
        <template #default="scope">
          <el-button size="small" type="primary" plain @click="$emit('openContext', scope.row.groupId)">
            讨论记录
          </el-button>
          <el-button size="small" type="warning" plain @click="$emit('openManage', scope.row.groupId)">
            成员治理
          </el-button>
        </template>
      </el-table-column>
    </el-table>
  </div>
</template>

<script setup>
import { reactive } from 'vue';

defineProps({
  allGroupList: {
    type: Array,
    default: () => []
  },
  messages: {
    type: Array,
    default: () => []
  },
  loading: {
    type: Boolean,
    default: false
  }
});

const emit = defineEmits(['search', 'openContext', 'openManage']);

const filter = reactive({
  groupId: '',
  senderId: '',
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
