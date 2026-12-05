import http from './http'

/** 厂商预设模型。 */
export interface LlmPresetModel {
  code: string
  label: string
  capabilities: string[]
}

/** 厂商预设元数据，管理端据此渲染「仅填 API Key」的接入表单。 */
export interface LlmProvider {
  code: string
  label: string
  authStyle: string
  defaultBaseUrl: string
  docsUrl: string
  capabilities: string[]
  presetModels: LlmPresetModel[]
  requiresPrivateNetwork: boolean
}

/** 渠道下的模型目录项（管理端）。 */
export interface LlmChannelModel {
  code: string
  label: string
  capabilities: string[]
  enabled: boolean
}

/** 渠道最近一次连通性测试结果。 */
export interface LlmLastTest {
  ok: boolean
  latencyMs: number
  checkedAt: string
}

/** 渠道脱敏视图，绝不包含密钥明文。 */
export interface LlmChannel {
  id: number
  providerCode: string
  providerLabel: string
  name: string
  baseUrl: string
  apiKeyMasked: string
  apiKeyUpdatedAt: string | null
  defaultModel: string
  models: LlmChannelModel[]
  timeoutMs: number
  maxRetries: number
  enabled: boolean
  isDefault: boolean
  version: number
  lastTest: LlmLastTest | null
}

/** 创建/更新渠道的请求体；更新时 apiKey 省略或为空表示保留原 Key。 */
export interface LlmChannelInput {
  providerCode?: string
  name?: string
  baseUrl?: string
  apiKey?: string
  defaultModel?: string
  models?: string[]
  timeoutMs?: number
  maxRetries?: number
  isDefault?: boolean
  enabled?: boolean
  extra?: Record<string, unknown> | null
}

/** 连通性测试结果（测试动作成功返回 200，由 ok 表示上游是否可用）。 */
export interface LlmTestResult {
  ok: boolean
  latencyMs: number
  upstreamStatus: number | null
  code: string | null
  message: string | null
}

/** 按日用量。 */
export interface LlmDayUsage {
  date: string
  calls: number
  failures: number
  promptTokens: number
  completionTokens: number
}

/** 用量聚合结果。 */
export interface LlmUsageSummary {
  totalCalls: number
  successCalls: number
  failedCalls: number
  promptTokens: number
  completionTokens: number
  avgLatencyMs: number
  p95LatencyMs: number
  byDay: LlmDayUsage[]
}

/** 调用明细（不含提示词与响应原文）。 */
export interface LlmRequestLog {
  id: number
  requestId: string
  channelId: number
  subject: string
  username: string
  endpoint: string
  model: string
  stream: boolean
  status: string
  httpStatus: number | null
  errorCode: string | null
  promptTokens: number | null
  completionTokens: number | null
  totalTokens: number | null
  latencyMs: number
  attempt: number
  clientIp: string | null
  createdAt: string
}

/** 调用明细分页。 */
export interface LlmRequestLogPage {
  items: LlmRequestLog[]
  total: number
  page: number
  size: number
}

/** 运行时模型目录项。 */
export interface LlmCatalogModel {
  channelId: number
  channelName: string
  providerCode: string
  providerLabel: string
  model: string
  label: string
  capabilities: string[]
  isDefault: boolean
}

/** 读取内置厂商预设。 */
export async function fetchLlmProviders(): Promise<LlmProvider[]> {
  const { data } = await http.get<LlmProvider[]>('/llm/admin/providers')
  return data
}

/** 读取全部渠道（含已停用）。 */
export async function fetchLlmChannels(): Promise<LlmChannel[]> {
  const { data } = await http.get<LlmChannel[]>('/llm/admin/channels')
  return data
}

/** 新建渠道。 */
export async function createLlmChannel(input: LlmChannelInput): Promise<LlmChannel> {
  const { data } = await http.post<LlmChannel>('/llm/admin/channels', input)
  return data
}

/** 更新渠道；apiKey 留空表示不修改。 */
export async function updateLlmChannel(id: number, input: LlmChannelInput): Promise<LlmChannel> {
  const { data } = await http.put<LlmChannel>(`/llm/admin/channels/${id}`, input)
  return data
}

/** 删除渠道；存在历史调用记录时服务端会改为停用保留。 */
export async function deleteLlmChannel(id: number): Promise<void> {
  await http.delete(`/llm/admin/channels/${id}`)
}

/** 触发一次连通性测试。 */
export async function testLlmChannel(id: number): Promise<LlmTestResult> {
  const { data } = await http.post<LlmTestResult>(`/llm/admin/channels/${id}/test`)
  return data
}

/** 读取渠道模型目录；refresh=true 时先向上游同步。 */
export async function fetchLlmChannelModels(id: number, refresh = false): Promise<LlmChannelModel[]> {
  const { data } = await http.get<LlmChannelModel[]>(`/llm/admin/channels/${id}/models`, {
    params: refresh ? { refresh: true } : undefined,
  })
  return data
}

/** 读取用量聚合；不传日期时服务端默认最近 7 天。 */
export async function fetchLlmUsage(params?: {
  from?: string
  to?: string
  channelId?: number
}): Promise<LlmUsageSummary> {
  const { data } = await http.get<LlmUsageSummary>('/llm/admin/usage', { params })
  return data
}

/** 分页读取调用明细。 */
export async function fetchLlmRequests(params: {
  page?: number
  size?: number
  channelId?: number
  status?: string
}): Promise<LlmRequestLogPage> {
  const { data } = await http.get<LlmRequestLogPage>('/llm/admin/requests', { params })
  return data
}

/** 读取运行时模型目录。 */
export async function fetchLlmCatalog(): Promise<LlmCatalogModel[]> {
  const { data } = await http.get<LlmCatalogModel[]>('/llm/models')
  return data
}
