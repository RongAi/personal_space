<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import {
  changeAppStatus,
  createApp,
  deleteApp,
  fetchApps,
  rotateAppSecret,
  updateApp,
  type AppInput,
  type AppView,
} from '@/api/rbac'
import { formatDateTime, getErrorMessage } from './shared'

interface AppFormState {
  appCode: string
  clientId: string
  clientName: string
  description: string
  appType: string
  clientType: string
  requirePkce: boolean
  grantTypes: string[]
  redirectUris: string
  postLogoutRedirectUris: string
  allowedOrigins: string
  scopes: string
  backchannelLogoutUri: string
  version: number
}

const apps = ref<AppView[]>([])
const total = ref(0)
const page = ref(1)
const size = 20
const q = ref('')
const statusFilter = ref('')
const loading = ref(true)
const loadError = ref('')
const feedback = ref('')
const feedbackError = ref(false)
const busyCode = ref('')

const formOpen = ref(false)
const editing = ref(false)
const saving = ref(false)
const formError = ref('')
const form = ref<AppFormState>(blankForm())

const secretInfo = ref<{ appCode: string; secret: string } | null>(null)

const pageCount = computed(() => Math.max(Math.ceil(total.value / size), 1))

function blankForm(): AppFormState {
  return {
    appCode: '',
    clientId: '',
    clientName: '',
    description: '',
    appType: 'WEB',
    clientType: 'public',
    requirePkce: true,
    grantTypes: ['authorization_code', 'refresh_token'],
    redirectUris: '',
    postLogoutRedirectUris: '',
    allowedOrigins: '',
    scopes: 'openid, profile',
    backchannelLogoutUri: '',
    version: 0,
  }
}

function splitLines(value: string): string[] {
  return value
    .split(/\r?\n/)
    .map((line) => line.trim())
    .filter((line) => line.length > 0)
}

function splitCsv(value: string): string[] {
  return value
    .split(/[,，\s]+/)
    .map((item) => item.trim())
    .filter((item) => item.length > 0)
}

async function load(): Promise<void> {
  loading.value = true
  loadError.value = ''
  try {
    const result = await fetchApps({ q: q.value, status: statusFilter.value, page: page.value, size })
    apps.value = result.items
    total.value = result.total
  } catch (error) {
    apps.value = []
    total.value = 0
    loadError.value = getErrorMessage(error, '应用列表加载失败，请稍后重试')
  } finally {
    loading.value = false
  }
}

function search(): void {
  page.value = 1
  feedback.value = ''
  void load()
}

function resetFilters(): void {
  q.value = ''
  statusFilter.value = ''
  page.value = 1
  void load()
}

function openCreate(): void {
  editing.value = false
  form.value = blankForm()
  formError.value = ''
  formOpen.value = true
}

function openEdit(item: AppView): void {
  editing.value = true
  form.value = {
    appCode: item.appCode,
    clientId: item.clientId,
    clientName: item.clientName,
    description: item.description,
    appType: item.appType,
    clientType: item.clientType,
    requirePkce: item.requirePkce,
    grantTypes: item.grantTypes.slice(),
    redirectUris: item.redirectUris.join('\n'),
    postLogoutRedirectUris: item.postLogoutRedirectUris.join('\n'),
    allowedOrigins: item.allowedOrigins.join('\n'),
    scopes: item.scopes.join(', '),
    backchannelLogoutUri: item.backchannelLogoutUri || '',
    version: item.version,
  }
  formError.value = ''
  formOpen.value = true
}

function closeForm(): void {
  if (saving.value) return
  formOpen.value = false
  formError.value = ''
}

function toggleGrant(value: string): void {
  const current = form.value.grantTypes.slice()
  const index = current.indexOf(value)
  if (index >= 0) {
    current.splice(index, 1)
  } else {
    current.push(value)
  }
  form.value.grantTypes = current
}

function buildPayload(): AppInput {
  return {
    appCode: form.value.appCode.trim(),
    clientId: form.value.clientId.trim(),
    clientName: form.value.clientName.trim(),
    description: form.value.description.trim(),
    appType: form.value.appType,
    clientType: form.value.clientType,
    requirePkce: form.value.requirePkce,
    grantTypes: form.value.grantTypes,
    redirectUris: splitLines(form.value.redirectUris),
    postLogoutRedirectUris: splitLines(form.value.postLogoutRedirectUris),
    allowedOrigins: splitLines(form.value.allowedOrigins),
    scopes: splitCsv(form.value.scopes),
    backchannelLogoutUri: form.value.backchannelLogoutUri.trim(),
  }
}

async function submit(): Promise<void> {
  if (saving.value) return
  const payload = buildPayload()
  if (!payload.clientName) {
    formError.value = '请填写应用名称'
    return
  }
  if (!editing.value && !payload.clientId && !payload.appCode) {
    formError.value = '请填写应用编码或 clientId'
    return
  }
  if (payload.redirectUris.length === 0) {
    formError.value = '至少配置一条回调地址'
    return
  }
  saving.value = true
  formError.value = ''
  try {
    if (editing.value) {
      await updateApp(form.value.appCode, form.value.version, payload)
      feedbackError.value = false
      feedback.value = `应用「${payload.clientName}」已更新`
    } else {
      const created = await createApp(payload)
      feedbackError.value = false
      feedback.value = `应用「${payload.clientName}」已创建`
      if (created.clientSecret) {
        secretInfo.value = { appCode: created.app.appCode, secret: created.clientSecret }
      }
    }
    formOpen.value = false
    await load()
  } catch (error) {
    formError.value = getErrorMessage(error, editing.value ? '应用更新失败' : '应用创建失败')
  } finally {
    saving.value = false
  }
}

async function remove(item: AppView): Promise<void> {
  if (busyCode.value) return
  if (!window.confirm(`确定删除应用「${item.clientName}」吗？删除前请确认没有模块引用。`)) return
  busyCode.value = item.appCode
  try {
    await deleteApp(item.appCode, item.version)
    feedbackError.value = false
    feedback.value = `应用「${item.clientName}」已删除`
    await load()
  } catch (error) {
    feedbackError.value = true
    feedback.value = getErrorMessage(error, '应用删除失败，请稍后重试')
  } finally {
    busyCode.value = ''
  }
}

async function toggleStatus(item: AppView): Promise<void> {
  if (busyCode.value) return
  const target = item.status === 'active' ? 'suspended' : 'active'
  const action = target === 'suspended' ? '停用' : '启用'
  if (!window.confirm(`确定${action}应用「${item.clientName}」吗？`)) return
  busyCode.value = item.appCode
  try {
    await changeAppStatus(item.appCode, item.version, target)
    feedbackError.value = false
    feedback.value = `应用「${item.clientName}」已${action}`
    await load()
  } catch (error) {
    feedbackError.value = true
    feedback.value = getErrorMessage(error, `${action}失败，请稍后重试`)
  } finally {
    busyCode.value = ''
  }
}

async function rotateSecret(item: AppView): Promise<void> {  if (busyCode.value) return
  if (!window.confirm(`确定轮换「${item.clientName}」的客户端密钥吗？旧密钥将立即失效。`)) return
  busyCode.value = item.appCode
  try {
    const rotated = await rotateAppSecret(item.appCode)
    secretInfo.value = { appCode: item.appCode, secret: rotated.clientSecret }
    feedbackError.value = false
    feedback.value = '客户端密钥已轮换，请立即保存新密钥'
    await load()
  } catch (error) {
    feedbackError.value = true
    feedback.value = getErrorMessage(error, '密钥轮换失败，请稍后重试')
  } finally {
    busyCode.value = ''
  }
}

function copySecret(): void {
  if (!secretInfo.value) return
  void navigator.clipboard?.writeText(secretInfo.value.secret)
}

onMounted(() => {
  void load()
})
</script>

<template>
  <div class="admin-page app-management-page">
    <div class="page-h">
      <div>
        <h2>应用管理</h2>
        <span>管理接入 SSO 的应用、回调白名单、scope 与客户端密钥</span>
      </div>
      <button v-perm="'sso:app:create'" type="button" class="btn-new" @click="openCreate">+ 新建应用</button>
    </div>

    <div
      v-if="feedback"
      class="feedback-banner"
      :class="{ 'feedback-error': feedbackError }"
      :role="feedbackError ? 'alert' : 'status'"
    >
      {{ feedback }}
    </div>

    <section class="card filter-card" aria-label="应用筛选">
      <div class="filter-search">
        <input
          v-model="q"
          type="search"
          placeholder="搜索应用名称、appCode 或 clientId"
          aria-label="搜索应用"
          @keyup.enter="search"
        >
      </div>
      <select v-model="statusFilter" class="button button-secondary" aria-label="状态筛选">
        <option value="">全部状态</option>
        <option value="active">启用</option>
        <option value="suspended">停用</option>
      </select>
      <button type="button" class="button button-primary" :disabled="loading" @click="search">搜索</button>
      <button type="button" class="button button-secondary" :disabled="loading" @click="resetFilters">重置</button>
      <span class="filter-note">共 {{ total }} 个应用</span>
    </section>

    <div v-if="loading" class="card state-block" role="status">
      <span class="loading-spinner" aria-hidden="true"></span>
      <p>正在加载应用…</p>
    </div>
    <div v-else-if="loadError" class="card state-block state-error" role="alert">
      <h3>应用列表暂时无法加载</h3>
      <p>{{ loadError }}</p>
      <button type="button" class="button button-primary" @click="load">重新加载</button>
    </div>
    <div v-else-if="apps.length === 0" class="card state-block">
      <h3>还没有接入应用</h3>
      <p>新建应用后，即可为模块与权限点指定所属应用。</p>
    </div>

    <section v-else class="card">
      <table class="data-table">
        <thead>
          <tr>
            <th>应用</th>
            <th>类型</th>
            <th>回调地址</th>
            <th>Scope</th>
            <th>状态</th>
            <th>更新时间</th>
            <th class="cell-actions">操作</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="item in apps" :key="item.appCode">
            <td>
              <b>{{ item.clientName }}</b>
              <div class="cell-sub">
                <code class="role-code">{{ item.appCode }}</code>
                <span class="cell-sub">clientId {{ item.clientId }}</span>
              </div>
            </td>
            <td>
              <span>{{ item.appType }}</span>
              <div class="cell-sub">{{ item.clientType }}{{ item.requirePkce ? ' · PKCE' : '' }}</div>
            </td>
            <td>
              <div v-for="uri in item.redirectUris" :key="uri" class="cell-sub">{{ uri }}</div>
            </td>
            <td><span v-for="scope in item.scopes" :key="scope" class="tag-chip">{{ scope }}</span></td>
            <td>
              <span class="status-badge" :class="item.status === 'active' ? 'user-active' : 'user-disabled'">
                {{ item.status === 'active' ? '启用' : '停用' }}
              </span>
            </td>
            <td class="cell-sub">{{ formatDateTime(item.updatedAt) }}</td>
            <td class="cell-actions">
              <button v-perm="'sso:app:update'" type="button" class="text-button" @click="openEdit(item)">编辑</button>
              <button
                v-perm="'sso:app:update'"
                type="button"
                class="text-button"
                :disabled="!!busyCode"
                @click="toggleStatus(item)"
              >
                {{ item.status === 'active' ? '停用' : '启用' }}
              </button>
              <button
                v-if="item.clientType === 'confidential'"
                v-perm="'sso:app:rotate-secret'"
                type="button"
                class="text-button"
                :disabled="!!busyCode"
                @click="rotateSecret(item)"
              >
                轮换密钥
              </button>
              <button
                v-perm="'sso:app:delete'"
                type="button"
                class="text-button action-danger"
                :disabled="!!busyCode"
                @click="remove(item)"
              >
                删除
              </button>
            </td>
          </tr>
        </tbody>
      </table>
      <div class="pager">
        <button type="button" class="button button-secondary" :disabled="page <= 1 || loading" @click="page -= 1; load()">
          上一页
        </button>
        <span>{{ page }} / {{ pageCount }}</span>
        <button
          type="button"
          class="button button-secondary"
          :disabled="page >= pageCount || loading"
          @click="page += 1; load()"
        >
          下一页
        </button>
      </div>
    </section>

    <div v-if="formOpen" class="modal-layer" @click.self="closeForm">
      <section class="dialog" role="dialog" aria-modal="true" :aria-label="editing ? '编辑应用' : '新建应用'">
        <div class="dialog-h">
          <div>
            <h3>{{ editing ? '编辑应用' : '新建应用' }}</h3>
            <p>{{ editing ? 'appCode 与 clientId 创建后不可修改。' : '应用编码将作为权限点前缀。' }}</p>
          </div>
          <button type="button" class="icon-button" aria-label="关闭" :disabled="saving" @click="closeForm">×</button>
        </div>

        <form class="content-form" @submit.prevent="submit">
          <div class="form-row">
            <label class="form-field">
              <span>应用编码</span>
              <input v-model="form.appCode" type="text" maxlength="32" placeholder="例如 rp-portal" :readonly="editing" :disabled="saving">
            </label>
            <label class="form-field">
              <span>clientId</span>
              <input v-model="form.clientId" type="text" maxlength="64" placeholder="留空则同应用编码" :readonly="editing" :disabled="saving">
            </label>
          </div>

          <div class="form-row">
            <label class="form-field">
              <span>应用名称 <b aria-hidden="true">*</b></span>
              <input v-model="form.clientName" type="text" maxlength="128" required :disabled="saving">
            </label>
            <label class="form-field">
              <span>应用类型</span>
              <select v-model="form.appType" :disabled="saving">
                <option value="WEB">WEB</option>
                <option value="MINIPROGRAM">MINIPROGRAM</option>
                <option value="MOBILE">MOBILE</option>
                <option value="SERVICE">SERVICE</option>
              </select>
            </label>
          </div>

          <label class="form-field">
            <span>说明</span>
            <input v-model="form.description" type="text" maxlength="200" :disabled="saving">
          </label>

          <div class="form-row">
            <label class="form-field">
              <span>客户端类型</span>
              <select v-model="form.clientType" :disabled="saving || editing">
                <option value="public">public（SPA / PKCE）</option>
                <option value="confidential">confidential（服务端）</option>
              </select>
            </label>
            <label class="form-check">
              <input v-model="form.requirePkce" type="checkbox" :disabled="saving || form.clientType === 'public'">
              <span>强制 PKCE</span>
            </label>
          </div>

          <div class="model-chips">
            <span class="chips-label">授权类型</span>
            <button
              v-for="grant in ['authorization_code', 'refresh_token', 'client_credentials']"
              :key="grant"
              type="button"
              class="model-chip"
              :class="{ on: form.grantTypes.includes(grant) }"
              :disabled="saving || (form.clientType === 'public' && grant === 'client_credentials')"
              @click="toggleGrant(grant)"
            >
              {{ grant }}
            </button>
          </div>

          <label class="form-field">
            <span>回调地址（一行一个，必须精确匹配）<b aria-hidden="true">*</b></span>
            <textarea v-model="form.redirectUris" rows="3" placeholder="https://example.com/callback" :disabled="saving"></textarea>
          </label>

          <label class="form-field">
            <span>登出回调地址（一行一个）</span>
            <textarea v-model="form.postLogoutRedirectUris" rows="2" :disabled="saving"></textarea>
          </label>

          <label class="form-field">
            <span>允许来源 Origin（一行一个）</span>
            <textarea v-model="form.allowedOrigins" rows="2" placeholder="https://example.com" :disabled="saving"></textarea>
          </label>

          <div class="form-row">
            <label class="form-field">
              <span>Scope（逗号分隔）</span>
              <input v-model="form.scopes" type="text" placeholder="openid, profile" :disabled="saving">
            </label>
            <label class="form-field">
              <span>Back-Channel Logout</span>
              <input v-model="form.backchannelLogoutUri" type="text" placeholder="可留空" :disabled="saving">
            </label>
          </div>

          <p v-if="formError" class="form-error" role="alert">{{ formError }}</p>

          <div class="dialog-actions">
            <button type="button" class="button button-secondary" :disabled="saving" @click="closeForm">取消</button>
            <button type="submit" class="button button-primary" :disabled="saving">
              {{ saving ? '保存中…' : '保存' }}
            </button>
          </div>
        </form>
      </section>
    </div>

    <div v-if="secretInfo" class="modal-layer" @click.self="secretInfo = null">
      <section class="dialog" role="dialog" aria-modal="true" aria-label="客户端密钥">
        <div class="dialog-h">
          <div>
            <h3>客户端密钥（仅显示一次）</h3>
            <p>应用 <code class="role-code">{{ secretInfo.appCode }}</code></p>
          </div>
          <button type="button" class="icon-button" aria-label="关闭" @click="secretInfo = null">×</button>
        </div>
        <div class="content-form">
          <p class="inline-empty">请立即复制并妥善保存，关闭后无法再次查看。</p>
          <code class="secret-value">{{ secretInfo.secret }}</code>
          <div class="dialog-actions">
            <button type="button" class="button button-secondary" @click="copySecret">复制</button>
            <button type="button" class="button button-primary" @click="secretInfo = null">我已保存</button>
          </div>
        </div>
      </section>
    </div>
  </div>
</template>

<style scoped>
.secret-value {
  display: block;
  padding: 12px 14px;
  margin: 12px 0;
  border-radius: 8px;
  background: rgba(15, 40, 52, 0.06);
  font-size: 13px;
  word-break: break-all;
}

.pager {
  display: flex;
  align-items: center;
  justify-content: flex-end;
  gap: 12px;
  padding: 12px 4px 0;
}
</style>
