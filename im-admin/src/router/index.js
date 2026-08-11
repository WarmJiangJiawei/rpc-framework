import { createRouter, createWebHistory } from 'vue-router';
import LoginCard from '../components/LoginCard.vue';
import MainLayout from '../layouts/MainLayout.vue';
import DashboardPane from '../components/DashboardPane.vue';
import UserManagePane from '../components/UserManagePane.vue';
import FriendChatAuditPane from '../components/FriendChatAuditPane.vue';
import GroupChatAuditPane from '../components/GroupChatAuditPane.vue';
import RetentionToolPane from '../components/RetentionToolPane.vue';
import GroovyRuleManagePane from '../components/GroovyRuleManagePane.vue';
import StickerManagePane from '../components/StickerManagePane.vue';
import AdminUserManagePane from '../components/AdminUserManagePane.vue';
import AdminRoleManagePane from '../components/AdminRoleManagePane.vue';
import AdminMenuManagePane from '../components/AdminMenuManagePane.vue';

const routes = [
  {
    path: '/login',
    name: 'Login',
    component: LoginCard,
    meta: { requiresAuth: false }
  },
  {
    path: '/',
    component: MainLayout,
    redirect: '/dashboard',
    meta: { requiresAuth: true },
    children: [
      {
        path: 'dashboard',
        name: 'Dashboard',
        component: DashboardPane,
        meta: { title: '概览大盘与系统监控' }
      },
      {
        path: 'users',
        name: 'UserManage',
        component: UserManagePane,
        meta: { title: 'IM 注册用户档案与密码管理' }
      },
      {
        path: 'friend-audit',
        name: 'FriendChatAudit',
        component: FriendChatAuditPane,
        meta: { title: '私聊消息审计日志' }
      },
      {
        path: 'group-audit',
        name: 'GroupChatAudit',
        component: GroupChatAuditPane,
        meta: { title: '群组与群聊审计管理' }
      },
      {
        path: 'retention-tools',
        name: 'RetentionTools',
        component: RetentionToolPane,
        meta: { title: '自动加好友与自动拉群 (运营留存工具)' }
      },
      {
        path: 'groovy-rules',
        name: 'GroovyRules',
        component: GroovyRuleManagePane,
        meta: { title: 'Groovy 动态风控规则引擎与热更新管理' }
      },
      {
        path: 'stickers',
        name: 'StickerManage',
        component: StickerManagePane,
        meta: { title: '表情包与媒体资产中台' }
      },
      {
        path: 'rbac/users',
        name: 'AdminUserManage',
        component: AdminUserManagePane,
        meta: { title: '管理系统用户配置 (Console Admins)' }
      },
      {
        path: 'rbac/roles',
        name: 'AdminRoleManage',
        component: AdminRoleManagePane,
        meta: { title: '控制台角色管理与菜单授权 (RBAC Roles)' }
      },
      {
        path: 'rbac/menus',
        name: 'AdminMenuManage',
        component: AdminMenuManagePane,
        meta: { title: '控制台菜单与权限节点管理 (RBAC Menus)' }
      }
    ]
  },
  {
    path: '/:pathMatch(.*)*',
    redirect: '/dashboard'
  }
];

const router = createRouter({
  history: createWebHistory(),
  routes
});

// 全局前置导航守卫
router.beforeEach((to, from, next) => {
  const token = localStorage.getItem('admin_token');
  if (to.meta.requiresAuth !== false && !token) {
    next('/login');
  } else if (to.path === '/login' && token) {
    next('/dashboard');
  } else {
    next();
  }
});

export default router;
