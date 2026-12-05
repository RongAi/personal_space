import http from './http'

export interface AppView {
  appCode: string
  clientId: string
  clientName: string
  description: string
  appType: string
  clientType: string
  requirePkce: boolean
  pkceMethod: string
  grantTypes: string[]
  authMethod: string
  status: string
  redirectUris: string[]
  postLogoutRedirectUris: string[]
  allowedOrigins: string[]
  scopes: string[]
  backchannelLogoutUri: string | null
  version: number
  hasSecret: boolean
  createdAt: string
  updatedAt: string
}

export interface AppPage {
  items: AppView[]
  total: number
  page: number
  size: number
}

export interface AppInput {
  appCode?: string
  clientId?: string
  clientName: string
  description: string
  appType: string
  clientType: string
  requirePkce: boolean
  grantTypes: string[]
  redirectUris: string[]
  postLogoutRedirectUris: string[]
  allowedOrigins: string[]
  scopes: string[]
  backchannelLogoutUri: string
}

export interface CreatedApp {
  app: AppView
  clientSecret: string | null
}

export interface RotatedSecret {
  clientSecret: string
  version: number
}

export interface PermissionView {
  permCode: string
  appCode: string
  moduleCode: string
  action: string
  name: string
  permType: string
  builtin: boolean
  status: string
  sortOrder: number
  createdAt: string
  updatedAt: string
}

export interface PermissionInput {
  appCode: string
  moduleCode: string
  action: string
  name: string
  permType: string
  sortOrder?: number
}

export interface PermissionUpdate {
  name?: string
  permType?: string
  status?: string
  sortOrder?: number
}

export interface ScopeView {
  type: 'APP' | 'MODULE'
  code: string
}

export interface RoleView {
  id: number
  roleCode: string
  name: string
  description: string
  builtin: boolean
  status: string
  version: number
  memberCount: number
  permissionCount: number
  scopes: ScopeView[]
  createdAt: string
  updatedAt: string
}

export interface RoleDetail {
  role: RoleView
  permissions: string[]
}

export interface RoleInput {
  roleCode: string
  name: string
  description: string
  status: string
  permissions: string[]
  scopes: ScopeView[]
}

export interface MemberRoles {
  membershipId: number
  roles: string[]
  permissions: string[]
  version: number
}

export interface AppQuery {
  q?: string
  status?: string
  appType?: string
  page?: number
  size?: number
}

export interface PermissionQuery {
  appCode?: string
  moduleCode?: string
  permType?: string
  status?: string
}

export async function fetchApps(params: AppQuery = {}): Promise<AppPage> {
  return (await http.get<AppPage>('/restart/admin/apps', { params })).data
}

export async function fetchApp(appCode: string): Promise<AppView> {
  return (await http.get<AppView>(`/restart/admin/apps/${encodeURIComponent(appCode)}`)).data
}

export async function createApp(input: AppInput): Promise<CreatedApp> {
  return (await http.post<CreatedApp>('/restart/admin/apps', input)).data
}

export async function updateApp(appCode: string, version: number, input: AppInput): Promise<AppView> {
  return (await http.put<AppView>(`/restart/admin/apps/${encodeURIComponent(appCode)}`, input, {
    params: { version },
  })).data
}

export async function deleteApp(appCode: string, version: number): Promise<void> {
  await http.delete(`/restart/admin/apps/${encodeURIComponent(appCode)}`, { params: { version } })
}

export async function rotateAppSecret(appCode: string): Promise<RotatedSecret> {
  return (await http.post<RotatedSecret>(
    `/restart/admin/apps/${encodeURIComponent(appCode)}/secret/rotate`,
  )).data
}

export async function changeAppStatus(
  appCode: string,
  version: number,
  status: 'active' | 'suspended',
): Promise<AppView> {
  return (await http.put<AppView>(
    `/restart/admin/apps/${encodeURIComponent(appCode)}/status`,
    { status },
    { params: { version } },
  )).data
}

export async function fetchPermissions(params: PermissionQuery = {}): Promise<PermissionView[]> {
  return (await http.get<PermissionView[]>('/restart/admin/permissions', { params })).data
}

export async function createPermission(input: PermissionInput): Promise<PermissionView> {
  return (await http.post<PermissionView>('/restart/admin/permissions', input)).data
}

export async function updatePermission(
  permCode: string,
  input: PermissionUpdate,
): Promise<PermissionView> {
  return (await http.put<PermissionView>(
    `/restart/admin/permissions/${encodeURIComponent(permCode)}`,
    input,
  )).data
}

export async function deletePermission(permCode: string): Promise<void> {
  await http.delete(`/restart/admin/permissions/${encodeURIComponent(permCode)}`)
}

export async function syncPermissions(
  modules: { appCode: string; moduleCode: string; name: string }[] = [],
): Promise<{ created: number; createdCodes: string[]; version: number }> {
  return (await http.post('/restart/admin/permissions/sync', { modules })).data
}

export async function fetchRoles(status = ''): Promise<RoleView[]> {
  return (await http.get<RoleView[]>('/restart/admin/roles', {
    params: status ? { status } : {},
  })).data
}

export async function fetchRole(roleCode: string): Promise<RoleDetail> {
  return (await http.get<RoleDetail>(`/restart/admin/roles/${encodeURIComponent(roleCode)}`)).data
}

export async function createRole(input: RoleInput): Promise<RoleDetail> {
  return (await http.post<RoleDetail>('/restart/admin/roles', input)).data
}

export async function updateRole(
  roleCode: string,
  version: number,
  input: Partial<RoleInput> & { version: number },
): Promise<RoleDetail> {
  return (await http.put<RoleDetail>(
    `/restart/admin/roles/${encodeURIComponent(roleCode)}`,
    { ...input, version },
  )).data
}

export async function deleteRole(roleCode: string, version: number): Promise<void> {
  await http.delete(`/restart/admin/roles/${encodeURIComponent(roleCode)}`, { params: { version } })
}

export async function replaceRolePermissions(
  roleCode: string,
  permissions: string[],
): Promise<string[]> {
  return (await http.put<string[]>(
    `/restart/admin/roles/${encodeURIComponent(roleCode)}/permissions`,
    { permissions },
  )).data
}

export async function fetchMemberRoles(membershipId: number): Promise<MemberRoles> {
  return (await http.get<MemberRoles>(`/restart/admin/members/${membershipId}/roles`)).data
}

export async function replaceMemberRoles(
  membershipId: number,
  roles: string[],
): Promise<MemberRoles> {
  return (await http.put<MemberRoles>(`/restart/admin/members/${membershipId}/roles`, { roles })).data
}
