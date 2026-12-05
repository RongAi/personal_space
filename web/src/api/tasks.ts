import http from './http'

export type TaskStatus = 'ENABLED' | 'DISABLED'
export type AssignMode = 'AUTO' | 'MANUAL'

/** 业务模块（含任务统计）。 */
export interface TaskModule {
  id: number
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
  createdAt: string
  updatedAt: string
  taskCount: number
  enabledTaskCount: number
}

/** 模块创建/编辑入参；keywords 与 taskTypes 为逗号分隔字符串。 */
export interface TaskModuleInput {
  code: string
  name: string
  description: string
  icon: string
  color: string
  keywords: string
  taskTypes: string
  sortOrder: number
  enabled: boolean
  appCode: string
  moduleType: string
}

/** 定时任务及其归属模块的展示视图。 */
export interface ScheduledTask {
  id: number
  name: string
  description: string
  cron: string
  taskType: string
  params: string
  moduleId: number
  moduleCode: string
  moduleName: string
  status: TaskStatus
  assignMode: AssignMode
  batchNo: number
  lastRunAt: string | null
  lastStatus: string | null
  lastMessage: string | null
  nextRunAt: string | null
  version: number
  createdBy: string
  createdAt: string
  updatedAt: string
}

/** 任务执行日志。 */
export interface TaskLog {
  id: number
  taskId: number
  triggerType: string
  status: string
  message: string
  startedAt: string
  finishedAt: string
}

/** 任务详情：任务本体 + 最近 20 条日志。 */
export interface TaskDetail {
  task: ScheduledTask
  logs: TaskLog[]
}

/** 任务分页。 */
export interface TaskPage {
  items: ScheduledTask[]
  total: number
  page: number
  size: number
}

/** 任务表单可选项。 */
export interface TaskOptions {
  taskTypes: string[]
  statuses: string[]
  batchSize: number
  modules: TaskModule[]
}

/** 任务创建/编辑入参；moduleId 为空表示自动分配，version 仅编辑时使用。 */
export interface TaskInput {
  name: string
  description: string
  cron: string
  taskType: string
  params: string
  moduleId: number | null
  status: TaskStatus
  version?: number
}

/** 立即执行结果。 */
export interface TaskRunResult {
  taskId: number
  status: string
  message: string
  startedAt: string
  finishedAt: string
  nextRunAt: string | null
}

/** 重新分批结果。 */
export interface RebalanceResult {
  total: number
  moved: number
}

export interface TaskModuleQuery {
  q?: string
  enabled?: boolean
}

export interface TaskQuery {
  q?: string
  status?: TaskStatus | ''
  moduleId?: number | ''
  page?: number
  size?: number
}

/** 读取模块列表（不分页）。 */
export async function fetchTaskModules(params: TaskModuleQuery = {}): Promise<TaskModule[]> {
  const { data } = await http.get<TaskModule[]>('/restart/admin/modules', {
    params: {
      q: params.q?.trim() || undefined,
      enabled: params.enabled === undefined ? undefined : params.enabled,
    },
  })
  return data
}

/** 新建模块。 */
export async function createTaskModule(input: TaskModuleInput): Promise<TaskModule> {
  const { data } = await http.post<TaskModule>('/restart/admin/modules', input)
  return data
}

/** 更新模块，version 为乐观锁版本号。 */
export async function updateTaskModule(id: number, version: number, input: TaskModuleInput): Promise<TaskModule> {
  const { data } = await http.put<TaskModule>(`/restart/admin/modules/${id}`, input, { params: { version } })
  return data
}

/** 删除模块；模块下仍有任务时服务端返回 409。 */
export async function deleteTaskModule(id: number, version: number): Promise<void> {
  await http.delete(`/restart/admin/modules/${id}`, { params: { version } })
}

/** 分页读取任务。 */
export async function fetchTasks(params: TaskQuery = {}): Promise<TaskPage> {
  const { data } = await http.get<TaskPage>('/restart/admin/tasks', {
    params: {
      q: params.q?.trim() || undefined,
      status: params.status || undefined,
      moduleId: params.moduleId === '' ? undefined : params.moduleId,
      page: params.page,
      size: params.size,
    },
  })
  return data
}

/** 读取任务表单可选项（任务类型、状态、批次大小、启用模块）。 */
export async function fetchTaskOptions(): Promise<TaskOptions> {
  const { data } = await http.get<TaskOptions>('/restart/admin/tasks/options')
  return data
}

/** 读取任务详情与最近 20 条日志。 */
export async function fetchTaskDetail(id: number): Promise<TaskDetail> {
  const { data } = await http.get<TaskDetail>(`/restart/admin/tasks/${id}`)
  return data
}

/** 新建任务。 */
export async function createTask(input: TaskInput): Promise<ScheduledTask> {
  const { data } = await http.post<ScheduledTask>('/restart/admin/tasks', input)
  return data
}

/** 更新任务；version 必填。 */
export async function updateTask(id: number, input: TaskInput): Promise<ScheduledTask> {
  const { data } = await http.put<ScheduledTask>(`/restart/admin/tasks/${id}`, input)
  return data
}

/** 删除任务。 */
export async function deleteTask(id: number, version: number): Promise<void> {
  await http.delete(`/restart/admin/tasks/${id}`, { params: { version } })
}

/** 立即执行一次任务。 */
export async function runTask(id: number): Promise<TaskRunResult> {
  const { data } = await http.post<TaskRunResult>(`/restart/admin/tasks/${id}/run`)
  return data
}

/** 按规则重新分批全部自动归属任务。 */
export async function rebalanceTasks(): Promise<RebalanceResult> {
  const { data } = await http.post<RebalanceResult>('/restart/admin/tasks/rebalance')
  return data
}
