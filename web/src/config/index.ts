/**
 * 前端运行时配置。
 * SSO issuer / client_id 从构建期注入的环境变量读取（.env.*），
 * 占位值：issuer = http://localhost:9000，client_id = rp-portal。
 *
 * 安全说明：client_id 是 public client 标识，非密钥，可暴露于前端；
 * 真正的凭据（client_secret）不下发前端，PKCE(S256) 替代共享密钥保护授权码交换。
 */
export interface SsoConfig {
  /** OIDC Provider issuer（B1 同站主选下生产为网关统一域名） */
  issuer: string
  /** OIDC public client 标识 */
  clientId: string
  /** 授权码回调地址（当前 SPA 源下的 /callback 路由） */
  redirectUri: string
  /** 申请的 scope */
  scope: string
}

const env = import.meta.env

export const ssoConfig: SsoConfig = {
  issuer: env.VITE_SSO_ISSUER || 'http://localhost:9000',
  clientId: env.VITE_CLIENT_ID || 'rp-portal',
  // redirect_uri 必须与认证中心客户端注册的白名单精确匹配；本地为 http://localhost:5173/callback
  redirectUri: `${window.location.origin}/callback`,
  scope: 'openid profile',
}
