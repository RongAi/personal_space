<script setup lang="ts">
import { onBeforeUnmount, onMounted, ref } from 'vue'
import {
  createAdminUser,
  deleteAdminUser,
  fetchAdminUsers,
  resetAdminUserPassword,
  updateAdminUser,
  type AdminUserRole,
  type AdminUserStatus,
  type DirectoryUser,
} from '@/api/content'
import AdminPagination from './AdminPagination.vue'
import { formatDateTime, getErrorMessage } from './shared'

interface UserFormState {
  loginId: string
  displayName: string
  roleCode: AdminUserRole
  status: AdminUserStatus
}

interface TemporaryPassword {
  loginId: string
  password: string
  expiresAt: number
}

const PASSWORD_DISPLAY_MS = 5000

const users = ref<DirectoryUser[]>([])
const q = ref('')
const page = ref(1)
const size = 10
const total = ref(0)
const loading = ref(true)
const loadError = ref('')
const feedback = ref('')
const feedbackError = ref(false)
const busyId = ref<number | null>(null)
const busyAction = ref<'reset' | 'delete' | ''>('')

const formOpen = ref(false)
const editingUser = ref<DirectoryUser | null>(null)
const form = ref<UserFormState>(blankForm())
const saving = ref(false)
const formError = ref('')

const temporaryPassword = ref<TemporaryPassword | null>(null)
const passwordSecondsRemaining = ref(0)
let passwordTimer: ReturnType<typeof setTimeout> | null = null

function blankForm(): UserFormState {
  return {
    loginId: '',
    displayName: '',
    roleCode: 'member',
    status: 'active',
  }
}

async function load(): Promise<void> {
  loading.value = true
  loadError.value = ''
  try {
    const result = await fetchAdminUsers({ q: q.value.trim() || undefined, page: page.value, size })
    users.value = result.items
    total.value = result.total
    page.value = result.page
  } catch (error) {
    users.value = []
    total.value = 0
    loadError.value = getErrorMessage(error, '用户目录加载失败，请稍后重试')
  } finally {
    loading.value = false
  }
}

function search(): void {
  page.value = 1
  feedback.value = ''
  void load()
}

function reset(): void {
  q.value = ''
  page.value = 1
  feedback.value = ''
  void load()
}

function changePage(nextPage: number): void {
  page.value = nextPage
  void load()
}

function openCreate(): void {
  if (busyId.value !== null) return
  editingUser.value = null
  form.value = blankForm()
  formError.value = ''
  formOpen.value = true
}

function openEdit(user: DirectoryUser): void {
  if (busyId.value !== null) return
  editingUser.value = user
  form.value = {
    loginId: user.loginId,
    displayName: user.displayName,
    roleCode: user.roleCode,
    status: user.status,
  }
  formError.value = ''
  formOpen.value = true
}

function closeForm(): void {
  if (saving.value) return
  formOpen.value = false
  editingUser.value = null
  formError.value = ''
}

async function submit(): Promise<void> {
  if (saving.value) return
  const loginId = form.value.loginId.trim()
  const displayName = form.value.displayName.trim()
  if (!loginId || !displayName) {
    formError.value = '请填写登录账号和显示名称'
    return
  }

  const editing = editingUser.value
  saving.value = true
  formError.value = ''
  try {
    if (editing) {
      await updateAdminUser(editing.id, {
        displayName,
        roleCode: form.value.roleCode,
        status: form.value.status,
      })
      formOpen.value = false
      editingUser.value = null
      feedbackError.value = false
      feedback.value = `账号「${editing.loginId}」已更新，列表已刷新`
      await load()
    } else {
      const result = await createAdminUser({
        loginId,
        displayName,
        roleCode: form.value.roleCode,
      })
      formOpen.value = false
      editingUser.value = null
      feedbackError.value = false
      feedback.value = `账号「${result.user.loginId}」已创建，列表已刷新`
      showTemporaryPassword(result.user.loginId, result.password)
      await load()
    }
  } catch (error) {
    formError.value = getErrorMessage(error, editing ? '用户更新失败，请稍后重试' : '用户创建失败，请稍后重试')
  } finally {
    saving.value = false
  }
}

async function resetPassword(user: DirectoryUser): Promise<void> {
  if (busyId.value !== null) return
  if (!window.confirm(`确定重置账号「${user.loginId}」的密码吗？重置后原密码将无法使用。`)) return

  busyId.value = user.id
  busyAction.value = 'reset'
  feedback.value = ''
  feedbackError.value = false
  try {
    const result = await resetAdminUserPassword(user.id)
    feedback.value = `账号「${user.loginId}」的密码已重置`
    showTemporaryPassword(user.loginId, result.password)
  } catch (error) {
    feedbackError.value = true
    feedback.value = getErrorMessage(error, '密码重置失败，请稍后重试')
  } finally {
    busyId.value = null
    busyAction.value = ''
  }
}

async function remove(user: DirectoryUser): Promise<void> {
  if (busyId.value !== null) return
  if (!window.confirm(`确定删除账号「${user.loginId}」吗？删除后将禁止登录，历史数据仍会保留。`)) return

  busyId.value = user.id
  busyAction.value = 'delete'
  feedback.value = ''
  feedbackError.value = false
  try {
    await deleteAdminUser(user.id)
    if (users.value.length === 1 && page.value > 1) page.value -= 1
    feedback.value = `账号「${user.loginId}」已软删除，列表已刷新`
    await load()
  } catch (error) {
    feedbackError.value = true
    feedback.value = getErrorMessage(error, '用户删除失败，请稍后重试')
  } finally {
    busyId.value = null
    busyAction.value = ''
  }
}

function clearTemporaryPassword(): void {
  if (passwordTimer !== null) {
    clearTimeout(passwordTimer)
    passwordTimer = null
  }
  temporaryPassword.value = null
  passwordSecondsRemaining.value = 0
}

function updatePasswordCountdown(): void {
  const current = temporaryPassword.value
  if (!current) return
  const remainingMs = current.expiresAt - Date.now()
  if (remainingMs <= 0) {
    clearTemporaryPassword()
    return
  }
  passwordSecondsRemaining.value = Math.ceil(remainingMs / 1000)
  passwordTimer = setTimeout(updatePasswordCountdown, Math.min(1000, remainingMs))
}

function showTemporaryPassword(loginId: string, password: string): void {
  clearTemporaryPassword()
  temporaryPassword.value = {
    loginId,
    password,
    expiresAt: Date.now() + PASSWORD_DISPLAY_MS,
  }
  updatePasswordCountdown()
}

onMounted(() => {
  void load()
})

onBeforeUnmount(clearTemporaryPassword)
</script>

<template>
  <div class="admin-page user-directory-page">
    <div class="page-h">
      <div>
        <h2>用户管理</h2>
        <span>管理账号、显示名称、角色与状态，删除采用软删除</span>
      </div>
      <button type="button" class="btn-new" :disabled="busyId !== null" @click="openCreate">+ 新建用户</button>
    </div>

    <section class="card filter-card" aria-label="用户筛选">
      <div class="filter-search">
        <input
          v-model="q"
          type="search"
          placeholder="搜索登录账号或显示名称"
          aria-label="搜索用户"
          @keyup.enter="search"
        >
      </div>
      <button type="button" class="button button-primary" :disabled="loading" @click="search">搜索</button>
      <button type="button" class="button button-secondary" :disabled="loading" @click="reset">重置</button>
      <span class="filter-note">新密码仅在创建或重置成功后显示 5 秒，请及时保存。</span>
    </section>

    <div
      v-if="feedback"
      class="feedback-banner"
      :class="{ 'feedback-error': feedbackError }"
      :role="feedbackError ? 'alert' : 'status'"
    >
      {{ feedback }}
    </div>

    <section class="card table-card">
      <div v-if="loading" class="state-block" role="status">
        <span class="loading-spinner" aria-hidden="true"></span>
        <p>正在加载用户目录…</p>
      </div>
      <div v-else-if="loadError" class="state-block state-error" role="alert">
        <h3>用户目录暂时无法加载</h3>
        <p>{{ loadError }}</p>
        <button type="button" class="button button-primary" @click="load">重新加载</button>
      </div>
      <div v-else-if="users.length === 0" class="state-block">
        <h3>没有找到用户</h3>
        <p>{{ q ? '请调整搜索条件后重试。' : '当前用户目录为空，可新建一个账号。' }}</p>
        <button v-if="!q" type="button" class="button button-primary" @click="openCreate">新建用户</button>
      </div>
      <template v-else>
        <div class="table-scroll">
          <table class="data-table user-table">
            <thead>
              <tr>
                <th>登录账号</th>
                <th>显示名称</th>
                <th>状态</th>
                <th>角色代码</th>
                <th>加入时间</th>
                <th>操作</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="user in users" :key="user.id">
                <td class="cell-strong">{{ user.loginId }}</td>
                <td>{{ user.displayName }}</td>
                <td><span class="status-badge" :class="`user-${user.status.toLowerCase()}`">{{ user.status }}</span></td>
                <td><code class="role-code">{{ user.roleCode }}</code></td>
                <td :title="user.joinedAt">{{ formatDateTime(user.joinedAt) }}</td>
                <td>
                  <div class="row-actions">
                    <button type="button" class="text-button" :disabled="busyId !== null" @click="openEdit(user)">编辑</button>
                    <button
                      type="button"
                      class="text-button"
                      :disabled="busyId !== null"
                      @click="resetPassword(user)"
                    >
                      {{ busyId === user.id && busyAction === 'reset' ? '重置中…' : '重置密码' }}
                    </button>
                    <button
                      type="button"
                      class="text-button action-danger"
                      :disabled="busyId !== null"
                      @click="remove(user)"
                    >
                      {{ busyId === user.id && busyAction === 'delete' ? '删除中…' : '删除' }}
                    </button>
                  </div>
                </td>
              </tr>
            </tbody>
          </table>
        </div>
        <AdminPagination
          :page="page"
          :size="size"
          :total="total"
          :disabled="loading || busyId !== null"
          @change="changePage"
        />
      </template>
    </section>

    <div v-if="formOpen" class="modal-layer" @click.self="closeForm">
      <section
        class="dialog user-dialog"
        role="dialog"
        aria-modal="true"
        :aria-label="editingUser ? '编辑用户' : '新建用户'"
      >
        <div class="dialog-h">
          <div>
            <h3>{{ editingUser ? '编辑用户' : '新建用户' }}</h3>
            <p>{{ editingUser ? '登录账号不可修改，可更新显示名称、角色和状态。' : '初始密码由服务端返回，创建成功后仅显示 5 秒。' }}</p>
          </div>
          <button type="button" class="icon-button" aria-label="关闭" :disabled="saving" @click="closeForm">×</button>
        </div>

        <form class="content-form" @submit.prevent="submit">
          <label class="form-field">
            <span>登录账号 <b aria-hidden="true">*</b></span>
            <input
              v-model="form.loginId"
              type="text"
              maxlength="32"
              required
              autocomplete="off"
              placeholder="请输入登录账号"
              :readonly="editingUser !== null"
              :disabled="saving"
            >
          </label>
          <label class="form-field">
            <span>显示名称 <b aria-hidden="true">*</b></span>
            <input
              v-model="form.displayName"
              type="text"
              maxlength="32"
              required
              autocomplete="off"
              placeholder="请输入显示名称"
              :disabled="saving"
            >
          </label>
          <label class="form-field">
            <span>角色 <b aria-hidden="true">*</b></span>
            <select v-model="form.roleCode" required :disabled="saving">
              <option value="member">member</option>
              <option value="tenant_admin">tenant_admin</option>
            </select>
          </label>
          <label v-if="editingUser" class="form-field">
            <span>状态 <b aria-hidden="true">*</b></span>
            <select v-model="form.status" required :disabled="saving">
              <option value="active">active（启用）</option>
              <option value="disabled">disabled（停用）</option>
            </select>
          </label>

          <p v-if="formError" class="form-error" role="alert">{{ formError }}</p>
          <div class="dialog-actions">
            <button type="button" class="button button-secondary" :disabled="saving" @click="closeForm">取消</button>
            <button type="submit" class="button button-primary" :disabled="saving">
              {{ saving ? (editingUser ? '保存中…' : '创建中…') : (editingUser ? '保存' : '创建') }}
            </button>
          </div>
        </form>
      </section>
    </div>

    <div v-if="temporaryPassword" class="modal-layer" @click.self="clearTemporaryPassword">
      <section class="dialog password-dialog" role="dialog" aria-modal="true" aria-labelledby="temporary-password-title">
        <div class="dialog-h">
          <div>
            <h3 id="temporary-password-title">新密码仅显示一次</h3>
            <p>账号：{{ temporaryPassword.loginId }}</p>
          </div>
          <button type="button" class="icon-button" aria-label="关闭并清除密码" @click="clearTemporaryPassword">×</button>
        </div>
        <div class="temporary-password">
          <p>请立即复制并妥善保存，关闭后无法再次查看。</p>
          <code class="temporary-password-value">{{ temporaryPassword.password }}</code>
          <p class="temporary-password-countdown" role="status">
            页面将在 <strong>{{ passwordSecondsRemaining }}</strong> 秒后自动清除密码
          </p>
          <div class="dialog-actions">
            <button type="button" class="button button-primary" @click="clearTemporaryPassword">关闭并清除</button>
          </div>
        </div>
      </section>
    </div>
  </div>
</template>
