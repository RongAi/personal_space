<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { fetchAdminUsers, type DirectoryUser } from '@/api/content'
import {
  createRole,
  deleteRole,
  fetchMemberRoles,
  fetchPermissions,
  fetchRole,
  fetchRoles,
  replaceMemberRoles,
  updateRole,
  type PermissionView,
  type RoleView,
} from '@/api/rbac'
import { usePermissionStore } from '@/stores/permission'
import { formatDateTime, getErrorMessage } from './shared'

interface RoleFormState {
  roleCode: string
  name: string
  description: string
  status: string
  version: number
}

const permissionStore = usePermissionStore()

const roles = ref<RoleView[]>([])
const permissions = ref<PermissionView[]>([])
const loading = ref(true)
const loadError = ref('')
const feedback = ref('')
const feedbackError = ref(false)
const busyCode = ref('')

const formOpen = ref(false)
const editing = ref(false)
const saving = ref(false)
const formError = ref('')
const form = ref<RoleFormState>(blankForm())
const selectedPermissions = ref<string[]>([])
const appScopes = ref<string[]>([])
const moduleScopes = ref('')
const permissionKeyword = ref('')

const memberOpen = ref(false)
const memberBusy = ref(false)
const memberError = ref('')
const memberUsers = ref<DirectoryUser[]>([])
const memberUser = ref<DirectoryUser | null>(null)
const memberRoles = ref<string[]>([])
const memberPermissions = ref<string[]>([])

const editingBuiltinAdmin = computed(() => editing.value && form.value.roleCode === 'tenant_admin')

const permissionGroups = computed(() => {
  const keyword = permissionKeyword.value.trim().toLowerCase()
  const filtered = permissions.value.filter((item) => {
    if (!keyword) return true
    return (
      item.permCode.toLowerCase().includes(keyword) ||
      item.name.toLowerCase().includes(keyword)
    )
  })
  const map = new Map<string, Map<string, PermissionView[]>>()
  for (const item of filtered) {
    const modules = map.get(item.appCode) ?? new Map<string, PermissionView[]>()
    const list = modules.get(item.moduleCode) ?? []
    list.push(item)
    modules.set(item.moduleCode, list)
    map.set(item.appCode, modules)
  }
  return Array.from(map.entries())
    .sort(([a], [b]) => a.localeCompare(b))
    .map(([appCode, modules]) => ({
      appCode,
      modules: Array.from(modules.entries())
        .sort(([a], [b]) => a.localeCompare(b))
        .map(([moduleCode, list]) => ({
          moduleCode,
          items: list.slice().sort((a, b) => a.sortOrder - b.sortOrder || a.permCode.localeCompare(b.permCode)),
        })),
    }))
})

function blankForm(): RoleFormState {
  return { roleCode: '', name: '', description: '', status: 'active', version: 0 }
}

async function load(): Promise<void> {
  loading.value = true
  loadError.value = ''
  try {
    const [roleList, permissionList] = await Promise.all([fetchRoles(), fetchPermissions()])
    roles.value = roleList
    permissions.value = permissionList
  } catch (error) {
    loadError.value = getErrorMessage(error, '角色与权限点加载失败，请稍后重试')
  } finally {
    loading.value = false
  }
}

async function openCreate(): Promise<void> {
  editing.value = false
  form.value = blankForm()
  selectedPermissions.value = []
  appScopes.value = []
  moduleScopes.value = ''
  permissionKeyword.value = ''
  formError.value = ''
  formOpen.value = true
}

async function openEdit(role: RoleView): Promise<void> {
  editing.value = true
  form.value = {
    roleCode: role.roleCode,
    name: role.name,
    description: role.description,
    status: role.status,
    version: role.version,
  }
  selectedPermissions.value = []
  appScopes.value = role.scopes.filter((scope) => scope.type === 'APP').map((scope) => scope.code)
  moduleScopes.value = role.scopes
    .filter((scope) => scope.type === 'MODULE')
    .map((scope) => scope.code)
    .join(', ')
  permissionKeyword.value = ''
  formError.value = ''
  formOpen.value = true
  try {
    const detail = await fetchRole(role.roleCode)
    selectedPermissions.value = detail.permissions.filter((code) => code !== '*:*:*')
  } catch (error) {
    formError.value = getErrorMessage(error, '角色权限加载失败')
  }
}

function closeForm(): void {
  if (saving.value) return
  formOpen.value = false
  formError.value = ''
}

function togglePermission(code: string): void {
  if (editingBuiltinAdmin.value) return
  const current = selectedPermissions.value.slice()
  const index = current.indexOf(code)
  if (index >= 0) {
    current.splice(index, 1)
  } else {
    current.push(code)
  }
  selectedPermissions.value = current
}

function toggleModule(moduleCode: string, items: PermissionView[]): void {
  if (editingBuiltinAdmin.value) return
  const allSelected = items.every((item) => selectedPermissions.value.includes(item.permCode))
  const codes = items.map((item) => item.permCode)
  selectedPermissions.value = allSelected
    ? selectedPermissions.value.filter((code) => !codes.includes(code))
    : Array.from(new Set([...selectedPermissions.value, ...codes]))
}

function toggleAppScope(appCode: string): void {
  const current = appScopes.value.slice()
  const index = current.indexOf(appCode)
  if (index >= 0) {
    current.splice(index, 1)
  } else {
    current.push(appCode)
  }
  appScopes.value = current
}

function splitCsv(value: string): string[] {
  return value
    .split(/[,，\s]+/)
    .map((item) => item.trim())
    .filter((item) => item.length > 0)
}

async function submit(): Promise<void> {
  if (saving.value) return
  const roleCode = form.value.roleCode.trim()
  const name = form.value.name.trim()
  if (!roleCode || !/^[a-z0-9][a-z0-9-]{0,31}$/.test(roleCode)) {
    formError.value = '角色编码需为 1–32 位小写字母、数字或连字符'
    return
  }
  if (!name) {
    formError.value = '请填写角色名称'
    return
  }
  saving.value = true
  formError.value = ''
  const scopes = [
    ...appScopes.value.map((code) => ({ type: 'APP' as const, code })),
    ...splitCsv(moduleScopes.value).map((code) => ({ type: 'MODULE' as const, code })),
  ]
  try {
    if (editing.value) {
      await updateRole(roleCode, form.value.version, {
        version: form.value.version,
        name,
        description: form.value.description.trim(),
        status: form.value.status,
        permissions: editingBuiltinAdmin.value ? undefined : selectedPermissions.value,
        scopes,
      })
      feedbackError.value = false
      feedback.value = `角色「${name}」已更新`
    } else {
      await createRole({
        roleCode,
        name,
        description: form.value.description.trim(),
        status: form.value.status,
        permissions: selectedPermissions.value,
        scopes,
      })
      feedbackError.value = false
      feedback.value = `角色「${name}」已创建`
    }
    formOpen.value = false
    await load()
  } catch (error) {
    formError.value = getErrorMessage(error, '角色保存失败，请稍后重试')
  } finally {
    saving.value = false
  }
}

async function remove(role: RoleView): Promise<void> {
  if (busyCode.value) return
  if (!window.confirm(`确定删除角色「${role.name}」吗？已分配给成员时无法删除。`)) return
  busyCode.value = role.roleCode
  try {
    await deleteRole(role.roleCode, role.version)
    feedbackError.value = false
    feedback.value = `角色「${role.name}」已删除`
    await load()
  } catch (error) {
    feedbackError.value = true
    feedback.value = getErrorMessage(error, '角色删除失败，请稍后重试')
  } finally {
    busyCode.value = ''
  }
}

async function openMemberAssign(): Promise<void> {
  memberOpen.value = true
  memberUser.value = null
  memberRoles.value = []
  memberPermissions.value = []
  memberError.value = ''
  memberBusy.value = true
  try {
    const result = await fetchAdminUsers({ size: 100 })
    memberUsers.value = result.items
  } catch (error) {
    memberError.value = getErrorMessage(error, '成员列表加载失败')
  } finally {
    memberBusy.value = false
  }
}

async function selectMember(user: DirectoryUser): Promise<void> {
  memberUser.value = user
  memberBusy.value = true
  memberError.value = ''
  try {
    const detail = await fetchMemberRoles(user.id)
    memberRoles.value = detail.roles.slice()
    memberPermissions.value = detail.permissions.slice()
  } catch (error) {
    memberError.value = getErrorMessage(error, '成员角色加载失败')
  } finally {
    memberBusy.value = false
  }
}

async function toggleMemberRole(roleCode: string): Promise<void> {
  if (!memberUser.value) return
  const current = memberRoles.value.slice()
  const index = current.indexOf(roleCode)
  if (index >= 0) {
    current.splice(index, 1)
  } else {
    current.push(roleCode)
  }
  await saveMemberRoles(current)
}

async function saveMemberRoles(rolesOfMember: string[]): Promise<void> {
  if (!memberUser.value || memberBusy.value) return
  memberBusy.value = true
  memberError.value = ''
  try {
    const detail = await replaceMemberRoles(memberUser.value.id, rolesOfMember)
    memberRoles.value = detail.roles.slice()
    memberPermissions.value = detail.permissions.slice()
    feedbackError.value = false
    feedback.value = `成员「${memberUser.value.displayName}」角色已更新`
    await load()
  } catch (error) {
    memberError.value = getErrorMessage(error, '成员角色更新失败，请稍后重试')
  } finally {
    memberBusy.value = false
  }
}

onMounted(() => {
  void load()
})
</script>

<template>
  <div class="admin-page role-management-page">
    <div class="page-h">
      <div>
        <h2>角色与权限</h2>
        <span>维护角色、角色权限矩阵、数据范围与成员授权</span>
      </div>
      <div class="page-h-actions">
        <button v-perm="'sso:role:assign'" type="button" class="button button-secondary" @click="openMemberAssign">成员授权</button>
        <button v-perm="'sso:role:create'" type="button" class="btn-new" @click="openCreate">+ 新建角色</button>
      </div>
    </div>

    <div
      v-if="feedback"
      class="feedback-banner"
      :class="{ 'feedback-error': feedbackError }"
      :role="feedbackError ? 'alert' : 'status'"
    >
      {{ feedback }}
    </div>

    <div v-if="loading" class="card state-block" role="status">
      <span class="loading-spinner" aria-hidden="true"></span>
      <p>正在加载角色…</p>
    </div>
    <div v-else-if="loadError" class="card state-block state-error" role="alert">
      <h3>角色暂时无法加载</h3>
      <p>{{ loadError }}</p>
      <button type="button" class="button button-primary" @click="load">重新加载</button>
    </div>

    <section v-else class="card">
      <table class="data-table">
        <thead>
          <tr>
            <th>角色</th>
            <th>权限</th>
            <th>成员</th>
            <th>数据范围</th>
            <th>状态</th>
            <th>更新时间</th>
            <th class="cell-actions">操作</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="role in roles" :key="role.roleCode">
            <td>
              <b>{{ role.name }}</b>
              <div class="cell-sub"><code class="role-code">{{ role.roleCode }}</code></div>
            </td>
            <td>{{ role.permissionCount }} 个</td>
            <td>{{ role.memberCount }} 人</td>
            <td>
              <template v-if="role.roleCode === 'tenant_admin'">全租户</template>
              <template v-else-if="role.scopes.length === 0">全租户</template>
              <template v-else>
                <span v-for="scope in role.scopes" :key="`${scope.type}:${scope.code}`" class="tag-chip">
                  {{ scope.type }}:{{ scope.code }}
                </span>
              </template>
            </td>
            <td>
              <span class="status-badge" :class="role.status === 'active' ? 'user-active' : 'user-disabled'">
                {{ role.status === 'active' ? '启用' : '停用' }}
              </span>
              <span v-if="role.builtin" class="tag-chip">内置</span>
            </td>
            <td class="cell-sub">{{ formatDateTime(role.updatedAt) }}</td>
            <td class="cell-actions">
              <button v-perm="'sso:role:update'" type="button" class="text-button" @click="openEdit(role)">编辑</button>
              <button
                v-if="!role.builtin"
                v-perm="'sso:role:delete'"
                type="button"
                class="text-button action-danger"
                :disabled="!!busyCode"
                @click="remove(role)"
              >
                删除
              </button>
            </td>
          </tr>
        </tbody>
      </table>
    </section>

    <div v-if="formOpen" class="modal-layer" @click.self="closeForm">
      <section class="dialog role-dialog" role="dialog" aria-modal="true" :aria-label="editing ? '编辑角色' : '新建角色'">
        <div class="dialog-h">
          <div>
            <h3>{{ editing ? '编辑角色' : '新建角色' }}</h3>
            <p>内置角色不可删除；tenant_admin 固定拥有全部权限。</p>
          </div>
          <button type="button" class="icon-button" aria-label="关闭" :disabled="saving" @click="closeForm">×</button>
        </div>

        <form class="content-form" @submit.prevent="submit">
          <div class="form-row">
            <label class="form-field">
              <span>角色编码 <b aria-hidden="true">*</b></span>
              <input v-model="form.roleCode" type="text" maxlength="32" required :readonly="editing" :disabled="saving" placeholder="例如 content_reviewer">
            </label>
            <label class="form-field">
              <span>角色名称 <b aria-hidden="true">*</b></span>
              <input v-model="form.name" type="text" maxlength="64" required :disabled="saving">
            </label>
          </div>

          <label class="form-field">
            <span>说明</span>
            <input v-model="form.description" type="text" maxlength="200" :disabled="saving">
          </label>

          <div class="form-row">
            <label class="form-field">
              <span>状态</span>
              <select v-model="form.status" :disabled="saving">
                <option value="active">启用</option>
                <option value="disabled">停用</option>
              </select>
            </label>
            <div class="form-field">
              <span>应用数据范围</span>
              <div class="model-chips">
                <button
                  v-for="app in permissionStore.apps"
                  :key="app.appCode"
                  type="button"
                  class="model-chip"
                  :class="{ on: appScopes.includes(app.appCode) }"
                  :disabled="saving"
                  @click="toggleAppScope(app.appCode)"
                >
                  {{ app.name }}（{{ app.appCode }}）
                </button>
                <span v-if="permissionStore.apps.length === 0" class="cell-sub">暂无可选应用</span>
              </div>
            </div>
          </div>

          <label class="form-field">
            <span>模块数据范围（逗号分隔，留空表示不限）</span>
            <input v-model="moduleScopes" type="text" :disabled="saving" placeholder="例如 learning, health">
          </label>

          <div class="form-field">
            <span>权限点</span>
            <input v-model="permissionKeyword" type="search" placeholder="搜索权限编码或名称" :disabled="saving">
            <p v-if="editingBuiltinAdmin" class="inline-empty">tenant_admin 固定拥有 *:*:*，无需逐项勾选。</p>
            <div class="perm-matrix">
              <div v-for="group in permissionGroups" :key="group.appCode" class="perm-app">
                <b class="perm-app-h">{{ group.appCode }}</b>
                <div v-for="module in group.modules" :key="module.moduleCode" class="perm-module">
                  <button
                    type="button"
                    class="perm-module-h text-button"
                    :disabled="saving || editingBuiltinAdmin"
                    @click="toggleModule(module.moduleCode, module.items)"
                  >
                    模块 {{ module.moduleCode }}（全选/取消）
                  </button>
                  <label v-for="item in module.items" :key="item.permCode" class="perm-item">
                    <input
                      type="checkbox"
                      :checked="selectedPermissions.includes(item.permCode)"
                      :disabled="saving || editingBuiltinAdmin"
                      @change="togglePermission(item.permCode)"
                    >
                    <span>{{ item.name }}</span>
                    <code class="role-code">{{ item.permCode }}</code>
                  </label>
                </div>
              </div>
            </div>
          </div>

          <p v-if="formError" class="form-error" role="alert">{{ formError }}</p>

          <div class="dialog-actions">
            <button type="button" class="button button-secondary" :disabled="saving" @click="closeForm">取消</button>
            <button type="submit" class="button button-primary" :disabled="saving">{{ saving ? '保存中…' : '保存' }}</button>
          </div>
        </form>
      </section>
    </div>

    <div v-if="memberOpen" class="modal-layer" @click.self="memberOpen = false">
      <section class="dialog role-dialog" role="dialog" aria-modal="true" aria-label="成员授权">
        <div class="dialog-h">
          <div>
            <h3>成员授权</h3>
            <p>为成员分配多个角色，权限取并集。</p>
          </div>
          <button type="button" class="icon-button" aria-label="关闭" @click="memberOpen = false">×</button>
        </div>

        <div class="content-form member-layout">
          <div class="member-list">
            <p v-if="memberBusy && memberUsers.length === 0" class="cell-sub">正在加载成员…</p>
            <button
              v-for="user in memberUsers"
              :key="user.id"
              type="button"
              class="member-item"
              :class="{ on: memberUser?.id === user.id }"
              @click="selectMember(user)"
            >
              <b>{{ user.displayName }}</b>
              <span class="cell-sub">{{ user.loginId }} · {{ user.roleCode }}</span>
            </button>
          </div>

          <div class="member-detail">
            <p v-if="!memberUser" class="inline-empty">请选择左侧成员查看与调整角色。</p>
            <template v-else>
              <h4>{{ memberUser.displayName }} 的角色</h4>
              <label v-for="role in roles" :key="role.roleCode" class="perm-item">
                <input
                  type="checkbox"
                  :checked="memberRoles.includes(role.roleCode)"
                  :disabled="memberBusy || role.status !== 'active'"
                  @change="toggleMemberRole(role.roleCode)"
                >
                <span>{{ role.name }}</span>
                <code class="role-code">{{ role.roleCode }}</code>
              </label>
              <p class="cell-sub">权限并集：{{ memberPermissions.length }} 项</p>
              <div v-if="memberError" class="form-error" role="alert">{{ memberError }}</div>
            </template>
          </div>
        </div>
      </section>
    </div>
  </div>
</template>

<style scoped>
.page-h-actions {
  display: flex;
  gap: 10px;
}

.role-dialog {
  width: min(860px, 94vw);
}

.perm-matrix {
  max-height: 260px;
  overflow: auto;
  margin-top: 8px;
  padding-right: 6px;
}

.perm-app {
  margin-bottom: 12px;
}

.perm-app-h {
  display: block;
  margin-bottom: 4px;
}

.perm-module {
  margin: 6px 0 10px 10px;
}

.perm-module-h {
  padding: 0;
  font-size: 12px;
  color: rgba(15, 40, 52, 0.62);
}

.perm-item {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 3px 0 3px 12px;
  font-size: 13px;
}

.perm-item .role-code {
  margin-left: auto;
}

.member-layout {
  display: grid;
  grid-template-columns: minmax(220px, 1fr) minmax(260px, 1.2fr);
  gap: 16px;
}

.member-list {
  max-height: 380px;
  overflow: auto;
  border-right: 1px solid rgba(15, 40, 52, 0.08);
  padding-right: 12px;
}

.member-item {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: 2px;
  width: 100%;
  padding: 8px 10px;
  border: 0;
  border-radius: 8px;
  background: transparent;
  cursor: pointer;
  text-align: left;
}

.member-item:hover,
.member-item.on {
  background: rgba(79, 139, 160, 0.12);
}

.member-detail {
  max-height: 380px;
  overflow: auto;
}
</style>
