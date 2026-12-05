<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { useRoute } from 'vue-router'
import { ElMessage } from 'element-plus'
import { ssoConfig } from '@/config'
import {
  computeCodeChallenge,
  generateRandomString,
  PKCE_STORAGE_KEYS,
} from '@/utils/oidc'

/**
 * 登录入口面板（HC-1：认证中心托管登录页）。
 *
 * 严格遵守基线 HC-1 / 架构卷 §4.4：
 *  - 本组件不渲染账号 / 密码表单，不出现 type="password" 输入；
 *  - 密码输入发生在认证中心域，业务 SPA 不接触密码明文。
 *
 * 点击「进入我的重启计划」后：
 *  1. 生成 state / nonce / code_verifier，计算 code_challenge(S256)；
 *  2. code_verifier / state / nonce 一次性写入 sessionStorage，回调校验后立即清除；
 *  3. 顶级导航跳转到认证中心 /oauth2/authorize（携带 PKCE 参数）。
 *
 * 安全红线：access_token 绝不落 localStorage（见 stores/auth.ts）。
 */
const route = useRoute()
// 认证中心表单登录成功后回到 /signin?continue=1，此时无需再点一次按钮，直接发起 PKCE。
const autoContinue = route.query.continue === '1'
const loading = ref(autoContinue)

onMounted(() => {
  if (autoContinue) void goLogin()
})

async function goLogin() {
  loading.value = true
  try {
    const requested = typeof route.query.redirect === 'string' ? route.query.redirect : '/portal'
    const redirect = requested.startsWith('/') && !requested.startsWith('//') ? requested : '/portal'
    sessionStorage.setItem('restart.postLoginRedirect', redirect)

    const state = generateRandomString(32)
    const nonce = generateRandomString(32)
    const codeVerifier = generateRandomString(64) // 43~128 位
    const codeChallenge = await computeCodeChallenge(codeVerifier)

    // 一次性临时态：仅在「发起授权 → 回调校验」窗口存在，回调成功后立即清除
    sessionStorage.setItem(PKCE_STORAGE_KEYS.codeVerifier, codeVerifier)
    sessionStorage.setItem(PKCE_STORAGE_KEYS.state, state)
    sessionStorage.setItem(PKCE_STORAGE_KEYS.nonce, nonce)

    const params = new URLSearchParams({
      response_type: 'code',
      client_id: ssoConfig.clientId,
      redirect_uri: ssoConfig.redirectUri,
      scope: ssoConfig.scope,
      state,
      nonce,
      code_challenge: codeChallenge,
      code_challenge_method: 'S256',
    })

    const authorizeUrl = `${ssoConfig.issuer}/oauth2/authorize?${params.toString()}`
    // 顶级导航跳转（非 iframe / 非 fetch），确保认证中心 SSO Cookie（SameSite=Lax）可携带
    window.location.assign(authorizeUrl)
  } catch (err) {
    loading.value = false
    // 仅提示，不输出敏感细节
    ElMessage.error('登录初始化失败，请稍后重试')
    // eslint-disable-next-line no-console
    console.error('[oidc] authorize init failed:', err)
  }
}
</script>

<template>
  <div class="entry">
    <div class="sky" aria-hidden="true">
      <span class="star star-1"></span>
      <span class="star star-2"></span>
      <span class="star star-3"></span>
      <span class="sun"></span>
      <svg class="ridge ridge-back" viewBox="0 0 1440 340" preserveAspectRatio="none">
        <path d="M0,250 L140,196 L250,236 L390,150 L520,214 L660,128 L790,206 L940,150 L1080,226 L1210,168 L1330,224 L1440,190 L1440,340 L0,340 Z" />
      </svg>
      <svg class="ridge ridge-front" viewBox="0 0 1440 300" preserveAspectRatio="none">
        <path d="M0,246 L120,214 L260,252 L400,188 L540,244 L700,196 L840,250 L1000,206 L1140,254 L1290,214 L1440,248 L1440,300 L0,300 Z" />
      </svg>
    </div>

    <main class="panel">
      <div class="brand">
        <span class="brand-mark">R</span>
        <span class="brand-text">REBOOT / 2026</span>
      </div>

      <p class="eyebrow">PERSONAL REBOOT SYSTEM</p>
      <h1>重启，<br />从今天这一格开始。</h1>
      <p class="lead">
        低谷不是终点，而是重新校准的起点。把宏大的目标拆成每天 2 分钟就能完成的一小步，
        用看得见的进度，把自己一点点接回来。
      </p>

      <button class="cta" type="button" :disabled="loading" @click="goLogin">
        <span>{{ loading ? '正在前往安全登录…' : '进入我的重启计划' }}</span>
        <svg viewBox="0 0 24 24" fill="none" aria-hidden="true">
          <path d="M5 12h13M13 6l6 6-6 6" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round" />
        </svg>
      </button>

      <p class="hint">
        <span class="dot"></span>
        身份认证由统一认证中心托管，业务页面不接触密码明文
      </p>
    </main>

    <p class="foot">© 2026 Personal Space · 人生重启计划</p>
  </div>
</template>

<style scoped>
.entry {
  position: relative;
  min-height: 100vh;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  padding: 48px 24px 72px;
  overflow: hidden;
  color: #eef6fb;
  background:
    radial-gradient(1200px 700px at 78% 8%, #1b3a52 0%, transparent 62%),
    radial-gradient(900px 600px at 12% 92%, #0f2f3c 0%, transparent 58%),
    linear-gradient(160deg, #071726 0%, #0b2437 46%, #123a4b 100%);
}

.sky {
  position: absolute;
  inset: 0;
  pointer-events: none;
}

.star {
  position: absolute;
  width: 3px;
  height: 3px;
  border-radius: 50%;
  background: #e8f6ff;
  opacity: 0.7;
  animation: twinkle 4s ease-in-out infinite;
}
.star-1 { top: 16%; left: 18%; animation-delay: 0s; }
.star-2 { top: 10%; left: 68%; width: 2px; height: 2px; animation-delay: 1.2s; }
.star-3 { top: 24%; left: 84%; width: 2px; height: 2px; animation-delay: 2.4s; }

@keyframes twinkle {
  0%, 100% { opacity: 0.25; transform: scale(0.9); }
  50% { opacity: 0.9; transform: scale(1.15); }
}

.sun {
  position: absolute;
  left: 50%;
  bottom: 22%;
  width: 300px;
  height: 300px;
  transform: translateX(-50%);
  border-radius: 50%;
  background: radial-gradient(circle, rgba(255, 196, 132, 0.55) 0%, rgba(233, 138, 74, 0.22) 42%, rgba(233, 138, 74, 0) 68%);
  filter: blur(6px);
  animation: rise 9s ease-in-out infinite alternate;
}

@keyframes rise {
  from { transform: translate(-50%, 14px); opacity: 0.75; }
  to { transform: translate(-50%, -10px); opacity: 1; }
}

.ridge {
  position: absolute;
  left: 0;
  width: 100%;
  bottom: 0;
}
.ridge-back { fill: rgba(8, 30, 44, 0.72); bottom: 6%; }
.ridge-front { fill: #04121d; }

.panel {
  position: relative;
  z-index: 2;
  width: 100%;
  max-width: 620px;
  padding: 44px 44px 40px;
  border-radius: 26px;
  background: linear-gradient(180deg, rgba(255, 255, 255, 0.09), rgba(255, 255, 255, 0.04));
  border: 1px solid rgba(255, 255, 255, 0.14);
  box-shadow: 0 40px 90px -50px rgba(0, 0, 0, 0.9), inset 0 1px 0 rgba(255, 255, 255, 0.12);
  backdrop-filter: blur(20px) saturate(150%);
  -webkit-backdrop-filter: blur(20px) saturate(150%);
}

.brand {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-bottom: 30px;
}
.brand-mark {
  width: 34px;
  height: 34px;
  border-radius: 10px;
  display: grid;
  place-items: center;
  font-weight: 800;
  color: #062231;
  background: linear-gradient(135deg, #ffd3a8, #e98a4a);
  box-shadow: 0 10px 26px -12px rgba(233, 138, 74, 0.9);
}
.brand-text {
  font-size: 12.5px;
  letter-spacing: 3px;
  color: rgba(226, 242, 250, 0.72);
  font-weight: 600;
}

.eyebrow {
  margin: 0 0 12px;
  font-size: 11.5px;
  letter-spacing: 3px;
  color: #f3b98c;
  font-weight: 600;
}

h1 {
  margin: 0 0 16px;
  font-size: 44px;
  line-height: 1.18;
  letter-spacing: 0.5px;
  font-weight: 800;
  background: linear-gradient(120deg, #ffffff 0%, #d8ecf7 52%, #ffd9b8 100%);
  -webkit-background-clip: text;
  background-clip: text;
  color: transparent;
}

.lead {
  margin: 0 0 30px;
  font-size: 14.5px;
  line-height: 1.85;
  color: rgba(219, 236, 246, 0.76);
}

.cta {
  width: 100%;
  height: 56px;
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 10px;
  border: none;
  border-radius: 14px;
  font-size: 15.5px;
  font-weight: 700;
  letter-spacing: 1px;
  color: #05303f;
  cursor: pointer;
  background: linear-gradient(120deg, #ffd9b3 0%, #f0a465 55%, #e98a4a 100%);
  box-shadow: 0 18px 40px -20px rgba(233, 138, 74, 0.95);
  transition: transform 0.2s ease, box-shadow 0.2s ease, filter 0.2s ease;
}
.cta svg {
  width: 18px;
  height: 18px;
  transition: transform 0.2s ease;
}
.cta:hover:not(:disabled) {
  transform: translateY(-2px);
  filter: brightness(1.03);
  box-shadow: 0 24px 48px -20px rgba(233, 138, 74, 0.95);
}
.cta:hover:not(:disabled) svg { transform: translateX(3px); }
.cta:active:not(:disabled) { transform: translateY(0); }
.cta:disabled { opacity: 0.72; cursor: progress; }

.hint {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 8px;
  margin: 20px 0 0;
  font-size: 12px;
  color: rgba(203, 226, 238, 0.58);
}
.dot {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: #63d3a6;
  box-shadow: 0 0 0 4px rgba(99, 211, 166, 0.14);
}

.foot {
  position: relative;
  z-index: 2;
  margin: 34px 0 0;
  font-size: 11.5px;
  letter-spacing: 1px;
  color: rgba(190, 216, 230, 0.42);
}

@media (max-width: 560px) {
  .panel { padding: 30px 22px 26px; border-radius: 20px; }
  h1 { font-size: 32px; }
  .lead { font-size: 13.5px; }
}

@media (prefers-reduced-motion: reduce) {
  .sun, .star { animation: none; }
  .cta, .cta svg { transition: none; }
}
</style>
