import { createRouter, createWebHistory, type RouteRecordRaw } from 'vue-router'
import { useAuthStore } from '@/stores/auth'
import { usePermissionStore } from '@/stores/permission'

import LoginEntryPanel from '@/views/LoginEntryPanel.vue'
import AuthCallback from '@/views/AuthCallback.vue'
import PortalView from '@/views/portal/PortalView.vue'
import AdminView from '@/views/admin/AdminView.vue'
import Forbidden from '@/views/Forbidden.vue'
import NotFound from '@/views/NotFound.vue'

const adminMeta = { requiresAuth: true, requiresAdmin: true }
const adminRoute = (permission: string, title: string) => ({
  ...adminMeta,
  title,
  permission,
})

const routes: RouteRecordRaw[] = [
  { path: '/', redirect: '/portal' },
  {
    path: '/signin',
    name: 'signin',
    component: LoginEntryPanel,
    meta: { public: true, title: '登录' },
  },
  {
    path: '/callback',
    name: 'callback',
    component: AuthCallback,
    meta: { public: true, title: '登录回调' },
  },
  {
    path: '/portal',
    name: 'portal',
    component: PortalView,
    meta: { requiresAuth: true, title: '我的执行台' },
  },
  {
    path: '/admin',
    name: 'admin',
    component: AdminView,
    meta: { ...adminMeta, title: '管理后台' },
  },
  {
    path: '/admin/contents/:type(book|journal|quote|template)',
    name: 'admin-contents',
    component: AdminView,
    meta: adminRoute('rp-portal:content:read', '内容管理'),
  },
  {
    path: '/admin/approvals',
    name: 'admin-approvals',
    component: AdminView,
    meta: adminRoute('rp-portal:content:read', '投稿审批'),
  },
  {
    path: '/admin/users',
    name: 'admin-users',
    component: AdminView,
    meta: adminRoute('rp-portal:user:read', '用户管理'),
  },
  {
    path: '/admin/roles',
    name: 'admin-roles',
    component: AdminView,
    meta: adminRoute('sso:role:read', '角色与权限'),
  },
  {
    path: '/admin/permissions',
    name: 'admin-permissions',
    component: AdminView,
    meta: adminRoute('sso:permission:read', '权限点目录'),
  },
  {
    path: '/admin/apps',
    name: 'admin-apps',
    component: AdminView,
    meta: adminRoute('sso:app:read', '应用管理'),
  },
  {
    path: '/admin/llm',
    name: 'admin-llm',
    component: AdminView,
    meta: adminRoute('rp-portal:llm:read', '大模型'),
  },
  {
    path: '/admin/status',
    name: 'admin-status',
    component: AdminView,
    meta: { ...adminMeta, title: '我的现状' },
  },
  {
    path: '/admin/tasks',
    name: 'admin-tasks',
    component: AdminView,
    meta: adminRoute('rp-portal:task:read', '定时任务'),
  },
  {
    path: '/admin/modules',
    name: 'admin-modules',
    component: AdminView,
    meta: adminRoute('rp-portal:module:read', '模块管理'),
  },
  {
    path: '/403',
    name: 'forbidden',
    component: Forbidden,
    meta: { requiresAuth: true, title: '没有访问权限' },
  },
  {
    path: '/:pathMatch(.*)*',
    name: 'not-found',
    component: NotFound,
    meta: { public: true, title: '页面不存在' },
  },
]

const router = createRouter({
  history: createWebHistory(),
  routes,
})

router.beforeEach((to) => {
  const auth = useAuthStore()

  if (to.meta.requiresAuth && !auth.isAuthenticated) {
    return { path: '/signin', query: { redirect: to.fullPath } }
  }

  if (to.path === '/signin' && auth.isAuthenticated) {
    return { path: '/portal' }
  }

  const permission = to.meta.permission as string | undefined
  if (permission) {
    const permissions = usePermissionStore()
    // 未加载快照时放行，由 AdminView 拉取 /me 后再校正，避免刷新时误跳 403
    if (permissions.loaded && !permissions.can(permission)) {
      return { path: '/403' }
    }
  }

  document.title = `${String(to.meta.title || '个人空间')} · 重启计划`
  return true
})

export default router
