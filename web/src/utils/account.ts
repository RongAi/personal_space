import { ssoConfig } from '@/config'
import { useAuthStore } from '@/stores/auth'

export function changeAccountPassword(): void {
  window.location.assign(`${ssoConfig.issuer}/account/password`)
}

export function logoutAccount(): void {
  const auth = useAuthStore()
  const hint = auth.idToken ? `&id_token_hint=${encodeURIComponent(auth.idToken)}` : ''
  auth.clear()
  window.location.assign(
    `${ssoConfig.issuer}/connect/logout?post_logout_redirect_uri=${encodeURIComponent(`${ssoConfig.issuer}/`)}${hint}`,
  )
}
