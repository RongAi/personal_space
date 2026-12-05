<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { fetchRestartMe, type ContentType, type RestartMe } from '@/api/content'
import { changeAccountPassword, logoutAccount } from '@/utils/account'
import AdminOverview from './AdminOverview.vue'
import AppManagement from './AppManagement.vue'
import ApprovalCenter from './ApprovalCenter.vue'
import ContentManagement from './ContentManagement.vue'
import LlmSettings from './LlmSettings.vue'
import ModuleManagement from './ModuleManagement.vue'
import MyStatus from '../portal/MyStatus.vue'
import PermissionCatalog from './PermissionCatalog.vue'
import RoleManagement from './RoleManagement.vue'
import TaskManagement from './TaskManagement.vue'
import UserDirectory from './UserDirectory.vue'
import { contentTypeMeta, getErrorMessage } from './shared'
import { usePermissionStore } from '@/stores/permission'
import '@/styles/admin.css'

interface NavItem {
  label: string
  icon: string
  path?: string
  permission?: string
}

const route = useRoute()
const router = useRouter()
const permissionStore = usePermissionStore()
const me = ref<RestartMe | null>(null)
const checking = ref(true)
const accessError = ref('')
const sideOpen = ref(false)

const navGroups: { label: string; items: NavItem[] }[] = [
  {
    label: '工作台',
    items: [
      { label: '总览', icon: '◈', path: '/admin' },
      { label: '统计看板', icon: '▦' },
    ],
  },
  {
    label: '用户与权限',
    items: [
      { label: '用户管理', icon: '◉', path: '/admin/users', permission: 'rp-portal:user:read' },
      { label: '角色与权限', icon: '⛨', path: '/admin/roles', permission: 'sso:role:read' },
      { label: '权限点目录', icon: '⛁', path: '/admin/permissions', permission: 'sso:permission:read' },
    ],
  },
  {
    label: '应用管理',
    items: [
      { label: '接入应用', icon: '⬡', path: '/admin/apps', permission: 'sso:app:read' },
    ],
  },
  {
    label: '内容管理',
    items: [
      { label: '审批中心', icon: '◇', path: '/admin/approvals', permission: 'rp-portal:content:read' },
      { label: contentTypeMeta.BOOK.label, icon: contentTypeMeta.BOOK.icon, path: contentTypeMeta.BOOK.path, permission: 'rp-portal:content:read' },
      { label: contentTypeMeta.JOURNAL.label, icon: contentTypeMeta.JOURNAL.icon, path: contentTypeMeta.JOURNAL.path, permission: 'rp-portal:content:read' },
      { label: contentTypeMeta.QUOTE.label, icon: contentTypeMeta.QUOTE.icon, path: contentTypeMeta.QUOTE.path, permission: 'rp-portal:content:read' },
      { label: contentTypeMeta.PLAN_TEMPLATE.label, icon: contentTypeMeta.PLAN_TEMPLATE.icon, path: contentTypeMeta.PLAN_TEMPLATE.path, permission: 'rp-portal:content:read' },
    ],
  },
  {
    label: '系统管理',
    items: [
      { label: '大模型', icon: '⚙', path: '/admin/llm', permission: 'rp-portal:llm:read' },
      { label: '我的现状', icon: '▧', path: '/admin/status' },
      { label: '定时任务', icon: '◷', path: '/admin/tasks', permission: 'rp-portal:task:read' },
      { label: '知识库管理', icon: '▤' },
    ],
  },
  {
    label: '业务模块',
    items: [
      { label: '模块管理', icon: '▣', path: '/admin/modules', permission: 'rp-portal:module:read' },
      { label: '小程序接口', icon: '◆' },
    ],
  },
]

const visibleNavGroups = computed(() =>
  navGroups
    .map((group) => ({
      ...group,
      items: group.items.filter((item) => !item.permission || permissionStore.can(item.permission)),
    }))
    .filter((group) => group.items.length > 0),
)

const currentPath = computed(() => (route.path.length > 1 ? route.path.replace(/\/+$/, '') : route.path))
const contentType = computed<ContentType | null>(() => {
  const matched = Object.values(contentTypeMeta).find((meta) => meta.path === currentPath.value)
  if (!matched) return null
  if (matched.path === contentTypeMeta.BOOK.path) return 'BOOK'
  if (matched.path === contentTypeMeta.JOURNAL.path) return 'JOURNAL'
  if (matched.path === contentTypeMeta.QUOTE.path) return 'QUOTE'
  return 'PLAN_TEMPLATE'
})
const section = computed(() => {
  if (currentPath.value === '/admin') return 'overview'
  if (currentPath.value === '/admin/users') return 'users'
  if (currentPath.value === '/admin/roles') return 'roles'
  if (currentPath.value === '/admin/permissions') return 'permissions'
  if (currentPath.value === '/admin/apps') return 'apps'
  if (currentPath.value === '/admin/approvals') return 'approvals'
  if (currentPath.value === '/admin/llm') return 'llm'
  if (currentPath.value === '/admin/status') return 'status'
  if (currentPath.value === '/admin/tasks') return 'tasks'
  if (currentPath.value === '/admin/modules') return 'modules'
  if (contentType.value) return 'content'
  return 'unknown'
})
const displayName = computed(() => me.value?.displayName || me.value?.username || '')
const avatarText = computed(() => Array.from(displayName.value.trim())[0]?.toUpperCase() || '?')

function isActive(path?: string): boolean {
  return !!path && currentPath.value === path
}

function navigate(path?: string): void {
  if (!path) return
  sideOpen.value = false
  void router.push(path)
}

watch(
  () => route.path,
  () => {
    sideOpen.value = false
  },
)

onMounted(async () => {
  checking.value = true
  try {
    me.value = await fetchRestartMe()
    permissionStore.apply(me.value)
    const required = route.meta.permission as string | undefined
    if (required && !permissionStore.can(required)) {
      void router.replace('/403')
    }
  } catch (error) {
    permissionStore.clear()
    accessError.value = getErrorMessage(error, '无法校验当前账号身份，请稍后重试')
  } finally {
    checking.value = false
  }
})
</script>

<template>
  <div class="restart-admin">
    <header class="topbar">
      <button
        type="button"
        class="menu-toggle"
        aria-label="打开或收起导航"
        :aria-expanded="sideOpen"
        @click="sideOpen = !sideOpen"
      >
        ≡
      </button>
      <div class="brand-mini">
        <div class="bm">启</div>
        <div class="brand-copy"><b>重启计划 · 管理后台</b><span>RESTART PLAN ADMIN</span></div>
      </div>
      <span class="env-chip">ADMIN</span>

      <div class="user-box">
        <template v-if="me">
          <div class="user-menu">
            <button type="button" class="user-trigger" aria-haspopup="menu">
              <span class="avatar" aria-hidden="true">{{ avatarText }}</span>
              <span class="account-name" :title="me.username">
                <b>{{ displayName }}</b>
                <small v-if="me.displayName && me.displayName !== me.username">{{ me.username }}</small>
              </span>
              <span class="caret" aria-hidden="true"></span>
            </button>
            <div class="user-dropdown">
              <div class="user-dropdown-card" role="menu">
                <button type="button" class="user-menu-item" role="menuitem" @click="router.push('/portal')">前往 Portal</button>
                <button type="button" class="user-menu-item" role="menuitem" @click="changeAccountPassword">修改密码</button>
                <div class="user-dropdown-sep" aria-hidden="true"></div>
                <button type="button" class="user-menu-item is-danger" role="menuitem" @click="logoutAccount">退出登录</button>
              </div>
            </div>
          </div>
        </template>
        <span v-else-if="checking" class="checking-label">身份校验中</span>
      </div>
    </header>

    <div class="layout">
      <button
        v-if="sideOpen"
        type="button"
        class="side-backdrop"
        aria-label="关闭导航"
        @click="sideOpen = false"
      ></button>
      <aside class="side" :class="{ open: sideOpen }" aria-label="管理后台导航">
        <nav>
          <section v-for="group in visibleNavGroups" :key="group.label" class="nav-group">
            <div class="grp">{{ group.label }}</div>
            <button
              v-for="item in group.items"
              :key="item.label"
              type="button"
              class="side-link"
              :class="{ on: isActive(item.path) }"
              :disabled="!item.path"
              :title="item.path ? item.label : `${item.label}将在后续版本提供`"
              @click="navigate(item.path)"
            >
              <i class="ico" aria-hidden="true">{{ item.icon }}</i>
              <span>{{ item.label }}</span>
              <span v-if="!item.path" class="soon">后续版本</span>
            </button>
          </section>
        </nav>
      </aside>

      <main class="cont">
        <div v-if="checking" class="card state-block access-loading" role="status">
          <span class="loading-spinner" aria-hidden="true"></span>
          <p>正在校验账号与管理员权限…</p>
        </div>

        <div v-else-if="accessError" class="card state-block state-error access-state" role="alert">
          <h2>身份校验失败</h2>
          <p>{{ accessError }}</p>
          <button type="button" class="button button-primary" @click="router.push('/portal')">前往 Portal</button>
        </div>

        <div v-else-if="!me?.admin" class="card state-block access-state" role="alert">
          <strong class="access-code">403</strong>
          <h2>无权访问管理后台</h2>
          <p>当前账号尚未被授予任何管理角色，无法查看管理数据。</p>
          <button type="button" class="button button-primary" @click="router.push('/portal')">前往 Portal</button>
        </div>

        <template v-else>
          <AdminOverview v-if="section === 'overview'" />
          <UserDirectory v-else-if="section === 'users'" />
          <RoleManagement v-else-if="section === 'roles'" />
          <PermissionCatalog v-else-if="section === 'permissions'" />
          <AppManagement v-else-if="section === 'apps'" />
          <ApprovalCenter v-else-if="section === 'approvals'" />
          <LlmSettings v-else-if="section === 'llm'" />
          <MyStatus v-else-if="section === 'status'" />
          <TaskManagement v-else-if="section === 'tasks'" />
          <ModuleManagement v-else-if="section === 'modules'" />
          <ContentManagement v-else-if="section === 'content' && contentType" :key="contentType" :type="contentType" />
          <div v-else class="card state-block">
            <h2>管理页面不存在</h2>
            <p>请从左侧导航选择可用功能。</p>
            <button type="button" class="button button-primary" @click="navigate('/admin')">返回总览</button>
          </div>
        </template>

        <footer class="adm-foot">重启计划 · 管理后台 · 内容经审核与发布后生效</footer>
      </main>
    </div>
  </div>
</template>
