<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import {
  createTaskModule,
  deleteTaskModule,
  fetchTaskModules,
  fetchTaskOptions,
  updateTaskModule,
  type TaskModule,
} from '@/api/tasks'
import { usePermissionStore } from '@/stores/permission'
import { formatDateTime, getErrorMessage } from './shared'

interface ModuleFormState {
  id: number | null
  code: string
  appCode: string
  name: string
  moduleType: string
  description: string
  icon: string
  color: string
  keywords: string
  taskTypes: string
  sortOrder: number
  enabled: boolean
  version: number
}

const router = useRouter()
const permissionStore = usePermissionStore()

const modules = ref<TaskModule[]>([])
const q = ref('')
const loading = ref(true)
const loadError = ref('')
const feedback = ref('')
const feedbackError = ref(false)
const busyId = ref<number | null>(null)

const taskTypeChoices = ref<string[]>([])

const formOpen = ref(false)
const form = ref<ModuleFormState>(blankForm())
const saving = ref(false)
const formError = ref('')

const editing = computed(() => form.value.id !== null)
const selectedTaskTypes = computed<string[]>(() => splitList(form.value.taskTypes))

function splitList(value: string): string[] {
  const seen = new Set<string>()
  const result: string[] = []
  for (const raw of value.split(/[,，、;；]+/)) {
    const item = raw.trim()
    if (item && !seen.has(item)) {
      seen.add(item)
      result.push(item)
    }
  }
  return result
}

function blankForm(): ModuleFormState {
  return {
    id: null,
    code: '',
    appCode: permissionStore.apps[0]?.appCode || 'rp-portal',
    name: '',
    moduleType: 'BUSINESS',
    description: '',
    icon: '▣',
    color: '#4f8ba0',
    keywords: '',
    taskTypes: '',
    sortOrder: 10,
    enabled: true,
    version: 0,
  }
}

function moduleColor(value?: string): string {
  const color = (value || '').trim()
  return /^#[0-9a-fA-F]{6}$/.test(color) ? color : '#4f8ba0'
}

function moduleIconStyle(item: TaskModule): Record<string, string> {
  const color = moduleColor(item.color)
  return { color, borderColor: color, background: `${color}1a` }
}

function moduleCardStyle(item: TaskModule): Record<string, string> {
  return { borderTopColor: moduleColor(item.color) }
}

async function load(): Promise<void> {
  loading.value = true
  loadError.value = ''
  try {
    modules.value = await fetchTaskModules({ q: q.value })
  } catch (error) {
    modules.value = []
    loadError.value = getErrorMessage(error, '模块列表加载失败，请稍后重试')
  } finally {
    loading.value = false
  }
}

async function loadOptions(): Promise<void> {
  try {
    const options = await fetchTaskOptions()
    taskTypeChoices.value = options.taskTypes
  } catch {
    taskTypeChoices.value = []
  }
}

function search(): void {
  feedback.value = ''
  void load()
}

function reset(): void {
  q.value = ''
  feedback.value = ''
  void load()
}

function openCreate(): void {
  if (busyId.value !== null) return
  const maxSort = modules.value.reduce((max, item) => Math.max(max, item.sortOrder), 0)
  form.value = blankForm()
  form.value.sortOrder = maxSort + 10
  formError.value = ''
  formOpen.value = true
}

function openEdit(item: TaskModule): void {
  if (busyId.value !== null) return
  form.value = {
    id: item.id,
    code: item.code,
    appCode: item.appCode,
    name: item.name,
    moduleType: item.moduleType,
    description: item.description,
    icon: item.icon,
    color: item.color || '#4f8ba0',
    keywords: item.keywords,
    taskTypes: item.taskTypes,
    sortOrder: item.sortOrder,
    enabled: item.enabled,
    version: item.version,
  }
  formError.value = ''
  formOpen.value = true
}

function closeForm(): void {
  if (saving.value) return
  formOpen.value = false
  formError.value = ''
}

function toggleTaskType(type: string): void {
  const current = selectedTaskTypes.value.slice()
  const index = current.indexOf(type)
  if (index >= 0) {
    current.splice(index, 1)
  } else {
    current.push(type)
  }
  form.value.taskTypes = current.join(', ')
}

async function submit(): Promise<void> {
  if (saving.value) return
  const code = form.value.code.trim().toLowerCase()
  const name = form.value.name.trim()
  if (!code) {
    formError.value = '请填写模块 code'
    return
  }
  if (!/^[a-z][a-z0-9_-]{0,31}$/.test(code)) {
    formError.value = 'code 需以小写字母开头，仅含小写字母、数字、下划线或短横线，最长 32 位'
    return
  }
  if (!name) {
    formError.value = '请填写模块名称'
    return
  }
  if (!form.value.appCode) {
    formError.value = '请选择所属应用'
    return
  }
  const color = form.value.color.trim() || '#2e5561'
  if (!/^#[0-9a-fA-F]{6}$/.test(color)) {
    formError.value = '主色需为 #RRGGBB 格式，例如 #4f8ba0'
    return
  }
  if (!Number.isInteger(form.value.sortOrder) || form.value.sortOrder < 0 || form.value.sortOrder > 9999) {
    formError.value = '排序必须是 0 到 9999 之间的整数'
    return
  }

  saving.value = true
  formError.value = ''
  try {
    const payload = {
      code,
      name,
      description: form.value.description.trim(),
      icon: form.value.icon.trim(),
      color,
      keywords: splitList(form.value.keywords).join(','),
      taskTypes: splitList(form.value.taskTypes).join(','),
      sortOrder: form.value.sortOrder,
      enabled: form.value.enabled,
      appCode: form.value.appCode,
      moduleType: form.value.moduleType,
    }
    if (editing.value && form.value.id !== null) {
      await updateTaskModule(form.value.id, form.value.version, payload)
    } else {
      await createTaskModule(payload)
    }
    formOpen.value = false
    feedbackError.value = false
    feedback.value = editing.value ? `模块「${name}」已更新` : `模块「${name}」已创建`
    await load()
  } catch (error) {
    formError.value = getErrorMessage(error, editing.value ? '模块更新失败，请稍后重试' : '模块创建失败，请稍后重试')
  } finally {
    saving.value = false
  }
}

async function remove(item: TaskModule): Promise<void> {
  if (busyId.value !== null) return
  if (!window.confirm(`确定删除模块「${item.name}」吗？模块下仍有任务时无法删除。`)) return

  busyId.value = item.id
  feedback.value = ''
  feedbackError.value = false
  try {
    await deleteTaskModule(item.id, item.version)
    feedback.value = `模块「${item.name}」已删除`
    await load()
  } catch (error) {
    feedbackError.value = true
    feedback.value = getErrorMessage(error, '模块删除失败，请稍后重试')
  } finally {
    busyId.value = null
  }
}

function viewTasks(item: TaskModule): void {
  void router.push({ path: '/admin/tasks', query: { moduleId: String(item.id) } })
}

onMounted(() => {
  void loadOptions()
  void load()
})
</script>

<template>
  <div class="admin-page module-management-page">
    <div class="page-h">
      <div>
        <h2>模块管理</h2>
        <span>维护业务模块与自动归属规则，任务会按模块规则分批归属</span>
      </div>
      <button type="button" class="btn-new" :disabled="busyId !== null" @click="openCreate">+ 新建模块</button>
    </div>

    <div class="inline-empty module-note">
      任务会按「任务类型 / 关键词命中 + 负载最少」自动分批归属到模块；在任务中手动指定模块时以手动为准。
    </div>

    <div
      v-if="feedback"
      class="feedback-banner"
      :class="{ 'feedback-error': feedbackError }"
      :role="feedbackError ? 'alert' : 'status'"
    >
      {{ feedback }}
    </div>

    <section class="card filter-card" aria-label="模块筛选">
      <div class="filter-search">
        <input
          v-model="q"
          type="search"
          placeholder="搜索模块名称、code 或说明"
          aria-label="搜索模块"
          @keyup.enter="search"
        >
      </div>
      <button type="button" class="button button-primary" :disabled="loading" @click="search">搜索</button>
      <button type="button" class="button button-secondary" :disabled="loading" @click="reset">重置</button>
      <span class="filter-note">共 {{ modules.length }} 个模块</span>
    </section>

    <div v-if="loading" class="card state-block" role="status">
      <span class="loading-spinner" aria-hidden="true"></span>
      <p>正在加载模块…</p>
    </div>
    <div v-else-if="loadError" class="card state-block state-error" role="alert">
      <h3>模块列表暂时无法加载</h3>
      <p>{{ loadError }}</p>
      <button type="button" class="button button-primary" @click="load">重新加载</button>
    </div>
    <div v-else-if="modules.length === 0" class="card state-block">
      <h3>没有找到模块</h3>
      <p>{{ q ? '请调整搜索条件后重试。' : '还没有模块，新建模块后即可按规则自动归属任务。' }}</p>
      <button v-if="!q" type="button" class="button button-primary" @click="openCreate">新建模块</button>
    </div>
    <div v-else class="module-grid">
      <article
        v-for="item in modules"
        :key="item.id"
        class="module-card"
        :class="{ 'is-disabled': !item.enabled }"
        :style="moduleCardStyle(item)"
      >
        <div class="module-card-h">
          <span class="module-icon" :style="moduleIconStyle(item)" aria-hidden="true">{{ item.icon || '▣' }}</span>
          <div class="module-title">
            <b>{{ item.name }}</b>
            <code class="role-code">{{ item.code }}</code>
          </div>
          <span class="status-badge" :class="item.enabled ? 'user-active' : 'user-disabled'">
            {{ item.enabled ? '启用' : '停用' }}
          </span>
        </div>

        <p class="module-desc">{{ item.description || '未填写说明' }}</p>

        <dl class="module-meta">
          <div>
            <dt>匹配关键词</dt>
            <dd>
              <template v-if="splitList(item.keywords).length">
                <span v-for="keyword in splitList(item.keywords)" :key="keyword" class="tag-chip">{{ keyword }}</span>
              </template>
              <span v-else class="cell-sub">未设置</span>
            </dd>
          </div>
          <div>
            <dt>匹配任务类型</dt>
            <dd>
              <template v-if="splitList(item.taskTypes).length">
                <span v-for="type in splitList(item.taskTypes)" :key="type" class="tag-chip tag-chip-code">{{ type }}</span>
              </template>
              <span v-else class="cell-sub">未设置</span>
            </dd>
          </div>
        </dl>

        <div class="module-stats">
          <span>应用 <b>{{ item.appCode }}</b></span>
          <span>任务 <b>{{ item.taskCount }}</b> 个</span>
          <span>启用 <b>{{ item.enabledTaskCount }}</b> 个</span>
          <span>排序 <b>{{ item.sortOrder }}</b></span>
          <span class="module-updated">更新于 {{ formatDateTime(item.updatedAt) }}</span>
        </div>

        <div class="module-actions">
          <button type="button" class="text-button" :disabled="busyId !== null" @click="openEdit(item)">编辑</button>
          <button type="button" class="text-button" @click="viewTasks(item)">查看任务</button>
          <button
            type="button"
            class="text-button action-danger"
            :disabled="busyId !== null"
            @click="remove(item)"
          >
            {{ busyId === item.id ? '删除中…' : '删除' }}
          </button>
        </div>
      </article>
    </div>

    <div v-if="formOpen" class="modal-layer" @click.self="closeForm">
      <section class="dialog module-dialog" role="dialog" aria-modal="true" :aria-label="editing ? '编辑模块' : '新建模块'">
        <div class="dialog-h">
          <div>
            <h3>{{ editing ? '编辑模块' : '新建模块' }}</h3>
            <p>{{ editing ? 'code 创建后不可修改，可调整名称、规则与排序。' : 'code 用于标识模块，创建后不可修改。' }}</p>
          </div>
          <button type="button" class="icon-button" aria-label="关闭" :disabled="saving" @click="closeForm">×</button>
        </div>

        <form class="content-form" @submit.prevent="submit">
          <div class="form-row">
            <label class="form-field">
              <span>code <b aria-hidden="true">*</b></span>
              <input
                v-model="form.code"
                type="text"
                maxlength="32"
                required
                autocomplete="off"
                placeholder="例如 content_ops"
                :readonly="editing"
                :disabled="saving"
              >
            </label>
            <label class="form-field">
              <span>名称 <b aria-hidden="true">*</b></span>
              <input v-model="form.name" type="text" maxlength="40" required placeholder="请输入模块名称" :disabled="saving">
            </label>
          </div>

          <div class="form-row">
            <label class="form-field">
              <span>所属应用 <b aria-hidden="true">*</b></span>
              <select v-model="form.appCode" :disabled="saving">
                <option v-for="app in permissionStore.apps" :key="app.appCode" :value="app.appCode">
                  {{ app.name }}（{{ app.appCode }}）
                </option>
                <option v-if="permissionStore.apps.length === 0" value="rp-portal">rp-portal</option>
              </select>
            </label>
            <label class="form-field">
              <span>模块类型</span>
              <select v-model="form.moduleType" :disabled="saving">
                <option value="BUSINESS">业务模块</option>
                <option value="TASK">任务模块</option>
                <option value="EXTENSION">扩展模块</option>
              </select>
            </label>
          </div>

          <label class="form-field">
            <span>说明</span>
            <textarea v-model="form.description" rows="3" maxlength="200" placeholder="简要说明模块职责" :disabled="saving"></textarea>
          </label>

          <div class="form-row">
            <label class="form-field">
              <span>图标</span>
              <input v-model="form.icon" type="text" maxlength="8" placeholder="例如 ▣" :disabled="saving">
            </label>
            <div class="form-field">
              <span>主色</span>
              <div class="color-field">
                <input v-model="form.color" type="text" maxlength="7" placeholder="#4f8ba0" :disabled="saving">
                <input v-model="form.color" type="color" class="color-input" aria-label="选择主色" :disabled="saving">
              </div>
            </div>
          </div>

          <div class="form-row">
            <label class="form-field">
              <span>匹配关键词</span>
              <input v-model="form.keywords" type="text" placeholder="逗号分隔，例如 内容,发布" :disabled="saving">
            </label>
            <label class="form-field">
              <span>排序</span>
              <input v-model.number="form.sortOrder" type="number" step="1" :disabled="saving">
            </label>
          </div>

          <label class="form-field">
            <span>匹配任务类型</span>
            <input v-model="form.taskTypes" type="text" placeholder="逗号分隔，例如 NOOP,DB_HEALTH_CHECK" :disabled="saving">
          </label>
          <div v-if="taskTypeChoices.length" class="model-chips">
            <span class="chips-label">可选任务类型</span>
            <button
              v-for="type in taskTypeChoices"
              :key="type"
              type="button"
              class="model-chip"
              :class="{ on: selectedTaskTypes.includes(type) }"
              :disabled="saving"
              @click="toggleTaskType(type)"
            >
              {{ type }}
            </button>
          </div>

          <label class="form-check">
            <input v-model="form.enabled" type="checkbox" :disabled="saving">
            启用模块（停用后不再参与自动分配）
          </label>

          <p v-if="formError" class="form-error" role="alert">{{ formError }}</p>

          <div class="dialog-actions">
            <button type="button" class="button button-secondary" :disabled="saving" @click="closeForm">取消</button>
            <button type="submit" class="button button-primary" :disabled="saving">
              {{ saving ? '保存中…' : '保存' }}
            </button>
          </div>
        </form>
      </section>
    </div>
  </div>
</template>
