<template>
  <div class="tab-pane">
    <div class="retention-grid">
      <!-- 卡片 1: 自动加好友留存工具 -->
      <el-card class="tool-card">
        <template #header>
          <div class="card-header">
            <span class="title">自动添加好友留存工具</span>
            <el-tag type="primary" size="small">留存工具</el-tag>
          </div>
        </template>
        <p class="tool-desc">为指定注册用户自动强制建立与官方客服或指定账号的双向好友关系，以便进行消息触达与留存。</p>
        
        <el-form :model="friendForm" label-width="110px" class="tool-form">
          <el-form-item label="目标用户 ID">
            <el-input v-model="friendForm.userId" placeholder="输入接收好友的用户 User ID (如: user01)" />
          </el-form-item>
          <el-form-item label="被加好友 ID">
            <el-input v-model="friendForm.friendId" placeholder="输入添加的好友 User ID (如: user02 或 service_bot)" />
          </el-form-item>
          <el-form-item label="好友备注">
            <el-input v-model="friendForm.remark" placeholder="设置备注 (例如: 官方客服助手)" />
          </el-form-item>
          <el-form-item>
            <el-button type="primary" :loading="friendLoading" @click="submitAddFriend">
              执行自动加好友
            </el-button>
          </el-form-item>
        </el-form>
      </el-card>

      <!-- 卡片 2: 自动拉群留存工具 -->
      <el-card class="tool-card">
        <template #header>
          <div class="card-header">
            <span class="title">自动拉群留存工具</span>
            <el-tag type="success" size="small">社群留存</el-tag>
          </div>
        </template>
        <p class="tool-desc">无需经过用户确认，直接将新注册用户分配并加入到指定的目标社群/活动大群中。</p>
        
        <el-form :model="groupForm" label-width="110px" class="tool-form">
          <el-form-item label="目标群组">
            <el-select v-model="groupForm.groupId" placeholder="选择目标群组" style="width: 100%;" filterable>
              <el-option 
                v-for="grp in allGroupList" 
                :key="grp.groupId" 
                :label="grp.groupName + ' (' + grp.groupId + ')'" 
                :value="grp.groupId" 
              />
            </el-select>
          </el-form-item>
          <el-form-item label="加入用户 ID">
            <el-input v-model="groupForm.userId" placeholder="输入拉入群聊的用户 User ID" />
          </el-form-item>
          <el-form-item label="群成员身份">
            <el-radio-group v-model="groupForm.role">
              <el-radio :label="0">普通成员</el-radio>
              <el-radio :label="1">管理员</el-radio>
            </el-radio-group>
          </el-form-item>
          <el-form-item>
            <el-button type="success" :loading="groupLoading" @click="submitAddGroupMember">
              执行自动拉群
            </el-button>
          </el-form-item>
        </el-form>
      </el-card>
    </div>
  </div>
</template>

<script setup>
import { reactive, ref } from 'vue';
import { ElMessage } from 'element-plus';
import api from '../services/adminApi';

defineProps({
  allGroupList: {
    type: Array,
    default: () => []
  }
});

const friendForm = reactive({
  userId: '',
  friendId: '',
  remark: '官方客服助手'
});
const friendLoading = ref(false);

const groupForm = reactive({
  groupId: '',
  userId: '',
  role: 0
});
const groupLoading = ref(false);

const submitAddFriend = async () => {
  if (!friendForm.userId || !friendForm.friendId) {
    ElMessage.warning('请填写目标用户 ID 与被加好友 ID');
    return;
  }
  friendLoading.value = true;
  try {
    const res = await api.post(`/api/admin/im/tools/add-friend?userId=${friendForm.userId.trim()}&friendId=${friendForm.friendId.trim()}&remark=${encodeURIComponent(friendForm.remark)}`);
    friendLoading.value = false;
    if (res.data.success) {
      ElMessage.success(res.data.message);
      friendForm.userId = '';
    } else {
      ElMessage.error(res.data.message);
    }
  } catch (e) {
    friendLoading.value = false;
    ElMessage.error('操作失败');
  }
};

const submitAddGroupMember = async () => {
  if (!groupForm.groupId || !groupForm.userId) {
    ElMessage.warning('请选择目标群组并输入用户 ID');
    return;
  }
  groupLoading.value = true;
  try {
    const res = await api.post(`/api/admin/im/tools/add-group-member?groupId=${groupForm.groupId}&userId=${groupForm.userId.trim()}&role=${groupForm.role}`);
    groupLoading.value = false;
    if (res.data.success) {
      ElMessage.success(res.data.message);
      groupForm.userId = '';
    } else {
      ElMessage.error(res.data.message);
    }
  } catch (e) {
    groupLoading.value = false;
    ElMessage.error('操作失败');
  }
};
</script>

<style scoped>
.retention-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 24px;
}

.tool-card {
  background-color: #ffffff;
  border: 1px solid #e2e8f0;
}

.card-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
}

.card-header .title {
  font-weight: 600;
  font-size: 15px;
  color: #0f172a;
}

.tool-desc {
  font-size: 13px;
  color: #64748b;
  line-height: 1.5;
  margin-bottom: 20px;
}
</style>
