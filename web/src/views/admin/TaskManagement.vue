<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import {
  createTask,
  deleteTask,
  fetchTaskDetail,
  fetchTaskModules,
  fetchTaskOptions,
  fetchTasks,
  rebalanceTasks,
  runTask,
  updateTask,
  type ScheduledTask,
  type TaskLog,
  type TaskModule,
  type TaskOptions,
  type TaskStatus,
} from '@/api/tasks'
import { useRoute } from 'vue-router'
import AdminPagination from './AdminPagination.vue'
import { formatDateTime, getErrorMessage } from './shared'

interface TaskFormState {
  id: number | null
  name: string
  description: string
  cron: string
  taskType: string
  moduleId: number | ''
  status: TaskStatus
  paramsText: string
  version: number
}

const route = useRoute()

const tasks = ref<ScheduledTask[]>([])
const total = ref(0)
const page = ref(1)
const size = 20
const q = ref('')
const status = ref<TaskStatus | ''>('')
const moduleId = ref<number | ''>('')

const modules = ref<TaskModule[]>([])
const options = ref<TaskOptions | null>(null)
const optionsError = ref('')

const loading = ref(true)
const loadError = ref('')
const feedback = ref('')
const feedbackError = ref(false)
const rebalancing = ref(false)

const busyId = ref<number | null>(null)
const busyAction = ref<'run' | 'toggle' | 'delete' | ''>('')

const formOpen = ref(false)
const editingTask = ref<ScheduledTask | null>(null)
const form = ref<TaskFormState>(blankForm())
const saving = ref(false)
const formError = ref('')

const logsOpen = ref(false)
const logsLoading = ref(false)
const logsError = ref('')
const logsTask = ref<ScheduledTask | null>(null)
const logs = ref<TaskLog[]>([])

const enabledOnPage = computed(() => tasks.value.filter((task) => task.status === 'ENABLED').length)
const autoOnPage = computed(() => tasks.value.filter((task) => task.assignMode === 'AUTO').length)
const batchSize = computed(() => options.value?.batchSize ?? 0)
const moduleChoices = computed<{ id: number; name: string }[]>(() => {
  const map = new Map<number, string>()
  for (const item of options.value?.modules ?? []) map.set(item.id, item.name)
  const editing = editingTask.value
  if (editing && editing.assignMode === 'MANUAL' && !map.has(editing.moduleId)) {
    map.set(editing.moduleId, `${editing.moduleName}（已停用）`)
  }
  return Array.from(map, ([id, name]) => ({ id, name }))
})

function blankForm(): TaskFormState {
  return {
    id: null,
    name: '',
    description: '',
    cron: '0 0 3 * * *',
    taskType: '',
    moduleId: '',
    status: 'ENABLED',
    paramsText: '{}',
    version: 0,
  }
}

function applyQueryModule(): void {
  const raw = route.query.moduleId
  const value = Array.isArray(raw) ? raw[0] : raw
  const parsed = Number(value)
  if (value !== undefined && value !== null && value !== '' && Number.isFinite(parsed)) {
    moduleId.value = parsed
  }
}

async function loadTasks(): Promise<void> {
  loading.value = true
  loadError.value = ''
  try {
    const result = await fetchTasks({
      q: q.value,
      status: status.value,
      moduleId: moduleId.value,
      page: page.value,
      size,
    })
    tasks.value = result.items
    total.value = result.total
    page.value = result.page
  } catch (error) {
    tasks.value = []
    total.value = 0
    loadError.value = getErrorMessage(error, '任务列表加载失败，请稍后重试')
  } finally {
    loading.value = false
  }
}

async function loadModules(): Promise<void> {
  try {
    modules.value = await fetchTaskModules()
  } catch {
    modules.value = []
  }
}

async function loadOptions(): Promise<void> {
  optionsError.value = ''
  try {
    options.value = await fetchTaskOptions()
  } catch (error) {
    options.value = null
    optionsError.value = getErrorMessage(error, '任务表单选项加载失败，新建与编辑可能不可用')
  }
}

function search(): void {
  page.value = 1
  feedback.value = ''
  void loadTasks()
}

function reset(): void {
  q.value = ''
  status.value = ''
  moduleId.value = ''
  page.value = 1
  feedback.value = ''
  void loadTasks()
}

function changePage(nextPage: number): void {
  page.value = nextPage
  void loadTasks()
}

function openCreate(): void {
  if (busyId.value !== null || rebalancing.value) return
  editingTask.value = null
  form.value = blankForm()
  form.value.taskType = options.value?.taskTypes[0] ?? ''
  formError.value = ''
  formOpen.value = true
}

function openEdit(task: ScheduledTask): void {
  if (busyId.value !== null || rebalancing.value) return
  editingTask.value = task
  form.value = {
    id: task.id,
    name: task.name,
    description: task.description,
    cron: task.cron,
    taskType: task.taskType,
    moduleId: task.assignMode === 'MANUAL' ? task.moduleId : '',
    status: task.status,
    paramsText: task.params?.trim() ? task.params : '{}',
    version: task.version,
  }
  formError.value = ''
  formOpen.value = true
}

function closeForm(): void {
  if (saving.value) return
  formOpen.value = false
  editingTask.value = null
  formError.value = ''
}

async function submit(): Promise<void> {
  if (saving.value) return
  const name = form.value.name.trim()
  const cron = form.value.cron.trim()
  if (!name) {
    formError.value = '请填写任务名称'
    return
  }
  if (!cron) {
    formError.value = '请填写 cron 表达式'
    return
  }
  if (cron.split(/\s+/).length !== 6) {
    formError.value = 'cron 需为六段：秒 分 时 日 月 周，例如 0 0 3 * * *'
    return
  }
  if (!form.value.taskType) {
    formError.value = '请选择任务类型'
    return
  }
  const paramsText = form.value.paramsText.trim() || '{}'
  try {
    const parsed: unknown = JSON.parse(paramsText)
    if (parsed === null || typeof parsed !== 'object' || Array.isArray(parsed)) {
      formError.value = '参数必须是 JSON 对象，例如 {}'
      return
    }
  } catch {
    formError.value = '参数必须是合法的 JSON，例如 {}'
    return
  }

  const editing = editingTask.value
  saving.value = true
  formError.value = ''
  try {
    const payload = {
      name,
      description: form.value.description.trim(),
      cron,
      taskType: form.value.taskType,
      params: paramsText,
      moduleId: form.value.moduleId === '' ? null : form.value.moduleId,
      status: form.value.status,
      version: editing ? form.value.version : undefined,
    }
    if (editing) {
      await updateTask(editing.id, payload)
    } else {
      await createTask(payload)
    }
    formOpen.value = false
    editingTask.value = null
    feedbackError.value = false
    feedback.value = editing ? `任务「${name}」已更新，列表已刷新` : `任务「${name}」已创建，列表已刷新`
    await loadTasks()
    await loadModules()
  } catch (error) {
    formError.value = getErrorMessage(error, editing ? '任务更新失败，请稍后重试' : '任务创建失败，请稍后重试')
  } finally {
    saving.value = false
  }
}

async function toggleStatus(task: ScheduledTask): Promise<void> {
  if (busyId.value !== null) return
  const nextStatus: TaskStatus = task.status === 'ENABLED' ? 'DISABLED' : 'ENABLED'
  const actionLabel = nextStatus === 'ENABLED' ? '启用' : '停用'
  if (!window.confirm(`确定${actionLabel}任务「${task.name}」吗？`)) return

  busyId.value = task.id
  busyAction.value = 'toggle'
  feedback.value = ''
  feedbackError.value = false
  try {
    await updateTask(task.id, {
      name: task.name,
      description: task.description,
      cron: task.cron,
      taskType: task.taskType,
      params: task.params?.trim() ? task.params : '{}',
      moduleId: task.assignMode === 'MANUAL' ? task.moduleId : null,
      status: nextStatus,
      version: task.version,
    })
    feedback.value = `任务「${task.name}」已${actionLabel}`
    await loadTasks()
  } catch (error) {
    feedbackError.value = true
    feedback.value = getErrorMessage(error, `任务${actionLabel}失败，请稍后重试`)
  } finally {
    busyId.value = null
    busyAction.value = ''
  }
}

async function runNow(task: ScheduledTask): Promise<void> {
  if (busyId.value !== null) return
  if (!window.confirm(`确定立即执行任务「${task.name}」吗？将立即写入一次执行日志。`)) return

  busyId.value = task.id
  busyAction.value = 'run'
  feedback.value = ''
  feedbackError.value = false
  try {
    const result = await runTask(task.id)
    feedback.value = `任务「${task.name}」执行结果：${result.status} · ${result.message || '无返回消息'}`
    feedbackError.value = result.status !== 'SUCCESS'
    await loadTasks()
    if (logsOpen.value && logsTask.value?.id === task.id) {
      await loadLogs(task)
    }
  } catch (error) {
    feedbackError.value = true
    feedback.value = getErrorMessage(error, '任务执行失败，请稍后重试')
  } finally {
    busyId.value = null
    busyAction.value = ''
  }
}

async function remove(task: ScheduledTask): Promise<void> {
  if (busyId.value !== null) return
  if (!window.confirm(`确定删除任务「${task.name}」吗？删除后调度将停止且无法恢复。`)) return

  busyId.value = task.id
  busyAction.value = 'delete'
  feedback.value = ''
  feedbackError.value = false
  try {
    await deleteTask(task.id, task.version)
    if (tasks.value.length === 1 && page.value > 1) page.value -= 1
    feedback.value = `任务「${task.name}」已删除，列表已刷新`
    await loadTasks()
    await loadModules()
  } catch (error) {
    feedbackError.value = true
    feedback.value = getErrorMessage(error, '任务删除失败，请稍后重试')
  } finally {
    busyId.value = null
    busyAction.value = ''
  }
}

async function rebalance(): Promise<void> {
  if (rebalancing.value || busyId.value !== null) return
  rebalancing.value = true
  feedback.value = ''
  feedbackError.value = false
  try {
    const result = await rebalanceTasks()
    feedback.value = `共 ${result.total} 个自动任务，迁移 ${result.moved} 个`
    await loadTasks()
    await loadModules()
  } catch (error) {
    feedbackError.value = true
    feedback.value = getErrorMessage(error, '重新分批失败，请稍后重试')
  } finally {
    rebalancing.value = false
  }
}

async function loadLogs(task: ScheduledTask): Promise<void> {
  logsLoading.value = true
  logsError.value = ''
  try {
    const detail = await fetchTaskDetail(task.id)
    logs.value = detail.logs
  } catch (error) {
    logs.value = []
    logsError.value = getErrorMessage(error, '执行日志加载失败，请稍后重试')
  } finally {
    logsLoading.value = false
  }
}

function openLogs(task: ScheduledTask): void {
  logsTask.value = task
  logs.value = []
  logsError.value = ''
  logsOpen.value = true
  void loadLogs(task)
}

function closeLogs(): void {
  logsOpen.value = false
  logsTask.value = null
  logs.value = []
  logsError.value = ''
}

function assignModeLabel(mode: string): string {
  return mode === 'AUTO' ? 'AUTO' : 'MANUAL'
}

function lastStatusLabel(value?: string | null): string {
  if (!value) return '—'
  const labels: Record<string, string> = { SUCCESS: '成功', FAILED: '失败', ERROR: '失败' }
  return labels[value] || value
}

function lastStatusClass(value?: string | null): string {
  if (!value) return 'status-draft'
  if (value === 'SUCCESS') return 'user-active'
  if (value === 'FAILED' || value === 'ERROR') return 'status-rejected'
  return 'status-archived'
}

function triggerTypeLabel(value: string): string {
  const labels: Record<string, string> = { SCHEDULE: '定时触发', MANUAL: '手动执行' }
  return labels[value] || value
}

onMounted(() => {
  applyQueryModule()
  void loadOptions()
  void loadModules()
  void loadTasks()
})
</script>

<template>
  <div class="admin-page task-management-page">
    <div class="page-h">
      <div>
        <h2>定时任务</h2>
        <span>管理任务调度、归属模块与执行日志，重新分批会按规则重置自动归属</span>
      </div>
      <div class="page-actions">
        <button type="button" class="button button-secondary" :disabled="rebalancing || busyId !== null" @click="rebalance">
          {{ rebalancing ? '分批中…' : '重新分批' }}
        </button>
        <button type="button" class="btn-new" :disabled="busyId !== null" @click="openCreate">+ 新建任务</button>
      </div>
    </div>

    <div class="task-stat-grid" aria-label="任务统计">
      <article class="stat-card tone-accent">
        <div class="k">任务总数</div>
        <div class="v">{{ total }}<small>个</small></div>
        <div class="d">第 {{ page }} 页 · 每页 {{ size }} 条</div>
      </article>
      <article class="stat-card tone-green">
        <div class="k">启用（当前页）</div>
        <div class="v">{{ enabledOnPage }}<small>个</small></div>
        <div class="d">当前页共 {{ tasks.length }} 个任务</div>
      </article>
      <article class="stat-card tone-blue">
        <div class="k">自动分批（当前页）</div>
        <div class="v">{{ autoOnPage }}<small>个</small></div>
        <div class="d">{{ batchSize > 0 ? `每批最多 ${batchSize} 个任务` : '按模块负载自动归属' }}</div>
      </article>
    </div>

    <div
      v-if="feedback"
      class="feedback-banner"
      :class="{ 'feedback-error': feedbackError }"
      :role="feedbackError ? 'alert' : 'status'"
    >
      {{ feedback }}
    </div>
    <div v-if="optionsError" class="feedback-banner feedback-error" role="alert">{{ optionsError }}</div>

    <section class="card filter-card" aria-label="任务筛选">
      <div class="filter-search">
        <input
          v-model="q"
          type="search"
          placeholder="搜索任务名称或说明"
          aria-label="搜索任务"
          @keyup.enter="search"
        >
      </div>
      <select v-model="status" aria-label="按状态筛选">
        <option value="">全部状态</option>
        <option value="ENABLED">启用</option>
        <option value="DISABLED">停用</option>
      </select>
      <select v-model="moduleId" aria-label="按模块筛选">
        <option value="">全部模块</option>
        <option v-for="item in modules" :key="item.id" :value="item.id">
          {{ item.name }}{{ item.enabled ? '' : '（停用）' }}
        </option>
      </select>
      <button type="button" class="button button-primary" :disabled="loading" @click="search">搜索</button>
      <button type="button" class="button button-secondary" :disabled="loading" @click="reset">重置</button>
      <span class="filter-note">cron 为六段：秒 分 时 日 月 周</span>
    </section>

    <section class="card table-card">
      <div v-if="loading" class="state-block" role="status">
        <span class="loading-spinner" aria-hidden="true"></span>
        <p>正在加载定时任务…</p>
      </div>
      <div v-else-if="loadError" class="state-block state-error" role="alert">
        <h3>定时任务暂时无法加载</h3>
        <p>{{ loadError }}</p>
        <button type="button" class="button button-primary" @click="loadTasks">重新加载</button>
      </div>
      <div v-else-if="tasks.length === 0" class="state-block">
        <h3>没有找到定时任务</h3>
        <p>{{ q || status || moduleId !== '' ? '请调整筛选条件后重试。' : '还没有任何任务，可新建一个任务开始调度。' }}</p>
        <button v-if="!q && !status && moduleId === ''" type="button" class="button button-primary" @click="openCreate">
          新建任务
        </button>
      </div>
      <template v-else>
        <div class="table-scroll">
          <table class="data-table task-table">
            <thead>
              <tr>
                <th>任务名称</th>
                <th>归属模块</th>
                <th>cron</th>
                <th>类型</th>
                <th>状态</th>
                <th>最近执行</th>
                <th>下次执行</th>
                <th>操作</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="task in tasks" :key="task.id">
                <td class="cell-title">
                  <span class="cell-strong">{{ task.name }}</span>
                  <small>{{ task.description || '未填写说明' }}</small>
                </td>
                <td class="cell-title">
                  <span class="cell-strong">{{ task.moduleName || '未归属' }}</span>
                  <small class="task-module-meta">
                    <code class="role-code">{{ task.moduleCode || '—' }}</code>
                    <span class="assign-chip" :class="task.assignMode === 'AUTO' ? 'assign-auto' : 'assign-manual'">
                      {{ assignModeLabel(task.assignMode) }}
                    </span>
                    <span>批次 {{ task.batchNo }}</span>
                  </small>
                </td>
                <td><code class="role-code">{{ task.cron }}</code></td>
                <td><code class="role-code">{{ task.taskType }}</code></td>
                <td>
                  <span class="status-badge" :class="task.status === 'ENABLED' ? 'user-active' : 'user-disabled'">
                    {{ task.status === 'ENABLED' ? '启用' : '停用' }}
                  </span>
                </td>
                <td class="task-run-cell">
                  <template v-if="task.lastRunAt">
                    <span class="cell-sub">{{ formatDateTime(task.lastRunAt) }}</span>
                    <span class="status-badge" :class="lastStatusClass(task.lastStatus)">
                      {{ lastStatusLabel(task.lastStatus) }}
                    </span>
                    <span class="task-message" :title="task.lastMessage || ''">{{ task.lastMessage || '—' }}</span>
                  </template>
                  <span v-else class="cell-sub">尚未执行</span>
                </td>
                <td>{{ formatDateTime(task.nextRunAt || undefined) }}</td>
                <td>
                  <div class="row-actions task-actions">
                    <button type="button" class="text-button" :disabled="busyId !== null" @click="openEdit(task)">编辑</button>
                    <button
                      type="button"
                      class="text-button action-publish"
                      :disabled="busyId !== null"
                      @click="runNow(task)"
                    >
                      {{ busyId === task.id && busyAction === 'run' ? '执行中…' : '立即执行' }}
                    </button>
                    <button
                      type="button"
                      class="text-button"
                      :disabled="busyId !== null"
                      @click="toggleStatus(task)"
                    >
                      {{ busyId === task.id && busyAction === 'toggle' ? '处理中…' : (task.status === 'ENABLED' ? '停用' : '启用') }}
                    </button>
                    <button type="button" class="text-button" :disabled="busyId !== null" @click="openLogs(task)">查看日志</button>
                    <button
                      type="button"
                      class="text-button action-danger"
                      :disabled="busyId !== null"
                      @click="remove(task)"
                    >
                      {{ busyId === task.id && busyAction === 'delete' ? '删除中…' : '删除' }}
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
      <section class="dialog task-dialog" role="dialog" aria-modal="true" :aria-label="editingTask ? '编辑任务' : '新建任务'">
        <div class="dialog-h">
          <div>
            <h3>{{ editingTask ? '编辑任务' : '新建任务' }}</h3>
            <p>
              {{ editingTask
                ? '归属模块留空表示自动分配；改为自动分配会重新计算模块与批次。'
                : '不指定归属模块时，按任务类型 / 关键词命中 + 负载最少自动分批。' }}
            </p>
          </div>
          <button type="button" class="icon-button" aria-label="关闭" :disabled="saving" @click="closeForm">×</button>
        </div>

        <form class="content-form" @submit.prevent="submit">
          <label class="form-field">
            <span>任务名称 <b aria-hidden="true">*</b></span>
            <input v-model="form.name" type="text" maxlength="60" required placeholder="请输入任务名称" :disabled="saving">
          </label>

          <label class="form-field">
            <span>任务说明</span>
            <input v-model="form.description" type="text" maxlength="300" placeholder="简要说明任务用途" :disabled="saving">
          </label>

          <label class="form-field">
            <span>cron 表达式 <b aria-hidden="true">*</b></span>
            <input v-model="form.cron" type="text" required placeholder="秒 分 时 日 月 周，例如 0 0 3 * * *" :disabled="saving">
          </label>
          <p class="form-hint">六段格式：秒 分 时 日 月 周；示例 0 0 3 * * * 表示每天 03:00:00 执行，*/5 * * * * * 表示每 5 秒执行。</p>

          <div class="form-row">
            <label class="form-field">
              <span>任务类型 <b aria-hidden="true">*</b></span>
              <select v-model="form.taskType" required :disabled="saving || !options">
                <option v-if="!options || options.taskTypes.length === 0" value="">暂无可选类型</option>
                <option v-for="type in options?.taskTypes ?? []" :key="type" :value="type">{{ type }}</option>
              </select>
            </label>
            <label class="form-field">
              <span>状态</span>
              <select v-model="form.status" :disabled="saving">
                <option value="ENABLED">启用</option>
                <option value="DISABLED">停用</option>
              </select>
            </label>
          </div>

          <label class="form-field">
            <span>归属模块</span>
            <select v-model="form.moduleId" :disabled="saving">
              <option value="">自动分配（按规则分批）</option>
              <option v-for="item in moduleChoices" :key="item.id" :value="item.id">{{ item.name }}</option>
            </select>
          </label>
          <p v-if="editingTask" class="form-hint">
            当前归属：{{ editingTask.moduleName }} · 批次 {{ editingTask.batchNo }} · {{ assignModeLabel(editingTask.assignMode) }}；
            改为「自动分配」后保存会重新计算归属与批次。
          </p>
          <p v-else class="form-hint">已在模块管理页配置的任务类型 / 关键词会参与自动分配，最终归属取负载最少的模块。</p>

          <label class="form-field">
            <span>参数（JSON）</span>
            <textarea v-model="form.paramsText" rows="5" placeholder='例如：{"limit": 50}' :disabled="saving"></textarea>
          </label>
          <p class="form-hint">保存前会校验 JSON 格式，并按输入的原始字符串提交。</p>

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

    <div v-if="logsOpen" class="modal-layer" @click.self="closeLogs">
      <section class="dialog task-log-dialog" role="dialog" aria-modal="true" aria-label="任务执行日志">
        <div class="dialog-h">
          <div>
            <h3>执行日志</h3>
            <p>{{ logsTask?.name }} · 最近 20 条</p>
          </div>
          <button type="button" class="icon-button" aria-label="关闭" @click="closeLogs">×</button>
        </div>

        <div class="task-log-body">
          <div v-if="logsLoading" class="state-block" role="status">
            <span class="loading-spinner" aria-hidden="true"></span>
            <p>正在加载执行日志…</p>
          </div>
          <div v-else-if="logsError" class="state-block state-error" role="alert">
            <h3>日志暂时无法加载</h3>
            <p>{{ logsError }}</p>
            <button type="button" class="button button-primary" @click="logsTask && loadLogs(logsTask)">重新加载</button>
          </div>
          <div v-else-if="logs.length === 0" class="state-block">
            <h3>暂无执行日志</h3>
            <p>任务执行后可在此查看触发方式、结果与消息。</p>
          </div>
          <div v-else class="table-scroll">
            <table class="data-table task-log-table">
              <thead>
                <tr>
                  <th>触发方式</th>
                  <th>结果</th>
                  <th>开始时间</th>
                  <th>结束时间</th>
                  <th>消息</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="log in logs" :key="log.id">
                  <td>{{ triggerTypeLabel(log.triggerType) }}</td>
                  <td>
                    <span class="status-badge" :class="lastStatusClass(log.status)">{{ lastStatusLabel(log.status) }}</span>
                  </td>
                  <td>{{ formatDateTime(log.startedAt) }}</td>
                  <td>{{ formatDateTime(log.finishedAt) }}</td>
                  <td class="task-log-message">{{ log.message || '—' }}</td>
                </tr>
              </tbody>
            </table>
          </div>

          <div class="dialog-actions">
            <button type="button" class="button button-secondary" @click="closeLogs">关闭</button>
          </div>
        </div>
      </section>
    </div>
  </div>
</template>
