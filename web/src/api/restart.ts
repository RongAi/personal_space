import http from './http'

/** 重启计划状态文档（结构由服务端与前端共同约定，避免过度建模）。 */
export type RestartState = Record<string, unknown>

export interface RestartScoring {
  target: Record<string, number>
  base: Record<string, number>
}

export interface RestartStateResponse {
  subject: string
  username: string
  updatedAt: string
  state: RestartState
  scoring: RestartScoring
}

/** 读取当前登录用户的计划状态与六维配置。 */
export async function fetchRestartState(): Promise<RestartStateResponse> {
  const { data } = await http.get<RestartStateResponse>('/restart/state')
  return data
}

/** 整体保存计划状态（服务端按 subject 覆盖式 upsert）。 */
export async function saveRestartState(state: RestartState): Promise<RestartStateResponse> {
  const { data } = await http.put<RestartStateResponse>('/restart/state', state)
  return data
}

/** 清空当前用户数据并返回默认状态。 */
export async function resetRestartState(): Promise<RestartStateResponse> {
  const { data } = await http.post<RestartStateResponse>('/restart/reset')
  return data
}
