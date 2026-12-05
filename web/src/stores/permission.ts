import { defineStore } from 'pinia'
import type { AppAccess, RestartMe } from '@/api/content'

interface PermissionState {
  loaded: boolean
  subject: string
  roles: string[]
  permissions: string[]
  apps: AppAccess[]
  version: number
}

/**
 * 前端权限快照（仅用于导航与按钮显隐，不承担安全职责）。
 * 数据来自 /api/restart/me，权限变更后重新拉取即可。
 */
export const usePermissionStore = defineStore('permission', {
  state: (): PermissionState => ({
    loaded: false,
    subject: '',
    roles: [],
    permissions: [],
    apps: [],
    version: 0,
  }),
  getters: {
    isTenantAdmin: (state): boolean => state.permissions.includes('*:*:*'),
    appCodes: (state): string[] => state.apps.map((app) => app.appCode),
  },
  actions: {
    apply(me: RestartMe) {
      this.loaded = true
      this.subject = me.subject
      this.roles = me.roles ?? []
      this.permissions = me.permissions ?? []
      this.apps = me.apps ?? []
      this.version = me.permissionVersion ?? 0
    },
    clear() {
      this.loaded = false
      this.subject = ''
      this.roles = []
      this.permissions = []
      this.apps = []
      this.version = 0
    },
    /** ANY 语义：传入数组时命中任意一个即可；空值视为无需权限。 */
    can(required?: string | string[] | null): boolean {
      if (!required) return true
      const list = Array.isArray(required) ? required : [required]
      if (list.length === 0) return true
      if (this.permissions.includes('*:*:*')) return true
      return list.some((need) => this.permissions.some((granted) => matches(granted, need)))
    },
  },
})

function matches(granted: string, required: string): boolean {
  if (granted === required) return true
  const expected = required.split(':')
  const actual = granted.split(':')
  if (expected.length !== actual.length) return false
  return expected.every((segment, index) => actual[index] === '*' || actual[index] === segment)
}
