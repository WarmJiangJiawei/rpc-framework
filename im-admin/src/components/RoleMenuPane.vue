<template>
  <div class="tab-pane">
    <el-tabs type="border-card">
      <el-tab-pane label="角色权限配置矩阵">
        <el-table :data="roles" border stripe style="width: 100%;">
          <el-table-column prop="code" label="角色标识 (Role Code)" width="200">
            <template #default="scope">
              <code>{{ scope.row.code }}</code>
            </template>
          </el-table-column>
          <el-table-column prop="name" label="角色名称" width="180">
            <template #default="scope">
              <span style="font-weight: 600; color: #0f172a;">{{ scope.row.name }}</span>
            </template>
          </el-table-column>
          <el-table-column prop="desc" label="权限范围说明" min-width="300" />
          <el-table-column label="许可功能点数" width="140" align="center">
            <template #default="scope">
              <el-tag type="success" effect="light">{{ scope.row.permissionCount }} 个节点</el-tag>
            </template>
          </el-table-column>
        </el-table>
      </el-tab-pane>

      <el-tab-pane label="控制台菜单路由配置">
        <el-tree 
          :data="menuTree" 
          show-checkbox 
          node-key="id" 
          default-expand-all 
          :default-checked-keys="['1', '2', '3', '4', '5', '6', '7', '8']" 
          style="padding: 12px;"
        />
      </el-tab-pane>
    </el-tabs>
  </div>
</template>

<script setup>
import { ref, onMounted } from 'vue';
import api from '../services/adminApi';

const roles = ref([]);

const menuTree = ref([
  {
    id: 'group_workspace',
    label: '工作台大盘',
    children: [
      { id: '1', label: '概览大盘与系统监控' }
    ]
  },
  {
    id: 'group_im',
    label: 'IM 运营与审计',
    children: [
      { id: '2', label: '用户档案管理' },
      { id: '3', label: '私聊消息审计' },
      { id: '4', label: '群组与群聊审计' }
    ]
  },
  {
    id: 'group_tools',
    label: '运营留存工具',
    children: [
      { id: '5', label: '自动加好友留存' },
      { id: '6', label: '自动拉群留存' }
    ]
  },
  {
    id: 'group_system',
    label: '系统权限与配置',
    children: [
      { id: '7', label: '管理员账号管理' },
      { id: '8', label: '角色与菜单配置' }
    ]
  }
]);

const fetchRoles = async () => {
  try {
    const res = await api.get('/api/admin/system/roles');
    if (res.data.success) {
      roles.value = res.data.roles;
    }
  } catch (e) {}
};

onMounted(() => {
  fetchRoles();
});
</script>

<style scoped>
</style>
