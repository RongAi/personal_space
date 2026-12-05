<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useAuthStore } from '@/stores/auth'
import { PKCE_STORAGE_KEYS } from '@/utils/oidc'
import { ssoConfig } from '@/config'
import ErrorState from '@/components/ErrorState.vue'

/**
 * OIDC 授权码回调视图。
 *
 * 流程：
 *  1. 解析 URL 中的 code / state / error；
 *  2. 校验 state 与 sessionStorage 中一致（防 CSRF / Mix-Up）；
 *  3. 取 code_verifier，POST /oauth2/token 以授权码 + PKCE 换取 token；
 *  4. access_token 仅写入内存 Pinia store（不落盘），解析 id_token 得到用户与 tid；
 *  5. 成功后立即清除 sessionStorage 中的一次性 PKCE 临时态，跳转首页；
 *  6. 失败展示统一错误态。
 *
 * 注意：/oauth2/token 走开发代理 / 生产网关（见 vite.config.ts），B1 主选下 RT 由
 * 认证中心通过 Set-Cookie(HttpOnly) 下发，脚本不可读，本组件不处理 RT。
 */
const route = useRoute()
const router = useRouter()
const auth = useAuthStore()

const errorMsg = ref('')
const processing = ref(true)

/** 清除一次性 PKCE 临时态（state/nonce/code_verifier） */
function clearOidcStorage() {
  sessionStorage.removeItem(PKCE_STORAGE_KEYS.codeVerifier)
  sessionStorage.removeItem(PKCE_STORAGE_KEYS.state)
  sessionStorage.removeItem(PKCE_STORAGE_KEYS.nonce)
}

interface TokenResponse {
  access_token?: string
  id_token?: string
  token_type?: string
  expires_in?: number
  error?: string
  error_description?: string
}

onMounted(async () => {
  const code = route.query.code as string | undefined
  const state = route.query.state as string | undefined
  const error = route.query.error as string | undefined
  const errorDesc = route.query.error_description as string | undefined

  try {
    // 1) 认证中心返回错误（如用户拒绝 / access_denied）
    if (error) {
      throw new Error(errorDesc || error)
    }
    if (!code) {
      throw new Error('回调缺少授权码 (code)')
    }

    // 2) state 校验：必须与发起时一致
    const savedState = sessionStorage.getItem(PKCE_STORAGE_KEYS.state)
    if (!savedState || savedState !== state) {
      throw new Error('state 校验失败，请求可能被篡改（CSRF / Mix-Up 风险）')
    }

    // 3) 取 code_verifier
    const codeVerifier = sessionStorage.getItem(PKCE_STORAGE_KEYS.codeVerifier)
    if (!codeVerifier) {
      throw new Error('缺少 code_verifier，请重新发起登录')
    }

    // 4) 授权码换 token（public client，无 client_secret，靠 PKCE 证明持有）
    const resp = await fetch('/oauth2/token', {
      method: 'POST',
      headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
      body: new URLSearchParams({
        grant_type: 'authorization_code',
        code,
        redirect_uri: ssoConfig.redirectUri,
        client_id: ssoConfig.clientId,
        code_verifier: codeVerifier,
      }).toString(),
    })

    const data: TokenResponse = await resp.json().catch(() => ({} as TokenResponse))
    if (!resp.ok || !data.access_token) {
      throw new Error(data.error_description || data.error || '令牌交换失败')
    }

    // 5) AT 仅存内存（Pinia）；绝不写入 localStorage / sessionStorage / 可读 Cookie
    auth.setAccessToken(data.access_token)
    if (data.id_token) {
      auth.setIdToken(data.id_token)
    }

    // 6) 成功后立即清除一次性 PKCE 临时态
    clearOidcStorage()

    const savedRedirect = sessionStorage.getItem('restart.postLoginRedirect')
    sessionStorage.removeItem('restart.postLoginRedirect')
    const candidate = savedRedirect || (route.query.redirect as string) || '/portal'
    const redirect = candidate.startsWith('/') && !candidate.startsWith('//') ? candidate : '/portal'
    await router.replace(redirect)
  } catch (err) {
    clearOidcStorage()
    errorMsg.value = err instanceof Error ? err.message : '登录回调处理失败'
  } finally {
    processing.value = false
  }
})

function backToLogin() {
  void router.replace('/signin')
}
</script>

<template>
  <div class="callback-page">
    <el-card v-if="processing" class="callback-card" shadow="never">
      <el-skeleton :rows="3" animated />
      <p class="hint">正在完成登录，请稍候…</p>
    </el-card>

    <ErrorState
      v-else
      title="登录失败"
      :message="errorMsg || '未知错误'"
      action-text="返回登录"
      @action="backToLogin"
    />
  </div>
</template>

<style scoped>
.callback-page {
  display: flex;
  align-items: center;
  justify-content: center;
  min-height: calc(100vh - 56px);
  padding: 24px;
}

.callback-card {
  width: 100%;
  max-width: 420px;
}

.hint {
  margin: 12px 0 0;
  text-align: center;
  color: #909399;
  font-size: 13px;
}
</style>
