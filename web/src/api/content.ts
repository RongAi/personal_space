import http from './http'

export type ContentType = 'BOOK' | 'JOURNAL' | 'QUOTE' | 'PLAN_TEMPLATE'
export type ContentStatus = 'DRAFT' | 'PENDING' | 'REJECTED' | 'PUBLISHED' | 'ARCHIVED'

export interface ContentItem {
  id: number
  type: ContentType
  title: string
  summary: string
  body: string
  extra: Record<string, unknown>
  ownerSubject: string
  ownerUsername: string
  status: ContentStatus
  rejectReason?: string
  reviewerSubject?: string
  reviewedAt?: string
  publishedAt?: string
  version: number
  createdAt: string
  updatedAt: string
}

export interface ContentInput {
  type: ContentType
  title: string
  summary: string
  body: string
  extra: Record<string, unknown>
  version?: number
}

export interface Page<T> {
  items: T[]
  total: number
  page: number
  size: number
}

export interface AppAccess {
  appCode: string
  name: string
}

export interface RestartMe {
  subject: string
  username: string
  displayName: string
  roleCode: string
  admin: boolean
  roles: string[]
  permissions: string[]
  apps: AppAccess[]
  permissionVersion: number
}

export interface AdminOverview {
  totalUsers: number
  activeUsers: number
  adminUsers: number
  memberUsers: number
  pendingCount: number
  publishedCount: number
  contentCounts: Record<ContentType, number>
  todayEventCount: number
}

export type AdminUserRole = 'member' | 'tenant_admin'
export type AdminUserStatus = 'active' | 'disabled'

export interface DirectoryUser {
  id: number
  loginId: string
  displayName: string
  status: AdminUserStatus
  roleCode: AdminUserRole
  joinedAt: string
}

export interface AdminUserCreateInput {
  loginId: string
  displayName: string
  roleCode: AdminUserRole
}

export interface AdminUserUpdateInput {
  displayName: string
  roleCode: AdminUserRole
  status: AdminUserStatus
}

export interface AdminUserWithPassword {
  user: DirectoryUser
  password: string
}

export interface ContentEvent {
  id: number
  contentId: number
  eventType: string
  actorSubject: string
  fromStatus?: ContentStatus
  toStatus?: ContentStatus
  note?: string
  createdAt: string
}

export interface ContentQuery {
  type?: ContentType
  status?: ContentStatus
  q?: string
  page?: number
  size?: number
}

export async function fetchRestartMe(): Promise<RestartMe> {
  return (await http.get<RestartMe>('/restart/me')).data
}

export async function fetchPublishedContents(params: ContentQuery = {}): Promise<Page<ContentItem>> {
  return (await http.get<Page<ContentItem>>('/restart/contents', { params })).data
}

export async function fetchMyContents(params: ContentQuery = {}): Promise<Page<ContentItem>> {
  return (await http.get<Page<ContentItem>>('/restart/my/contents', { params })).data
}

export async function fetchMyContent(id: number): Promise<ContentItem> {
  return (await http.get<ContentItem>(`/restart/my/contents/${id}`)).data
}

export async function createMyContent(input: ContentInput): Promise<ContentItem> {
  return (await http.post<ContentItem>('/restart/my/contents', input)).data
}

export async function updateMyContent(id: number, input: ContentInput): Promise<ContentItem> {
  return (await http.put<ContentItem>(`/restart/my/contents/${id}`, input)).data
}

export async function deleteMyContent(id: number, version: number): Promise<void> {
  await http.delete(`/restart/my/contents/${id}`, { params: { version } })
}

export async function submitMyContent(id: number, version: number): Promise<ContentItem> {
  return (await http.post<ContentItem>(`/restart/my/contents/${id}/submit`, { version })).data
}

export async function withdrawMyContent(id: number, version: number): Promise<ContentItem> {
  return (await http.post<ContentItem>(`/restart/my/contents/${id}/withdraw`, { version })).data
}

export async function fetchAdminOverview(): Promise<AdminOverview> {
  return (await http.get<AdminOverview>('/restart/admin/overview')).data
}

export async function fetchAdminUsers(params: ContentQuery = {}): Promise<Page<DirectoryUser>> {
  return (await http.get<Page<DirectoryUser>>('/restart/admin/users', { params })).data
}

export async function createAdminUser(input: AdminUserCreateInput): Promise<AdminUserWithPassword> {
  return (await http.post<AdminUserWithPassword>('/restart/admin/users', input)).data
}

export async function updateAdminUser(id: number, input: AdminUserUpdateInput): Promise<DirectoryUser> {
  return (await http.put<DirectoryUser>(`/restart/admin/users/${id}`, input)).data
}

export async function deleteAdminUser(id: number): Promise<void> {
  await http.delete(`/restart/admin/users/${id}`)
}

export async function resetAdminUserPassword(id: number): Promise<{ password: string }> {
  return (await http.post<{ password: string }>(`/restart/admin/users/${id}/password-reset`)).data
}

export async function fetchAdminContents(params: ContentQuery = {}): Promise<Page<ContentItem>> {
  return (await http.get<Page<ContentItem>>('/restart/admin/contents', { params })).data
}

export async function fetchAdminContent(id: number): Promise<ContentItem> {
  return (await http.get<ContentItem>(`/restart/admin/contents/${id}`)).data
}

export async function createAdminContent(input: ContentInput): Promise<ContentItem> {
  return (await http.post<ContentItem>('/restart/admin/contents', input)).data
}

export async function updateAdminContent(id: number, input: ContentInput): Promise<ContentItem> {
  return (await http.put<ContentItem>(`/restart/admin/contents/${id}`, input)).data
}

export async function deleteAdminContent(id: number, version: number): Promise<void> {
  await http.delete(`/restart/admin/contents/${id}`, { params: { version } })
}

export async function runAdminContentAction(
  id: number,
  action: 'approve' | 'reject' | 'publish' | 'archive',
  version: number,
  reason = '',
): Promise<ContentItem> {
  return (await http.post<ContentItem>(`/restart/admin/contents/${id}/${action}`, { version, reason })).data
}

export async function fetchAdminContentEvents(id: number): Promise<ContentEvent[]> {
  return (await http.get<ContentEvent[]>(`/restart/admin/contents/${id}/events`)).data
}
