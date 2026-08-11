<template>
  <aside class="sidebar">
    <div class="sidebar-brand">
      <span class="brand-title">GINGER ADMIN</span>
    </div>

    <el-menu
      :default-active="activePath"
      class="el-menu-vertical-custom"
      @select="onSelect"
    >
      <template v-for="menu in dynamicMenus" :key="menu.id">
        <!-- 无子菜单的根菜单项 -->
        <el-menu-item v-if="!menu.children || menu.children.length === 0" :index="menu.path">
          <span>{{ menu.title }}</span>
        </el-menu-item>

        <!-- 包含二级子菜单的手风琴折叠分组 -->
        <el-sub-menu v-else :index="String(menu.id)">
          <template #title>
            <span>{{ menu.title }}</span>
          </template>
          <el-menu-item v-for="child in menu.children" :key="child.id" :index="child.path">
            {{ child.title }}
          </el-menu-item>
        </el-sub-menu>
      </template>
    </el-menu>

    <div class="sidebar-bottom-info">
      <div class="admin-badge">
        <div class="info">
          <span class="name">{{ adminInfo.nickname || adminInfo.username }}</span>
          <span class="role">超级管理员</span>
        </div>
      </div>
    </div>
  </aside>
</template>

<script setup>
import { ref, computed, onMounted } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import api from '../services/adminApi';

const props = defineProps({
  adminInfo: {
    type: Object,
    default: () => ({})
  }
});

const route = useRoute();
const router = useRouter();

const activePath = computed(() => {
  return route.path;
});

const dynamicMenus = ref([]);

const normalizePath = (path) => {
  if (!path) return '/dashboard';
  if (path === 'dashboard') return '/dashboard';
  if (path === 'users') return '/users';
  if (path === 'friendChat') return '/friend-audit';
  if (path === 'groupChat') return '/group-audit';
  if (path === 'retentionTools') return '/retention-tools';
  if (path === 'groovyRules') return '/groovy-rules';
  if (path === 'stickers') return '/stickers';
  if (path === 'adminManage') return '/rbac/users';
  if (path === 'roleManage') return '/rbac/roles';
  if (path === 'menuManage') return '/rbac/menus';
  return path.startsWith('/') ? path : '/' + path;
};

const fetchDynamicMenus = async () => {
  try {
    const res = await api.get('/api/admin/rbac/menus');
    if (res.data.success && res.data.menus && res.data.menus.length > 0) {
      const rawMenus = res.data.menus;
      dynamicMenus.value = rawMenus.map(parent => ({
        ...parent,
        path: normalizePath(parent.path),
        children: (parent.children || []).map(child => ({
          ...child,
          path: normalizePath(child.path)
        }))
      }));
    }
  } catch (e) {
    // 降级备用静态菜单 (配置对应 Vue Router 路径)
    dynamicMenus.value = [
      { id: 1, title: '工作台', path: '/dashboard', children: [{ id: 11, title: '概览大盘', path: '/dashboard' }] },
      { id: 2, title: 'IM 运营与审计', path: '/im-operations', children: [
        { id: 21, title: '用户档案与关系', path: '/users' },
        { id: 22, title: '私聊消息审计', path: '/friend-audit' },
        { id: 23, title: '群组与群聊审计', path: '/group-audit' },
        { id: 24, title: '表情包与媒体资产', path: '/stickers' }
      ]},
      { id: 3, title: '运营留存工具', path: '/retention-tools', children: [{ id: 31, title: '自动加好友与拉群', path: '/retention-tools' }] },
      { id: 4, title: '系统权限管理', path: '/system', children: [
        { id: 41, title: '管理系统用户', path: '/rbac/users' },
        { id: 42, title: '角色管理', path: '/rbac/roles' },
        { id: 43, title: '菜单管理', path: '/rbac/menus' }
      ]}
    ];
  }
};

const onSelect = (path) => {
  const target = normalizePath(path);
  if (route.path !== target) {
    router.push(target);
  }
};

onMounted(() => {
  fetchDynamicMenus();
});
</script>

<style scoped>
.sidebar {
  width: 230px;
  background-color: #ffffff;
  border-right: 1px solid #e2e8f0;
  display: flex;
  flex-direction: column;
}

.sidebar-brand {
  height: 60px;
  display: flex;
  align-items: center;
  padding: 0 20px;
  border-bottom: 1px solid #e2e8f0;
}

.brand-title {
  font-weight: 800;
  font-size: 16px;
  color: #2563eb;
  letter-spacing: 0.5px;
}

.el-menu-vertical-custom {
  border-right: none !important;
  flex: 1;
  overflow-y: auto;
}

.sidebar-bottom-info {
  padding: 16px;
  border-top: 1px solid #e2e8f0;
}

.admin-badge .info {
  display: flex;
  flex-direction: column;
}

.admin-badge .name {
  color: #0f172a;
  font-size: 14px;
  font-weight: 600;
}

.admin-badge .role {
  color: #94a3b8;
  font-size: 12px;
  margin-top: 2px;
}
</style>
