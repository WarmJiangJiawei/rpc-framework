<template>
  <div class="tab-pane">
    <div class="stats-grid">
      <div class="stat-card blue">
        <div class="stat-meta">
          <span class="value">{{ stats.totalUsers || 0 }}</span>
          <span class="label">注册用户总数</span>
        </div>
      </div>

      <div class="stat-card green">
        <div class="stat-meta">
          <span class="value">{{ stats.totalFriends || 0 }}</span>
          <span class="label">双向好友关系数</span>
        </div>
      </div>

      <div class="stat-card purple">
        <div class="stat-meta">
          <span class="value">{{ stats.totalGroups || 0 }}</span>
          <span class="label">运营群组总数</span>
        </div>
      </div>

      <div class="stat-card orange">
        <div class="stat-meta">
          <span class="value">{{ stats.totalMessages || 0 }}</span>
          <span class="label">累计消息存储量</span>
        </div>
      </div>
    </div>

    <div class="dashboard-rows">
      <el-card class="dash-card">
        <template #header>
          <div class="card-header">
            <span>今日实时动态</span>
            <el-button type="primary" link @click="$emit('refreshStats')">刷新</el-button>
          </div>
        </template>
        <div class="today-dynamic">
          <div class="dynamic-item">
            <span class="num">{{ stats.todayMessages || 0 }}</span>
            <span class="txt">今日新增消息数</span>
          </div>
          <div class="dynamic-item">
            <span class="num">{{ stats.todayActiveUsers || 0 }}</span>
            <span class="txt">今日活跃发信用户</span>
          </div>
        </div>
      </el-card>

      <el-card class="dash-card">
        <template #header>
          <div class="card-header">
            <span>运维合规与审计说明</span>
          </div>
        </template>
        <div class="system-summary">
          <p>● <strong>合规审计</strong>：对私聊与群聊消息日志提供即时检索与历史上下文还原。</p>
          <p>● <strong>用户与关系治理</strong>：支持在线重置用户密码、解除双向好友关系及账号冻结。</p>
          <p>● <strong>群组维护控制</strong>：提供群公告在线更新、群成员角色调度及强制解散功能。</p>
        </div>
      </el-card>
    </div>
  </div>
</template>

<script setup>
defineProps({
  stats: {
    type: Object,
    default: () => ({})
  }
});

defineEmits(['refreshStats']);
</script>

<style scoped>
.stats-grid {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 20px;
  margin-bottom: 24px;
}

.stat-card {
  background-color: #ffffff;
  border: 1px solid #e2e8f0;
  border-radius: 8px;
  padding: 20px 24px;
  box-shadow: 0 1px 3px rgba(0, 0, 0, 0.02);
}

.stat-card.blue { border-left: 4px solid #2563eb; }
.stat-card.green { border-left: 4px solid #16a34a; }
.stat-card.purple { border-left: 4px solid #9333ea; }
.stat-card.orange { border-left: 4px solid #ea580c; }

.stat-meta {
  display: flex;
  flex-direction: column;
}

.stat-meta .value {
  font-size: 28px;
  font-weight: 700;
  color: #0f172a;
}

.stat-meta .label {
  font-size: 13px;
  color: #64748b;
  margin-top: 4px;
}

.dashboard-rows {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 20px;
}

.dash-card {
  background-color: #ffffff !important;
  border-color: #e2e8f0 !important;
  color: #1e293b !important;
  box-shadow: 0 1px 3px rgba(0, 0, 0, 0.02) !important;
}

.card-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  font-weight: 600;
  color: #0f172a;
}

.today-dynamic {
  display: flex;
  gap: 48px;
  padding: 16px 0;
}

.dynamic-item {
  display: flex;
  flex-direction: column;
}

.dynamic-item .num {
  font-size: 30px;
  font-weight: 700;
  color: #2563eb;
}

.dynamic-item .txt {
  font-size: 13px;
  color: #64748b;
  margin-top: 4px;
}

.system-summary p {
  font-size: 13px;
  color: #475569;
  line-height: 1.6;
  margin: 8px 0;
}
</style>
