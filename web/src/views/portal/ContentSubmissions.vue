<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import {
  createMyContent,
  deleteMyContent,
  fetchMyContents,
  submitMyContent,
  updateMyContent,
  withdrawMyContent,
  type ContentInput,
  type ContentItem,
  type ContentStatus,
} from '@/api/content'

const statusLabels: Record<ContentStatus, string> = {
  DRAFT: '草稿',
  PENDING: '待审批',
  REJECTED: '已驳回',
  PUBLISHED: '已发布',
  ARCHIVED: '已归档',
}
const typeLabels: Record<'JOURNAL' | 'QUOTE', string> = {
  JOURNAL: '日刊',
  QUOTE: '金句',
}

const items = ref<ContentItem[]>([])
const loading = ref(true)
const loadError = ref('')
const actionError = ref('')
const busy = ref('')
const editingId = ref<number | null>(null)
const type = ref<'JOURNAL' | 'QUOTE'>('JOURNAL')
const title = ref('')
const summary = ref('')
const body = ref('')
const working = computed(() => busy.value !== '')
const formTitle = computed(() => (editingId.value === null ? '创建投稿' : '编辑投稿'))

async function load(): Promise<void> {
  loading.value = true
  loadError.value = ''
  try {
    const [journals, quotes] = await Promise.all([
      fetchMyContents({ type: 'JOURNAL', page: 1, size: 100 }),
      fetchMyContents({ type: 'QUOTE', page: 1, size: 100 }),
    ])
    items.value = [...journals.items, ...quotes.items].sort((a, b) =>
      b.updatedAt.localeCompare(a.updatedAt),
    )
  } catch {
    loadError.value = '投稿列表加载失败，请重试。'
  } finally {
    loading.value = false
  }
}

function resetForm(): void {
  editingId.value = null
  type.value = 'JOURNAL'
  title.value = ''
  summary.value = ''
  body.value = ''
  actionError.value = ''
}

function editItem(item: ContentItem): void {
  if (item.status !== 'DRAFT' && item.status !== 'REJECTED') return
  editingId.value = item.id
  type.value = item.type as 'JOURNAL' | 'QUOTE'
  title.value = item.title
  summary.value = item.summary || ''
  body.value = item.body || ''
  actionError.value = ''
}

function applyItem(item: ContentItem): void {
  const index = items.value.findIndex((current) => current.id === item.id)
  if (index >= 0) items.value.splice(index, 1, item)
  else items.value.unshift(item)
}

async function save(): Promise<void> {
  const name = title.value.trim()
  const content = body.value.trim()
  if (!name || !content) {
    actionError.value = '请填写标题和正文。'
    return
  }
  if (name.length > 120 || summary.value.length > 500 || content.length > 20000) {
    actionError.value = '标题、摘要或正文超出长度限制。'
    return
  }
  const current = editingId.value === null
    ? null
    : items.value.find((item) => item.id === editingId.value) || null
  const input: ContentInput = {
    type: type.value,
    title: name,
    summary: summary.value.trim(),
    body: content,
    extra: current?.extra || {},
  }
  if (current) input.version = current.version
  busy.value = 'form'
  actionError.value = ''
  try {
    const saved = current
      ? await updateMyContent(current.id, input)
      : await createMyContent(input)
    applyItem(saved)
    ElMessage.success(current ? '投稿已更新' : '草稿已创建')
    resetForm()
  } catch {
    actionError.value = '保存失败，请检查内容或版本后重试。'
  } finally {
    busy.value = ''
  }
}

async function runAction(item: ContentItem, action: 'submit' | 'withdraw' | 'delete'): Promise<void> {
  if (action === 'delete' && !window.confirm(`确定删除“${item.title}”吗？`)) return
  busy.value = `${action}-${item.id}`
  actionError.value = ''
  try {
    if (action === 'delete') {
      await deleteMyContent(item.id, item.version)
      items.value = items.value.filter((current) => current.id !== item.id)
      if (editingId.value === item.id) resetForm()
      ElMessage.success('投稿已删除')
    } else {
      const saved = action === 'submit'
        ? await submitMyContent(item.id, item.version)
        : await withdrawMyContent(item.id, item.version)
      applyItem(saved)
      ElMessage.success(action === 'submit' ? '已提交审批' : '已撤回为草稿')
    }
  } catch {
    actionError.value = '操作失败，可能内容版本已变化，请刷新列表后重试。'
  } finally {
    busy.value = ''
  }
}

function formatTime(value: string): string {
  return new Date(value).toLocaleString('zh-CN', { hour12: false })
}

onMounted(load)
</script>

<template>
  <section class="rp-card" aria-labelledby="submissions-title">
    <div class="rp-card-h">
      <span id="submissions-title">我的日刊 / 金句投稿</span>
      <button type="button" class="rp-link-btn" :disabled="loading || working" @click="load">刷新列表</button>
    </div>
    <div class="rp-card-b">
      <form class="rp-form" @submit.prevent="save">
        <div class="rp-form-heading">
          <strong>{{ formTitle }}</strong>
          <button v-if="editingId !== null" type="button" class="rp-link-btn" @click="resetForm">取消编辑</button>
        </div>
        <div class="rp-form-grid">
          <div class="rp-field">
            <label for="submission-type">内容类型</label>
            <select id="submission-type" v-model="type" :disabled="working || editingId !== null">
              <option value="JOURNAL">日刊</option>
              <option value="QUOTE">金句</option>
            </select>
          </div>
          <div class="rp-field">
            <label for="submission-title">标题</label>
            <input id="submission-title" v-model="title" type="text" maxlength="120" required :disabled="working">
          </div>
        </div>
        <div class="rp-field">
          <label for="submission-summary">摘要</label>
          <textarea id="submission-summary" v-model="summary" rows="2" maxlength="500" :disabled="working"></textarea>
          <span class="rp-field-tip">{{ summary.length }} / 500</span>
        </div>
        <div class="rp-field">
          <label for="submission-body">正文</label>
          <textarea id="submission-body" v-model="body" rows="5" maxlength="20000" required :disabled="working" placeholder="使用纯文本，保存后可提交审批"></textarea>
          <span class="rp-field-tip">{{ body.length }} / 20000</span>
        </div>
        <p v-if="actionError" class="rp-form-error" role="alert">{{ actionError }}</p>
        <div class="rp-form-actions">
          <button type="submit" class="rp-primary-btn" :disabled="working">
            {{ busy === 'form' ? '保存中…' : editingId !== null ? '保存修改' : '保存草稿' }}
          </button>
        </div>
      </form>

      <div v-if="loading" class="rp-status">正在加载投稿列表…</div>
      <div v-else-if="loadError" class="rp-error-state" role="alert">
        <span>{{ loadError }}</span>
        <button type="button" class="rp-secondary-btn" @click="load">重试</button>
      </div>
      <div v-else-if="items.length" class="rp-submission-list">
        <article v-for="item in items" :key="item.id" class="rp-submission">
          <div class="rp-record-head">
            <div>
              <span class="rp-badge rp-badge-min">{{ typeLabels[item.type as 'JOURNAL' | 'QUOTE'] }}</span>
              <strong class="rp-submission-title">{{ item.title }}</strong>
            </div>
            <span class="rp-status-badge" :class="`is-${item.status.toLowerCase()}`">{{ statusLabels[item.status] }}</span>
          </div>
          <p v-if="item.summary" class="rp-plain-text rp-muted">{{ item.summary }}</p>
          <p v-if="item.status === 'REJECTED' && item.rejectReason" class="rp-reject-reason">
            驳回原因：{{ item.rejectReason }}
          </p>
          <details v-if="item.body" class="rp-content-details">
            <summary>查看正文</summary>
            <p class="rp-plain-text">{{ item.body }}</p>
          </details>
          <div class="rp-submission-foot">
            <span class="rp-muted">版本 {{ item.version }} · 更新于 {{ formatTime(item.updatedAt) }}</span>
            <div class="rp-record-actions">
              <button
                v-if="item.status === 'DRAFT' || item.status === 'REJECTED'"
                type="button"
                class="rp-link-btn"
                :disabled="working"
                @click="editItem(item)"
              >编辑</button>
              <button
                v-if="item.status === 'DRAFT' || item.status === 'REJECTED'"
                type="button"
                class="rp-link-btn"
                :disabled="working"
                @click="runAction(item, 'submit')"
              >提交审批</button>
              <button
                v-if="item.status === 'PENDING'"
                type="button"
                class="rp-link-btn"
                :disabled="working"
                @click="runAction(item, 'withdraw')"
              >撤回</button>
              <button
                v-if="item.status === 'DRAFT' || item.status === 'REJECTED'"
                type="button"
                class="rp-link-btn rp-danger-text"
                :disabled="working"
                @click="runAction(item, 'delete')"
              >删除</button>
            </div>
          </div>
        </article>
      </div>
      <div v-else class="rp-empty">还没有日刊或金句投稿。保存草稿后，可提交审批或继续编辑。</div>
    </div>
  </section>
</template>
