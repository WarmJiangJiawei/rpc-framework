<template>
  <header class="top-header">
    <div class="header-left">
      <h3 class="page-title">{{ title }}</h3>
      <el-tag type="success" effect="plain" size="small">运行正常</el-tag>
    </div>
    <div class="header-right">
      <el-button type="danger" plain size="small" @click="$emit('logout')">退出登录</el-button>
    </div>
  </header>
</template>

<script setup>
defineProps({
  title: {
    type: String,
    default: '控制台'
  }
});

defineEmits(['logout']);
</script>

<style scoped>
.top-header {
  height: 60px;
  background-color: #ffffff;
  border-bottom: 1px solid #e2e8f0;
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 0 24px;
}

.header-left {
  display: flex;
  align-items: center;
  gap: 16px;
}

.page-title {
  margin: 0;
  font-size: 16px;
  font-weight: 600;
  color: #0f172a;
}
</style>
