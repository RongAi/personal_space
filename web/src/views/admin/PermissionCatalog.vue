<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import {
  createPermission,
  deletePermission,
  fetchPermissions,
  syncPermissions,
  updatePermission,
  type PermissionView,
} from '@/api/rbac'
import { getErrorMessage } from './shared'

interface PermissionFormState {
  appCode: string
  moduleCode: string
  action: string
  name: string
  permType: string
  status: string
  sortOrder: number
  permCode: string
}

const items = ref<PermissionView[]>([])
const loading = ref(true)
const loadError = ref('')
const feedback = ref('')
const feedbackError = ref(false)
const syncing = ref(false)
const appFilter = ref('')
const typeFilter = ref('')
const statusFilter = ref('')

const formOpen = ref(false)
const editing = ref(false)
const saving = ref(false)
const formError = ref('')
const form = ref<PermissionFormState>(blankForm())

const apps = computed(() => Array.from(new Set(items.value.map((item) => item.appCode))).sort())
const groups = computed(() => {
  const filtered = items.value.filter((item) => {
    if (appFilter.value && item.appCode !== appFilter.value) return false
    if (typeFilter.value && item.permType !== typeFilter.value) return false
    if (statusFilter.value && item.status !== statusFilter.value) return false
    return true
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

function blankForm(): PermissionFormState {
  return {
    appCode: 'rp-portal',
    moduleCode: '',
    action: '',
    name: '',
    permType: 'API',
    status: 'active',
    sortOrder: 100,
    permCode: '',
  }
}

async function load(): Promise<void> {
  loading.value = true
  loadError.value = ''
  try {
    items.value = await fetchPermissions()
  } catch (error) {
    items.value = []
    loadError.value = getErrorMessage(error, '权限点加载失败，请稍后重试')
  } finally {
    loading.value = false
  }
}

async function sync(): Promise<void> {
  if (syncing.value) return
  syncing.value = true
  try {
    const result = await syncPermissions()
    feedbackError.value = false
    feedback.value = result.created > 0 ? `已补齐 ${result.created} 个权限点` : '权限点已是最新'
    await load()
  } catch (error) {
    feedbackError.value = true
    feedback.value = getErrorMessage(error, '权限点同步失败，请稍后重试')
  } finally {
    syncing.value = false
  }
}

function openCreate(): void {
  editing.value = false
  form.value = blankForm()
  formError.value = ''
  formOpen.value = true
}

function openEdit(item: PermissionView): void {
  editing.value = true
  form.value = {
    appCode: item.appCode,
    moduleCode: item.moduleCode,
    action: item.action,
    name: item.name,
    permType: item.permType,
    status: item.status,
    sortOrder: item.sortOrder,
    permCode: item.permCode,
  }
  formError.value = ''
  formOpen.value = true
}

function closeForm(): void {
  if (saving.value) return
  formOpen.value = false
  formError.value = ''
}

async function submit(): Promise<void> {
  if (saving.value) return
  saving.value = true
  formError.value = ''
  try {
    if (editing.value) {
      await updatePermission(form.value.permCode, {
        name: form.value.name.trim(),
        permType: form.value.permType,
        status: form.value.status,
        sortOrder: form.value.sortOrder,
      })
      feedbackError.value = false
      feedback.value = `权限点「${form.value.permCode}」已更新`
    } else {
      await createPermission({
        appCode: form.value.appCode.trim(),
        moduleCode: form.value.moduleCode.trim() || '*',
        action: form.value.action.trim(),
        name: form.value.name.trim(),
        permType: form.value.permType,
        sortOrder: form.value.sortOrder,
      })
      feedbackError.value = false
      feedback.value = '权限点已创建'
    }
    formOpen.value = false
    await load()
  } catch (error) {
    formError.value = getErrorMessage(error, '保存失败，请稍后重试')
  } finally {
    saving.value = false
  }
}

async function remove(item: PermissionView): Promise<void> {
  if (!window.confirm(`确定删除权限点「${item.permCode}」吗？被角色引用时无法删除。`)) return
  try {
    await deletePermission(item.permCode)
    feedbackError.value = false
    feedback.value = `权限点「${item.permCode}」已删除`
    await load()
  } catch (error) {
    feedbackError.value = true
    feedback.value = getErrorMessage(error, '权限点删除失败，请稍后重试')
  }
}

onMounted(() => {
  void load()
})
</script>

<template>
  <div class="admin-page permission-catalog-page">
    <div class="page-h">
      <div>
        <h2>权限点目录</h2>
        <span>按「应用 → 模块 → 操作」维护 API、菜单与按钮共用的权限编码</span>
      </div>
      <div class="page-h-actions">
        <button v-perm="'sso:permission:sync'" type="button" class="button button-secondary" :disabled="syncing" @click="sync">
          {{ syncing ? '同步中…' : '同步应用权限点' }}
        </button>
        <button v-perm="'sso:permission:sync'" type="button" class="btn-new" @click="openCreate">+ 新建权限点</button>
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

    <section class="card filter-card" aria-label="权限点筛选">
      <select v-model="appFilter" class="button button-secondary" aria-label="应用筛选">
        <option value="">全部应用</option>
        <option v-for="app in apps" :key="app" :value="app">{{ app }}</option>
      </select>
      <select v-model="typeFilter" class="button button-secondary" aria-label="类型筛选">
        <option value="">全部类型</option>
        <option value="API">API</option>
        <option value="MENU">MENU</option>
        <option value="BUTTON">BUTTON</option>
      </select>
      <select v-model="statusFilter" class="button button-secondary" aria-label="状态筛选">
        <option value="">全部状态</option>
        <option value="active">启用</option>
        <option value="disabled">停用</option>
      </select>
      <button type="button" class="button button-secondary" :disabled="loading" @click="appFilter = ''; typeFilter = ''; statusFilter = ''">
        重置
      </button>
      <span class="filter-note">共 {{ items.length }} 个权限点</span>
    </section>

    <div v-if="loading" class="card state-block" role="status">
      <span class="loading-spinner" aria-hidden="true"></span>
      <p>正在加载权限点…</p>
    </div>
    <div v-else-if="loadError" class="card state-block state-error" role="alert">
      <h3>权限点暂时无法加载</h3>
      <p>{{ loadError }}</p>
      <button type="button" class="button button-primary" @click="load">重新加载</button>
    </div>
    <div v-else-if="groups.length === 0" class="card state-block">
      <h3>没有匹配的权限点</h3>
      <p>可先点击「同步应用权限点」按应用补齐基础权限。</p>
    </div>

    <template v-else>
      <section v-for="group in groups" :key="group.appCode" class="card perm-group">
      <header class="perm-group-h">
        <b>{{ group.appCode }}</b>
        <span class="cell-sub">{{ group.modules.reduce((sum, module) => sum + module.items.length, 0) }} 个权限点</span>
      </header>
      <div v-for="module in group.modules" :key="module.moduleCode" class="perm-module">
        <div class="perm-module-h">
          模块 <code class="role-code">{{ module.moduleCode }}</code>
        </div>
        <table class="data-table">
          <thead>
            <tr>
              <th>权限编码</th>
              <th>名称</th>
              <th>类型</th>
              <th>状态</th>
              <th>排序</th>
              <th class="cell-actions">操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="item in module.items" :key="item.permCode">
              <td><code class="role-code">{{ item.permCode }}</code></td>
              <td>{{ item.name }}</td>
              <td>{{ item.permType }}</td>
              <td>
                <span class="status-badge" :class="item.status === 'active' ? 'user-active' : 'user-disabled'">
                  {{ item.status === 'active' ? '启用' : '停用' }}
                </span>
                <span v-if="item.builtin" class="tag-chip">内置</span>
              </td>
              <td>{{ item.sortOrder }}</td>
              <td class="cell-actions">
                <button v-perm="'sso:permission:sync'" type="button" class="text-button" @click="openEdit(item)">编辑</button>
                <button
                  v-if="!item.builtin"
                  v-perm="'sso:permission:sync'"
                  type="button"
                  class="text-button action-danger"
                  @click="remove(item)"
                >
                  删除
                </button>
              </td>
            </tr>
          </tbody>
        </table>
      </div>
      </section>
    </template>

    <div v-if="formOpen" class="modal-layer" @click.self="closeForm">
      <section class="dialog" role="dialog" aria-modal="true" :aria-label="editing ? '编辑权限点' : '新建权限点'">
        <div class="dialog-h">
          <div>
            <h3>{{ editing ? '编辑权限点' : '新建权限点' }}</h3>
            <p>{{ editing ? '权限编码是唯一标识，创建后不可修改。' : '编码规则：{appCode}:{moduleCode}:{action}' }}</p>
          </div>
          <button type="button" class="icon-button" aria-label="关闭" :disabled="saving" @click="closeForm">×</button>
        </div>

        <form class="content-form" @submit.prevent="submit">
          <div class="form-row">
            <label class="form-field">
              <span>应用编码 <b aria-hidden="true">*</b></span>
              <input v-model="form.appCode" type="text" maxlength="32" required :readonly="editing" :disabled="saving">
            </label>
            <label class="form-field">
              <span>模块编码</span>
              <input v-model="form.moduleCode" type="text" maxlength="24" placeholder="留空表示 *" :readonly="editing" :disabled="saving">
            </label>
          </div>

          <label class="form-field">
            <span>操作 <b aria-hidden="true">*</b></span>
            <input v-model="form.action" type="text" maxlength="24" required placeholder="例如 read / create / approve" :readonly="editing" :disabled="saving">
          </label>

          <label class="form-field">
            <span>名称 <b aria-hidden="true">*</b></span>
            <input v-model="form.name" type="text" maxlength="64" required :disabled="saving">
          </label>

          <div class="form-row">
            <label class="form-field">
              <span>类型</span>
              <select v-model="form.permType" :disabled="saving">
                <option value="API">API</option>
                <option value="MENU">MENU</option>
                <option value="BUTTON">BUTTON</option>
              </select>
            </label>
            <label v-if="editing" class="form-field">
              <span>状态</span>
              <select v-model="form.status" :disabled="saving">
                <option value="active">启用</option>
                <option value="disabled">停用</option>
              </select>
            </label>
            <label class="form-field">
              <span>排序</span>
              <input v-model.number="form.sortOrder" type="number" step="1" min="0" :disabled="saving">
            </label>
          </div>

          <p v-if="formError" class="form-error" role="alert">{{ formError }}</p>

          <div class="dialog-actions">
            <button type="button" class="button button-secondary" :disabled="saving" @click="closeForm">取消</button>
            <button type="submit" class="button button-primary" :disabled="saving">{{ saving ? '保存中…' : '保存' }}</button>
          </div>
        </form>
      </section>
    </div>
  </div>
</template>

<style scoped>
.page-h-actions {
  display: flex;
  gap: 10px;
}

.perm-group {
  margin-top: 16px;
}

.perm-group-h {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  padding-bottom: 10px;
  border-bottom: 1px solid rgba(15, 40, 52, 0.08);
}

.perm-module {
  margin-top: 14px;
}

.perm-module-h {
  margin-bottom: 6px;
  font-size: 13px;
  color: rgba(15, 40, 52, 0.62);
}
</style>
