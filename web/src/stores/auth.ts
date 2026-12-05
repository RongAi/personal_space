import { defineStore } from 'pinia'
import { decodeJwtPayload } from '@/utils/oidc'

/**
 * 认证状态 Store（Pinia）。
 *
 * 安全红线（B1 主选，架构卷 §4.2 / §4.6）：
 *  - access_token 仅存内存（Pinia state），页面刷新即丢失；刷新后由网关/认证中心凭
 *    HttpOnly RT Cookie 静默续期（或重新走授权码流程）。
 *  - refresh_token 走 HttpOnly + Secure + SameSite Cookie（认证中心域），脚本不可读，
 *    本 store 不持有也无法持有 RT。
 *  - 禁止把 access_token / id_token / refresh_token 写入 localStorage / sessionStorage /
 *    IndexedDB / 可读 Cookie / URL。
 */
export interface UserInfo {
  sub?: string
  name?: string
  preferred_username?: string
  email?: string
  tid?: string
  sid?: string
  [key: string]: unknown
}

interface AuthState {
  accessToken: string | null
  idToken: string | null
  user: UserInfo | null
  tid: string | null
}

export const useAuthStore = defineStore('auth', {
  state: (): AuthState => ({
    accessToken: null,
    idToken: null,
    user: null,
    tid: null,
  }),
  getters: {
    isAuthenticated: (state): boolean => !!state.accessToken,
  },
  actions: {
    setAccessToken(token: string) {
      // 仅内存持有，绝不落盘
      this.accessToken = token
    },
    setIdToken(token: string) {
      this.idToken = token
      const claims = decodeJwtPayload(token)
      this.user = claims as UserInfo
      this.tid = (claims.tid as string) ?? null
    },
    setUser(user: UserInfo) {
      this.user = user
      if (user.tid) this.tid = user.tid
    },
    clear() {
      this.accessToken = null
      this.idToken = null
      this.user = null
      this.tid = null
    },
  },
})
