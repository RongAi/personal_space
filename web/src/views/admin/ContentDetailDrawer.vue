<script setup lang="ts">
import { onMounted, ref } from 'vue'
import {
  fetchAdminContent,
  fetchAdminContentEvents,
  runAdminContentAction,
  type ContentEvent,
  type ContentItem,
} from '@/api/content'
import {
  contentTypeMeta,
  eventTypeLabel,
  formatDateTime,
  formatExtraValue,
  getErrorMessage,
  getErrorStatus,
  statusClass,
  statusLabel,
} from './shared'

const props = defineProps<{
  contentId: number
  mode: 'approval' | 'readonly'
}>()

const emit = defineEmits<{
  close: []
  changed: [message: string]
}>()

const item = ref<ContentItem | null>(null)
const events = ref<ContentEvent[]>([])
const detailLoading = ref(true)
const eventsLoading = ref(true)
const detailError = ref('')
const eventsError = ref('')
const rejectReason = ref('')
const acting = ref<'' | 'approve' | 'reject'>('')
const actionError = ref('')
const actionNotice = ref('')

async function loadDetail(): Promise<void> {
  detailLoading.value = true
  detailError.value = ''
  try {
    item.value = await fetchAdminContent(props.contentId)
  } catch (error) {
    item.value = null
    detailError.value = getErrorMessage(error, '内容详情加载失败')
  } finally {
    detailLoading.value = false
  }
}

async function loadEvents(): Promise<void> {
  eventsLoading.value = true
  eventsError.value = ''
  try {
    events.value = await fetchAdminContentEvents(props.contentId)
  } catch (error) {
    events.value = []
    eventsError.value = getErrorMessage(error, '事件时间线加载失败')
  } finally {
    eventsLoading.value = false
  }
}

async function refresh(): Promise<void> {
  await Promise.all([loadDetail(), loadEvents()])
}

async function runAction(action: 'approve' | 'reject'): Promise<void> {
  if (!item.value) return
  const reason = rejectReason.value.trim()
  if (action === 'reject' && !reason) {
    actionError.value = '驳回时必须填写理由'
    return
  }

  acting.value = action
  actionError.value = ''
  actionNotice.value = ''
  try {
    item.value = await runAdminContentAction(props.contentId, action, item.value.version, reason)
    actionNotice.value = action === 'approve' ? '投稿已通过审批' : '投稿已驳回'
    rejectReason.value = ''
    emit('changed', `${actionNotice.value}，列表已刷新`)
    await loadEvents()
  } catch (error) {
    if (getErrorStatus(error) === 409) {
      actionError.value = '内容已被其他人处理或编辑，详情与列表已刷新，请核对最新状态。'
      await refresh()
      emit('changed', '检测到内容版本冲突，详情与列表已刷新')
    } else {
      actionError.value = getErrorMessage(error, '审批操作失败，请稍后重试')
    }
  } finally {
    acting.value = ''
  }
}

function requestClose(): void {
  if (!acting.value) emit('close')
}

onMounted(() => {
  void refresh()
})
</script>

<template>
  <div class="modal-layer drawer-layer" @click.self="requestClose">
    <aside class="drawer" role="dialog" aria-modal="true" :aria-label="mode === 'approval' ? '投稿审批详情' : '内容详情与事件'">
      <div class="dialog-h drawer-h">
        <div>
          <h3>{{ mode === 'approval' ? '投稿详情与审批' : '内容详情与事件' }}</h3>
          <p v-if="item">{{ contentTypeMeta[item.type].label }} · #{{ item.id }}</p>
        </div>
        <button type="button" class="icon-button" aria-label="关闭" :disabled="!!acting" @click="requestClose">×</button>
      </div>

      <div v-if="detailLoading" class="state-block" role="status">
        <span class="loading-spinner" aria-hidden="true"></span>
        <p>正在加载完整内容…</p>
      </div>
      <div v-else-if="detailError" class="state-block state-error" role="alert">
        <h3>详情暂时无法加载</h3>
        <p>{{ detailError }}</p>
        <button type="button" class="button button-primary" @click="refresh">重新加载</button>
      </div>

      <div v-else-if="item" class="drawer-content">
        <div v-if="actionNotice" class="feedback-banner" role="status">{{ actionNotice }}</div>
        <div v-if="actionError" class="feedback-banner feedback-error" role="alert">{{ actionError }}</div>

        <div class="detail-layout">
          <article class="detail-main">
            <div class="detail-title-row">
              <h2>{{ item.title }}</h2>
              <span class="status-badge" :class="statusClass(item.status)">{{ statusLabel(item.status) }}</span>
            </div>
            <dl class="detail-meta">
              <div><dt>作者</dt><dd>{{ item.ownerUsername }}</dd></div>
              <div><dt>作者标识</dt><dd>{{ item.ownerSubject }}</dd></div>
              <div><dt>内容类型</dt><dd>{{ contentTypeMeta[item.type].shortLabel }}（{{ item.type }}）</dd></div>
              <div><dt>版本</dt><dd>{{ item.version }}</dd></div>
              <div><dt>创建时间</dt><dd>{{ formatDateTime(item.createdAt) }}</dd></div>
              <div><dt>最近更新</dt><dd>{{ formatDateTime(item.updatedAt) }}</dd></div>
              <div v-if="item.reviewedAt"><dt>审批时间</dt><dd>{{ formatDateTime(item.reviewedAt) }}</dd></div>
              <div v-if="item.publishedAt"><dt>发布时间</dt><dd>{{ formatDateTime(item.publishedAt) }}</dd></div>
            </dl>

            <section class="detail-section">
              <h4>摘要</h4>
              <p class="detail-summary">{{ item.summary || '—' }}</p>
            </section>
            <section v-if="Object.keys(item.extra || {}).length" class="detail-section">
              <h4>扩展信息</h4>
              <dl class="extra-list">
                <div v-for="[key, value] in Object.entries(item.extra)" :key="key">
                  <dt>{{ key }}</dt>
                  <dd>{{ formatExtraValue(value) }}</dd>
                </div>
              </dl>
            </section>
            <section class="detail-section">
              <h4>完整正文</h4>
              <div class="content-body">{{ item.body }}</div>
            </section>
            <section v-if="item.rejectReason" class="detail-section reject-reason">
              <h4>驳回理由</h4>
              <p>{{ item.rejectReason }}</p>
            </section>
          </article>

          <section class="event-panel">
            <div class="event-panel-h">
              <h4>事件时间线</h4>
              <button type="button" class="text-button" :disabled="eventsLoading" @click="loadEvents">刷新</button>
            </div>
            <div v-if="eventsLoading" class="event-state"><span class="loading-spinner"></span>正在加载事件…</div>
            <div v-else-if="eventsError" class="event-state event-error">
              <p>{{ eventsError }}</p>
              <button type="button" class="text-button" @click="loadEvents">重试</button>
            </div>
            <div v-else-if="events.length === 0" class="event-state">暂无事件记录</div>
            <ol v-else class="event-timeline">
              <li v-for="event in events" :key="event.id">
                <div class="event-dot" aria-hidden="true"></div>
                <div class="event-card">
                  <strong>{{ eventTypeLabel(event.eventType) }}</strong>
                  <span v-if="event.fromStatus || event.toStatus" class="event-transition">
                    {{ statusLabel(event.fromStatus) }} → {{ statusLabel(event.toStatus) }}
                  </span>
                  <p v-if="event.note" class="event-note">{{ event.note }}</p>
                  <p class="event-actor">{{ event.actorSubject }}</p>
                  <time :datetime="event.createdAt">{{ formatDateTime(event.createdAt) }}</time>
                </div>
              </li>
            </ol>
          </section>
        </div>

        <section v-if="mode === 'approval' && item.status === 'PENDING'" class="approval-panel">
          <div>
            <h4>审批处理</h4>
            <p>通过无需理由；驳回时必须填写具体理由。操作携带当前版本 {{ item.version }}。</p>
          </div>
          <label class="form-field">
            <span>驳回理由 <b aria-hidden="true">*</b></span>
            <textarea
              v-model="rejectReason"
              rows="3"
              placeholder="驳回投稿时必填，将随审批结果保存"
              maxlength="1000"
              :disabled="!!acting"
            ></textarea>
          </label>
          <div class="approval-actions">
            <button
              type="button"
              class="button button-primary"
              :disabled="!!acting"
              @click="runAction('approve')"
            >
              {{ acting === 'approve' ? '处理中…' : '通过' }}
            </button>
            <button
              type="button"
              class="button button-danger"
              :disabled="!!acting || !rejectReason.trim()"
              @click="runAction('reject')"
            >
              {{ acting === 'reject' ? '处理中…' : '驳回' }}
            </button>
          </div>
        </section>
      </div>
    </aside>
  </div>
</template>
