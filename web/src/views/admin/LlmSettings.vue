<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import {
  createLlmChannel,
  deleteLlmChannel,
  fetchLlmChannelModels,
  fetchLlmChannels,
  fetchLlmProviders,
  fetchLlmRequests,
  fetchLlmUsage,
  testLlmChannel,
  updateLlmChannel,
  type LlmChannel,
  type LlmChannelInput,
  type LlmProvider,
  type LlmRequestLog,
  type LlmUsageSummary,
} from '@/api/llm'
import AdminPagination from './AdminPagination.vue'
import { formatDateTime, getErrorMessage } from './shared'

interface ChannelFormState {
  id: number | null
  providerCode: string
  name: string
  baseUrl: string
  apiKey: string
  modelsText: string
  defaultModel: string
  timeoutMs: number
  maxRetries: number
  enabled: boolean
  isDefault: boolean
}

const providers = ref<LlmProvider[]>([])
const providersError = ref('')
const channels = ref<LlmChannel[]>([])
const channelsLoading = ref(true)
const channelsError = ref('')

const usage = ref<LlmUsageSummary | null>(null)
const usageLoading = ref(true)
const usageError = ref('')
const range = defaultRange()
const usageFrom = ref(range.from)
const usageTo = ref(range.to)
const usageChannel = ref<number | ''>('')

const requests = ref<LlmRequestLog[]>([])
const requestsLoading = ref(true)
const requestsError = ref('')
const requestPage = ref(1)
const requestSize = 10
const requestTotal = ref(0)
const requestChannel = ref<number | ''>('')
const requestStatus = ref('')

const feedback = ref('')
const feedbackError = ref(false)
const busyId = ref<number | null>(null)
const testingId = ref<number | null>(null)

const formOpen = ref(false)
const form = ref<ChannelFormState>(blankForm())
const saving = ref(false)
const formError = ref('')

const requestStatusMeta: Record<string, { label: string; cls: string }> = {
  SUCCESS: { label: '成功', cls: 'user-active' },
  ERROR: { label: '失败', cls: 'status-rejected' },
  CLIENT_ABORTED: { label: '已中断', cls: 'status-archived' },
}

const selectedProvider = computed<LlmProvider | null>(() => {
  return providers.value.find((provider) => provider.code === form.value.providerCode) ?? null
})

/** 模型文本按空白、逗号、分号、顿号拆分并去重。 */
const parsedModels = computed<string[]>(() => {
  const seen = new Set<string>()
  const result: string[] = []
  for (const raw of form.value.modelsText.split(/[\s,;，、]+/)) {
    const code = raw.trim()
    if (code && !seen.has(code)) {
      seen.add(code)
      result.push(code)
    }
  }
  return result
})

const usageCards = computed(() => {
  const data = usage.value
  if (!data) return []
  const rate = data.totalCalls === 0 ? 0 : Math.round((data.successCalls / data.totalCalls) * 100)
  return [
    {
      label: '总调用',
      value: formatNumber(data.totalCalls),
      unit: '次',
      detail: `成功 ${formatNumber(data.successCalls)} · 失败 ${formatNumber(data.failedCalls)}`,
      tone: 'accent',
    },
    {
      label: '成功率',
      value: String(rate),
      unit: '%',
      detail: '按 SUCCESS 状态统计',
      tone: 'green',
    },
    {
      label: '输入 Tokens',
      value: formatNumber(data.promptTokens),
      unit: '',
      detail: '上游返回的 prompt_tokens',
      tone: 'blue',
    },
    {
      label: '输出 Tokens',
      value: formatNumber(data.completionTokens),
      unit: '',
      detail: '上游返回的 completion_tokens',
      tone: 'purple',
    },
    {
      label: '平均延迟',
      value: formatNumber(data.avgLatencyMs),
      unit: 'ms',
      detail: '全部调用平均耗时',
      tone: 'gold',
    },
    {
      label: 'P95 延迟',
      value: formatNumber(data.p95LatencyMs),
      unit: 'ms',
      detail: '95% 调用低于该耗时',
      tone: 'dawn',
    },
  ]
})

function pad(value: number): string {
  return String(value).padStart(2, '0')
}

function formatDateInput(date: Date): string {
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}`
}

function defaultRange(): { from: string; to: string } {
  const end = new Date()
  const start = new Date(end.getTime() - 6 * 24 * 60 * 60 * 1000)
  return { from: formatDateInput(start), to: formatDateInput(end) }
}

function formatNumber(value: number): string {
  return value.toLocaleString('zh-CN')
}

function blankForm(): ChannelFormState {
  return {
    id: null,
    providerCode: '',
    name: '',
    baseUrl: '',
    apiKey: '',
    modelsText: '',
    defaultModel: '',
    timeoutMs: 60000,
    maxRetries: 1,
    enabled: true,
    isDefault: false,
  }
}

function applyProviderDefaults(provider: LlmProvider): void {
  form.value.baseUrl = provider.defaultBaseUrl
  form.value.modelsText = provider.presetModels.map((model) => model.code).join('\n')
  form.value.defaultModel = provider.presetModels[0]?.code ?? ''
}

watch(parsedModels, (models) => {
  if (!models.includes(form.value.defaultModel)) {
    form.value.defaultModel = models[0] ?? ''
  }
})

watch(
  () => form.value.isDefault,
  (isDefault) => {
    if (isDefault) form.value.enabled = true
  },
)

watch(
  () => form.value.enabled,
  (enabled) => {
    if (!enabled) form.value.isDefault = false
  },
)

async function loadProviders(): Promise<void> {
  providersError.value = ''
  try {
    providers.value = await fetchLlmProviders()
  } catch (error) {
    providers.value = []
    providersError.value = getErrorMessage(error, '厂商预设加载失败，请稍后重试')
  }
}

async function loadChannels(): Promise<void> {
  channelsLoading.value = true
  channelsError.value = ''
  try {
    channels.value = await fetchLlmChannels()
  } catch (error) {
    channels.value = []
    channelsError.value = getErrorMessage(error, '渠道列表加载失败，请稍后重试')
  } finally {
    channelsLoading.value = false
  }
}

async function loadUsage(): Promise<void> {
  usageLoading.value = true
  usageError.value = ''
  try {
    usage.value = await fetchLlmUsage({
      from: usageFrom.value || undefined,
      to: usageTo.value || undefined,
      channelId: usageChannel.value === '' ? undefined : usageChannel.value,
    })
  } catch (error) {
    usage.value = null
    usageError.value = getErrorMessage(error, '用量统计加载失败，请稍后重试')
  } finally {
    usageLoading.value = false
  }
}

async function loadRequests(): Promise<void> {
  requestsLoading.value = true
  requestsError.value = ''
  try {
    const page = await fetchLlmRequests({
      page: requestPage.value,
      size: requestSize,
      channelId: requestChannel.value === '' ? undefined : requestChannel.value,
      status: requestStatus.value || undefined,
    })
    requests.value = page.items
    requestTotal.value = page.total
    requestPage.value = page.page
  } catch (error) {
    requests.value = []
    requestTotal.value = 0
    requestsError.value = getErrorMessage(error, '调用明细加载失败，请稍后重试')
  } finally {
    requestsLoading.value = false
  }
}

function openCreate(): void {
  form.value = blankForm()
  const first = providers.value[0]
  if (first) {
    form.value.providerCode = first.code
    applyProviderDefaults(first)
  }
  formError.value = ''
  formOpen.value = true
}

function openEdit(channel: LlmChannel): void {
  form.value = {
    id: channel.id,
    providerCode: channel.providerCode,
    name: channel.name,
    baseUrl: channel.baseUrl,
    apiKey: '',
    modelsText: channel.models.map((model) => model.code).join('\n'),
    defaultModel: channel.defaultModel,
    timeoutMs: channel.timeoutMs,
    maxRetries: channel.maxRetries,
    enabled: channel.enabled,
    isDefault: channel.isDefault,
  }
  formError.value = ''
  formOpen.value = true
}

function closeForm(): void {
  if (saving.value) return
  formOpen.value = false
  formError.value = ''
}

function onProviderChange(): void {
  if (selectedProvider.value) {
    applyProviderDefaults(selectedProvider.value)
  }
}

function togglePreset(code: string): void {
  const models = parsedModels.value.slice()
  const index = models.indexOf(code)
  if (index >= 0) {
    models.splice(index, 1)
  } else {
    models.push(code)
  }
  form.value.modelsText = models.join('\n')
  if (!models.includes(form.value.defaultModel)) {
    form.value.defaultModel = models[0] ?? ''
  }
}

async function submit(): Promise<void> {
  const models = parsedModels.value
  if (!selectedProvider.value) {
    formError.value = '请选择厂商'
    return
  }
  if (form.value.name.trim().length > 64) {
    formError.value = '渠道名称长度必须在 1 到 64 字符之间'
    return
  }
  if (!form.value.baseUrl.trim()) {
    formError.value = '请填写接入地址'
    return
  }
  if (form.value.id === null && !form.value.apiKey.trim()) {
    formError.value = '首次接入必须填写 API Key'
    return
  }
  if (models.length === 0) {
    formError.value = '请至少填写一个模型'
    return
  }
  if (models.length > 50) {
    formError.value = '模型数量不能超过 50 个'
    return
  }
  if (!models.includes(form.value.defaultModel)) {
    formError.value = '默认模型必须包含在模型列表中'
    return
  }
  if (!Number.isFinite(form.value.timeoutMs) || form.value.timeoutMs < 1000 || form.value.timeoutMs > 300000) {
    formError.value = '超时时间必须在 1000 到 300000 毫秒之间'
    return
  }
  if (!Number.isInteger(form.value.maxRetries) || form.value.maxRetries < 0 || form.value.maxRetries > 3) {
    formError.value = '重试次数必须是 0 到 3 之间的整数'
    return
  }
  if (form.value.isDefault && !form.value.enabled) {
    formError.value = '默认渠道必须处于启用状态'
    return
  }

  const editing = form.value.id !== null
  const input: LlmChannelInput = {
    providerCode: form.value.providerCode,
    name: form.value.name.trim(),
    baseUrl: form.value.baseUrl.trim(),
    defaultModel: form.value.defaultModel,
    models,
    timeoutMs: form.value.timeoutMs,
    maxRetries: form.value.maxRetries,
    enabled: form.value.enabled,
    isDefault: form.value.isDefault,
  }
  if (form.value.apiKey.trim()) {
    input.apiKey = form.value.apiKey.trim()
  }

  saving.value = true
  formError.value = ''
  try {
    if (editing && form.value.id !== null) {
      await updateLlmChannel(form.value.id, input)
    } else {
      await createLlmChannel(input)
    }
    formOpen.value = false
    feedbackError.value = false
    feedback.value = editing ? '渠道配置已更新，修改已生效' : '渠道已创建，建议立即测试连通性'
    await loadChannels()
  } catch (error) {
    formError.value = getErrorMessage(error, '保存渠道失败，请稍后重试')
  } finally {
    saving.value = false
  }
}

async function testChannel(channel: LlmChannel): Promise<void> {
  testingId.value = channel.id
  feedback.value = ''
  feedbackError.value = false
  try {
    const result = await testLlmChannel(channel.id)
    feedbackError.value = !result.ok
    feedback.value = result.ok
      ? `「${channel.name}」连通正常，耗时 ${result.latencyMs} ms`
      : `「${channel.name}」连通失败：${result.message || result.code || '上游不可用'}`
    await loadChannels()
  } catch (error) {
    feedbackError.value = true
    feedback.value = getErrorMessage(error, '连通性测试失败，请稍后重试')
  } finally {
    testingId.value = null
  }
}

async function refreshModels(channel: LlmChannel): Promise<void> {
  busyId.value = channel.id
  feedback.value = ''
  feedbackError.value = false
  try {
    const models = await fetchLlmChannelModels(channel.id, true)
    feedback.value = `「${channel.name}」模型已同步，共 ${models.length} 个`
    await loadChannels()
  } catch (error) {
    feedbackError.value = true
    feedback.value = getErrorMessage(error, '模型同步失败，请稍后重试')
  } finally {
    busyId.value = null
  }
}

async function toggleEnabled(channel: LlmChannel): Promise<void> {
  busyId.value = channel.id
  feedback.value = ''
  feedbackError.value = false
  try {
    const input: LlmChannelInput = { enabled: !channel.enabled }
    // 停用默认渠道时同步取消默认，避免服务端「默认必须启用」校验失败
    if (channel.enabled && channel.isDefault) {
      input.isDefault = false
    }
    await updateLlmChannel(channel.id, input)
    feedback.value = channel.enabled ? `「${channel.name}」已停用` : `「${channel.name}」已启用`
    await loadChannels()
  } catch (error) {
    feedbackError.value = true
    feedback.value = getErrorMessage(error, '更新渠道状态失败，请稍后重试')
  } finally {
    busyId.value = null
  }
}

async function removeChannel(channel: LlmChannel): Promise<void> {
  if (!window.confirm(`确定删除渠道「${channel.name}」吗？存在历史调用记录时服务端会改为停用保留。`)) {
    return
  }
  busyId.value = channel.id
  feedback.value = ''
  feedbackError.value = false
  try {
    await deleteLlmChannel(channel.id)
    feedback.value = '渠道已删除；若存在历史调用记录则已转为停用保留'
    if (requestChannel.value === channel.id) {
      requestChannel.value = ''
    }
    if (usageChannel.value === channel.id) {
      usageChannel.value = ''
    }
    await loadChannels()
    await loadRequests()
  } catch (error) {
    feedbackError.value = true
    feedback.value = getErrorMessage(error, '删除渠道失败，请稍后重试')
  } finally {
    busyId.value = null
  }
}

function searchUsage(): void {
  void loadUsage()
}

function resetUsage(): void {
  const next = defaultRange()
  usageFrom.value = next.from
  usageTo.value = next.to
  usageChannel.value = ''
  void loadUsage()
}

function searchRequests(): void {
  requestPage.value = 1
  void loadRequests()
}

function resetRequests(): void {
  requestChannel.value = ''
  requestStatus.value = ''
  requestPage.value = 1
  void loadRequests()
}

function changeRequestPage(next: number): void {
  requestPage.value = next
  void loadRequests()
}

function channelName(id: number): string {
  return channels.value.find((channel) => channel.id === id)?.name ?? `#${id}`
}

function requestStatusLabel(status: string): string {
  return requestStatusMeta[status]?.label ?? status
}

function requestStatusClass(status: string): string {
  return requestStatusMeta[status]?.cls ?? ''
}

onMounted(() => {
  void loadProviders()
  void loadChannels()
  void loadUsage()
  void loadRequests()
})
</script>

<template>
  <div class="admin-page llm-settings-page">
    <div class="page-h">
      <div>
        <h2>大模型</h2>
        <span>统一管理厂商渠道、API Key、模型目录与调用用量（仅管理员可见）</span>
      </div>
      <button type="button" class="btn-new" :disabled="providers.length === 0" @click="openCreate">+ 新建渠道</button>
    </div>

    <div v-if="feedback" class="feedback-banner" :class="{ 'feedback-error': feedbackError }" role="status">
      {{ feedback }}
    </div>
    <div v-if="providersError" class="feedback-banner feedback-error" role="alert">{{ providersError }}</div>

    <section class="card filter-card" aria-label="用量筛选">
      <label class="llm-inline-field">
        开始
        <input v-model="usageFrom" class="llm-date-input" type="date" aria-label="用量开始日期">
      </label>
      <label class="llm-inline-field">
        结束
        <input v-model="usageTo" class="llm-date-input" type="date" aria-label="用量结束日期">
      </label>
      <select v-model="usageChannel" class="llm-channel-select" aria-label="按渠道筛选用量">
        <option value="">全部渠道</option>
        <option v-for="channel in channels" :key="channel.id" :value="channel.id">{{ channel.name }}</option>
      </select>
      <button type="button" class="button button-primary" :disabled="usageLoading" @click="searchUsage">查询</button>
      <button type="button" class="button button-secondary" :disabled="usageLoading" @click="resetUsage">重置</button>
      <span class="filter-note">默认统计最近 7 天</span>
    </section>

    <div v-if="usageError" class="feedback-banner feedback-error" role="alert">{{ usageError }}</div>
    <div v-else-if="usageLoading" class="inline-empty">正在加载用量统计…</div>
    <div v-else class="stat-grid" aria-label="调用用量">
      <article v-for="card in usageCards" :key="card.label" class="stat-card" :class="`tone-${card.tone}`">
        <div class="k">{{ card.label }}</div>
        <div class="v">{{ card.value }}<small>{{ card.unit }}</small></div>
        <div class="d">{{ card.detail }}</div>
      </article>
    </div>

    <section class="card table-card llm-channel-card" aria-label="渠道配置">
      <div class="card-h">渠道配置<span class="tag">密钥仅以掩码展示</span></div>
      <div v-if="channelsLoading" class="state-block" role="status">
        <span class="loading-spinner" aria-hidden="true"></span>
        <p>正在加载渠道…</p>
      </div>
      <div v-else-if="channelsError" class="state-block state-error" role="alert">
        <h3>渠道列表暂时无法加载</h3>
        <p>{{ channelsError }}</p>
        <button type="button" class="button button-primary" @click="loadChannels">重新加载</button>
      </div>
      <div v-else-if="channels.length === 0" class="state-block">
        <h3>还没有接入任何大模型</h3>
        <p>选择厂商并填写 API Key 即可创建第一个渠道。</p>
        <button type="button" class="button button-primary" :disabled="providers.length === 0" @click="openCreate">
          新建渠道
        </button>
      </div>
      <template v-else>
        <div class="table-scroll">
          <table class="data-table llm-channel-table">
            <thead>
              <tr>
                <th>渠道</th>
                <th>接入地址</th>
                <th>API Key</th>
                <th>默认模型</th>
                <th>模型数</th>
                <th>状态</th>
                <th>最近测试</th>
                <th>操作</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="channel in channels" :key="channel.id">
                <td class="cell-title">
                  <span class="cell-strong">{{ channel.name }}</span>
                  <small>#{{ channel.id }} · {{ channel.providerLabel }}（{{ channel.providerCode }}）· v{{ channel.version }}</small>
                </td>
                <td class="llm-url" :title="channel.baseUrl">{{ channel.baseUrl }}</td>
                <td>
                  <code class="role-code">{{ channel.apiKeyMasked || '—' }}</code>
                  <small v-if="channel.apiKeyUpdatedAt" class="cell-sub">更新于 {{ formatDateTime(channel.apiKeyUpdatedAt) }}</small>
                </td>
                <td><code class="role-code">{{ channel.defaultModel || '—' }}</code></td>
                <td>{{ channel.models.length }} 个</td>
                <td>
                  <span class="status-badge" :class="channel.enabled ? 'user-active' : 'user-disabled'">
                    {{ channel.enabled ? '启用' : '停用' }}
                  </span>
                  <span v-if="channel.isDefault" class="status-badge status-pending llm-default-badge">默认</span>
                </td>
                <td>
                  <template v-if="channel.lastTest">
                    <span class="status-badge" :class="channel.lastTest.ok ? 'user-active' : 'status-rejected'">
                      {{ channel.lastTest.ok ? '正常' : '失败' }}
                    </span>
                    <small class="cell-sub">{{ channel.lastTest.latencyMs }} ms · {{ formatDateTime(channel.lastTest.checkedAt) }}</small>
                  </template>
                  <span v-else class="cell-sub">未测试</span>
                </td>
                <td>
                  <div class="row-actions llm-actions">
                    <button
                      type="button"
                      class="text-button"
                      :disabled="testingId === channel.id"
                      @click="testChannel(channel)"
                    >
                      {{ testingId === channel.id ? '测试中…' : '测试' }}
                    </button>
                    <button type="button" class="text-button" @click="openEdit(channel)">编辑</button>
                    <button
                      type="button"
                      class="text-button"
                      :disabled="busyId === channel.id"
                      @click="refreshModels(channel)"
                    >
                      同步模型
                    </button>
                    <button
                      type="button"
                      class="text-button"
                      :disabled="busyId === channel.id"
                      @click="toggleEnabled(channel)"
                    >
                      {{ channel.enabled ? '停用' : '启用' }}
                    </button>
                    <button
                      type="button"
                      class="text-button action-danger"
                      :disabled="busyId === channel.id"
                      @click="removeChannel(channel)"
                    >
                      删除
                    </button>
                  </div>
                </td>
              </tr>
            </tbody>
          </table>
        </div>
      </template>
    </section>

    <section class="card table-card llm-request-card" aria-label="调用明细">
      <div class="card-h">调用明细<span class="tag">不保存对话原文</span></div>
      <div class="llm-request-filter">
        <select v-model="requestChannel" aria-label="按渠道筛选调用明细">
          <option value="">全部渠道</option>
          <option v-for="channel in channels" :key="channel.id" :value="channel.id">{{ channel.name }}</option>
        </select>
        <select v-model="requestStatus" aria-label="按状态筛选调用明细">
          <option value="">全部状态</option>
          <option value="SUCCESS">成功</option>
          <option value="ERROR">失败</option>
          <option value="CLIENT_ABORTED">已中断</option>
        </select>
        <button type="button" class="button button-primary" :disabled="requestsLoading" @click="searchRequests">查询</button>
        <button type="button" class="button button-secondary" :disabled="requestsLoading" @click="resetRequests">重置</button>
      </div>

      <div v-if="requestsLoading" class="state-block" role="status">
        <span class="loading-spinner" aria-hidden="true"></span>
        <p>正在加载调用明细…</p>
      </div>
      <div v-else-if="requestsError" class="state-block state-error" role="alert">
        <h3>调用明细暂时无法加载</h3>
        <p>{{ requestsError }}</p>
        <button type="button" class="button button-primary" @click="loadRequests">重新加载</button>
      </div>
      <div v-else-if="requests.length === 0" class="state-block">
        <h3>暂无调用记录</h3>
        <p>完成一次对话调用后，用量与明细会显示在这里。</p>
      </div>
      <template v-else>
        <div class="table-scroll">
          <table class="data-table llm-request-table">
            <thead>
              <tr>
                <th>时间</th>
                <th>渠道</th>
                <th>模型</th>
                <th>方式</th>
                <th>状态</th>
                <th>HTTP</th>
                <th>耗时</th>
                <th>Tokens</th>
                <th>用户</th>
                <th>错误码</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="item in requests" :key="item.id">
                <td :title="item.createdAt">{{ formatDateTime(item.createdAt) }}</td>
                <td>{{ channelName(item.channelId) }}</td>
                <td><code class="role-code">{{ item.model }}</code></td>
                <td>{{ item.stream ? '流式' : '普通' }}</td>
                <td>
                  <span class="status-badge" :class="requestStatusClass(item.status)">
                    {{ requestStatusLabel(item.status) }}
                  </span>
                </td>
                <td>{{ item.httpStatus ?? '—' }}</td>
                <td>{{ item.latencyMs }} ms</td>
                <td>
                  <span :title="`输入 ${item.promptTokens ?? 0} / 输出 ${item.completionTokens ?? 0}`">
                    {{ item.totalTokens ?? 0 }}
                  </span>
                </td>
                <td>{{ item.username || item.subject }}</td>
                <td><code v-if="item.errorCode" class="role-code">{{ item.errorCode }}</code><span v-else>—</span></td>
              </tr>
            </tbody>
          </table>
        </div>
        <AdminPagination
          :page="requestPage"
          :size="requestSize"
          :total="requestTotal"
          :disabled="requestsLoading"
          @change="changeRequestPage"
        />
      </template>
    </section>

    <div v-if="formOpen" class="modal-layer" @click.self="closeForm">
      <section class="dialog llm-dialog" role="dialog" aria-modal="true" :aria-label="form.id === null ? '新建大模型渠道' : '编辑大模型渠道'">
        <div class="dialog-h">
          <div>
            <h3>{{ form.id === null ? '新建渠道' : '编辑渠道' }}</h3>
            <p>按厂商预设填写 API Key 即可接入；保存后密钥仅以掩码展示。</p>
          </div>
          <button type="button" class="icon-button" aria-label="关闭" :disabled="saving" @click="closeForm">×</button>
        </div>

        <form class="content-form" @submit.prevent="submit">
          <label class="form-field">
            <span>厂商 <b aria-hidden="true">*</b></span>
            <select v-model="form.providerCode" :disabled="saving" @change="onProviderChange">
              <option v-for="provider in providers" :key="provider.code" :value="provider.code">
                {{ provider.label }}（{{ provider.code }}）
              </option>
            </select>
          </label>

          <p v-if="selectedProvider" class="form-hint">
            默认地址：{{ selectedProvider.defaultBaseUrl || '需手动填写' }} ·
            能力：{{ selectedProvider.capabilities.join(' / ') || '通用对话' }}
            <span v-if="selectedProvider.requiresPrivateNetwork" class="form-warn">
              该厂商通常部署在私有网络，请确认服务端允许访问该地址。
            </span>
          </p>

          <label class="form-field">
            <span>渠道名称</span>
            <input v-model="form.name" type="text" maxlength="64" placeholder="留空自动使用厂商名称" :disabled="saving">
          </label>

          <label class="form-field">
            <span>接入地址 <b aria-hidden="true">*</b></span>
            <input
              v-model="form.baseUrl"
              type="url"
              maxlength="512"
              :placeholder="selectedProvider?.defaultBaseUrl || '例如：https://api.example.com/v1'"
              :disabled="saving"
            >
          </label>

          <label class="form-field">
            <span>API Key <b v-if="form.id === null" aria-hidden="true">*</b></span>
            <input
              v-model="form.apiKey"
              type="password"
              autocomplete="new-password"
              maxlength="512"
              :placeholder="form.id === null ? '请输入 API Key' : '留空表示不修改当前 Key'"
              :disabled="saving"
            >
          </label>

          <label class="form-field">
            <span>模型列表 <b aria-hidden="true">*</b></span>
            <textarea
              v-model="form.modelsText"
              rows="5"
              placeholder="每行一个模型，或用逗号 / 空格分隔，最多 50 个"
              :disabled="saving"
            ></textarea>
          </label>

          <div v-if="selectedProvider && selectedProvider.presetModels.length" class="model-chips">
            <span class="chips-label">预设模型</span>
            <button
              v-for="preset in selectedProvider.presetModels"
              :key="preset.code"
              type="button"
              class="model-chip"
              :class="{ on: parsedModels.includes(preset.code) }"
              :disabled="saving"
              @click="togglePreset(preset.code)"
            >
              {{ preset.code }}
            </button>
          </div>

          <div class="form-row">
            <label class="form-field">
              <span>默认模型 <b aria-hidden="true">*</b></span>
              <select v-model="form.defaultModel" :disabled="saving || parsedModels.length === 0">
                <option v-if="parsedModels.length === 0" value="">请先填写模型</option>
                <option v-for="code in parsedModels" :key="code" :value="code">{{ code }}</option>
              </select>
            </label>
            <label class="form-field">
              <span>超时时间（毫秒）</span>
              <input v-model.number="form.timeoutMs" type="number" min="1000" max="300000" step="1000" :disabled="saving">
            </label>
          </div>

          <div class="form-row">
            <label class="form-field">
              <span>失败重试次数</span>
              <input v-model.number="form.maxRetries" type="number" min="0" max="3" step="1" :disabled="saving">
            </label>
            <div class="form-toggles">
              <label class="llm-check"><input v-model="form.enabled" type="checkbox" :disabled="saving"> 启用渠道</label>
              <label class="llm-check"><input v-model="form.isDefault" type="checkbox" :disabled="saving"> 设为默认渠道</label>
              <span class="form-hint">默认渠道必须启用；停用时会自动取消默认。</span>
            </div>
          </div>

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

<style scoped>
.llm-inline-field {
  display: inline-flex;
  flex-shrink: 0;
  align-items: center;
  gap: 6px;
  color: var(--ink-light);
  font-size: 12px;
}

.llm-date-input {
  width: 148px;
}

.llm-channel-card {
  margin-bottom: 18px;
}

.llm-channel-card .card-h,
.llm-request-card .card-h {
  padding-bottom: 12px;
}

.llm-channel-table {
  min-width: 1120px;
}

.llm-request-table {
  min-width: 1080px;
}

.llm-url {
  max-width: 260px;
  overflow: hidden;
  color: var(--ink-light) !important;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.cell-sub {
  display: block;
  margin-top: 3px;
  color: var(--ink-light);
  font-size: 10.5px;
}

.llm-default-badge {
  margin-left: 6px;
}

.llm-actions {
  flex-wrap: wrap;
  min-width: 250px;
}

.llm-request-filter {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 10px;
  padding: 0 18px 14px;
}

.llm-request-filter select {
  width: 150px;
}

.llm-dialog .form-row {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 14px;
}

.form-hint {
  margin: -4px 0 0;
  color: var(--ink-light);
  font-size: 11.5px;
  font-weight: 400;
  line-height: 1.6;
}

.form-warn {
  display: block;
  margin-top: 2px;
  color: #b45a22;
}

.model-chips {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 7px;
  margin-top: -6px;
}

.chips-label {
  color: var(--ink-light);
  font-size: 11.5px;
}

.model-chip {
  padding: 3px 10px;
  border: 1px solid var(--border);
  border-radius: 999px;
  background: #fff;
  color: var(--ink-light);
  font-size: 11.5px;
  line-height: 1.5;
}

.model-chip.on {
  border-color: rgba(79, 139, 160, .45);
  background: rgba(79, 139, 160, .12);
  color: var(--accent);
}

.form-toggles {
  display: flex;
  flex-direction: column;
  justify-content: center;
  gap: 6px;
}

.llm-check {
  display: inline-flex;
  align-items: center;
  gap: 7px;
  color: var(--ink);
  font-size: 12.5px;
  font-weight: 600;
}

.llm-check input {
  width: auto;
  height: auto;
}

@media (max-width: 720px) {
  .llm-dialog .form-row {
    grid-template-columns: minmax(0, 1fr);
  }
}
</style>
