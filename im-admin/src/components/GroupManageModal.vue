<template>
  <el-dialog 
    :model-value="visible" 
    title="群组与成员治理控制台" 
    width="750px"
    @update:model-value="$emit('update:visible', $event)"
  >
    <div v-if="group" class="group-manage-box">
      <div class="group-meta-bar">
        <div>
          <h3 style="margin: 0; color: #0f172a; font-size: 16px;">{{ group.groupName || group.groupId }}</h3>
          <div style="font-size: 12px; color: #64748b; margin-top: 4px;">
            群 ID: <code>{{ group.groupId }}</code> | 群主: <strong>{{ group.ownerNickname || group.ownerId }}</strong>
          </div>
        </div>
        <el-button type="danger" size="small" @click="$emit('disband', group.groupId)">
          强制解散群组
        </el-button>
      </div>

      <div class="announcement-edit-box">
        <span style="font-size: 13px; font-weight: 600; color: #334155;">群公告设置:</span>
        <div style="display: flex; gap: 10px; margin-top: 8px;">
          <el-input v-model="localAnnouncement" placeholder="请输入更新的群公告内容" size="small" />
          <el-button type="primary" size="small" @click="$emit('updateAnnouncement', group.groupId, localAnnouncement)">保存公告</el-button>
        </div>
      </div>

      <el-divider content-position="left">群成员列表治理 ({{ members.length }}人)</el-divider>

      <el-table :data="members" border stripe size="small" style="width: 100%; max-height: 320px;">
        <el-table-column prop="userId" label="成员 ID" width="140" />
        <el-table-column label="成员昵称" min-width="140">
          <template #default="scope">
            <span style="font-weight: 600;">{{ scope.row.nickname || scope.row.userId }}</span>
          </template>
        </el-table-column>
        <el-table-column label="身份角色" width="110" align="center">
          <template #default="scope">
            <el-tag :type="scope.row.role === 2 ? 'danger' : (scope.row.role === 1 ? 'warning' : 'info')" size="small">
              {{ scope.row.role === 2 ? '群主' : (scope.row.role === 1 ? '管理员' : '普通成员') }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="joinTime" label="加群时间" width="160" />
        <el-table-column label="治理操作" width="180" fixed="right" align="center">
          <template #default="scope">
            <el-button 
              v-if="scope.row.role !== 2" 
              size="small" 
              :type="scope.row.role === 1 ? 'info' : 'warning'" 
              link 
              @click="$emit('updateMemberRole', group.groupId, scope.row.userId, scope.row.role === 1 ? 0 : 1)"
            >
              {{ scope.row.role === 1 ? '降为成员' : '设为管理员' }}
            </el-button>
            <el-button 
              v-if="scope.row.role !== 2" 
              size="small" 
              type="danger" 
              link 
              @click="$emit('removeMember', group.groupId, scope.row.userId)"
            >
              踢出本群
            </el-button>
          </template>
        </el-table-column>
      </el-table>
    </div>
  </el-dialog>
</template>

<script setup>
import { ref, watch } from 'vue';

const props = defineProps({
  visible: {
    type: Boolean,
    default: false
  },
  group: {
    type: Object,
    default: null
  },
  announcement: {
    type: String,
    default: ''
  },
  members: {
    type: Array,
    default: () => []
  }
});

defineEmits(['update:visible', 'disband', 'updateAnnouncement', 'updateMemberRole', 'removeMember']);

const localAnnouncement = ref('');

watch(() => props.announcement, (newVal) => {
  localAnnouncement.value = newVal || '';
}, { immediate: true });
</script>

<style scoped>
.group-manage-box {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.group-meta-bar {
  display: flex;
  justify-content: space-between;
  align-items: center;
  background-color: #f8fafc;
  padding: 14px 18px;
  border-radius: 8px;
  border: 1px solid #e2e8f0;
}

.announcement-edit-box {
  background-color: #ffffff;
  padding: 14px 18px;
  border-radius: 8px;
  border: 1px solid #e2e8f0;
}
</style>
