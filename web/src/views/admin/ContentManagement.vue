<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import {
  deleteAdminContent,
  fetchAdminContents,
  runAdminContentAction,
  type ContentItem,
  type ContentStatus,
  type ContentType,
} from '@/api/content'
import AdminPagination from './AdminPagination.vue'
import ContentDetailDrawer from './ContentDetailDrawer.vue'
import ContentForm from './ContentForm.vue'
import {
  contentTypeMeta,
  formatDateTime,
  getErrorMessage,
  getErrorStatus,
  statusClass,
  statusLabel,
} from './shared'

const props = defineProps<{
  type: ContentType
}>()

const items = ref<ContentItem[]>([])
const q = ref('')
const status = ref<ContentStatus | ''>('')
const page = ref(1)
const size = 10
const total = ref(0)
const loading = ref(true)
const loadError = ref('')
const feedback = ref('')
const feedbackError = ref(false)
const busyId = ref<number | null>(null)
const formOpen = ref(false)
const editingContent = ref<ContentItem | undefined>()
const detailId = ref<number | null>(null)

const meta = computed(() => contentTypeMeta[props.type])
const formKey = computed(() => (editingContent.value ? `edit-${editingContent.value.id}` : `new-${props.type}`))
const statuses: ContentStatus[] = ['DRAFT', 'PENDING', 'REJECTED', 'PUBLISHED', 'ARCHIVED']

async function load(): Promise<void> {
  loading.value = true
  loadError.value = ''
  try {
    const result = await fetchAdminContents({
      type: props.type,
      q: q.value.trim() || undefined,
      status: status.value || undefined,
      page: page.value,
      size,
    })
    items.value = result.items
    total.value = result.total
    page.value = result.page
  } catch (error) {
    items.value = []
    total.value = 0
    loadError.value = getErrorMessage(error, '内容列表加载失败，请稍后重试')
  } finally {
    loading.value = false
  }
}

function search(): void {
  page.value = 1
  feedback.value = ''
  void load()
}

function reset(): void {
  q.value = ''
  status.value = ''
  page.value = 1
  feedback.value = ''
  void load()
}

function changePage(nextPage: number): void {
  page.value = nextPage
  void load()
}

function openCreate(): void {
  editingContent.value = undefined
  formOpen.value = true
}

function openEdit(item: ContentItem): void {
  editingContent.value = item
  formOpen.value = true
}

async function handleSaved(message: string): Promise<void> {
  formOpen.value = false
  editingContent.value = undefined
  feedbackError.value = false
  feedback.value = message
  await load()
}

function canEdit(itemStatus: ContentStatus): boolean {
  return itemStatus === 'DRAFT' || itemStatus === 'REJECTED'
}

function canPublish(itemStatus: ContentStatus): boolean {
  return itemStatus === 'DRAFT' || itemStatus === 'REJECTED' || itemStatus === 'ARCHIVED'
}

async function runAction(item: ContentItem, action: 'publish' | 'archive'): Promise<void> {
  busyId.value = item.id
  feedback.value = ''
  feedbackError.value = false
  try {
    await runAdminContentAction(item.id, action, item.version)
    feedback.value = action === 'publish' ? '内容已发布，列表已刷新' : '内容已下架，列表已刷新'
    await load()
  } catch (error) {
    feedbackError.value = true
    if (getErrorStatus(error) === 409) {
      feedback.value = '内容已被更新，列表已刷新，请基于最新版本重试。'
      await load()
    } else {
      feedback.value = getErrorMessage(error, '操作失败，请稍后重试')
    }
  } finally {
    busyId.value = null
  }
}

async function remove(item: ContentItem): Promise<void> {
  if (!window.confirm(`确定删除“${item.title}”吗？该操作为软删除。`)) return
  busyId.value = item.id
  feedback.value = ''
  feedbackError.value = false
  try {
    await deleteAdminContent(item.id, item.version)
    if (items.value.length === 1 && page.value > 1) page.value -= 1
    feedback.value = '内容已软删除，列表已刷新'
    await load()
  } catch (error) {
    feedbackError.value = true
    feedback.value = getErrorMessage(error, '删除失败，请稍后重试')
  } finally {
    busyId.value = null
  }
}

onMounted(() => {
  void load()
})
</script>

<template>
  <div class="admin-page content-management-page">
    <div class="page-h">
      <div>
        <h2>{{ meta.label }}</h2>
        <span>{{ meta.description }} · 类型固定为 {{ type }}</span>
      </div>
      <button type="button" class="btn-new" @click="openCreate">+ 新建{{ meta.shortLabel }}</button>
    </div>

    <section class="card filter-card" aria-label="内容筛选">
      <div class="filter-search">
        <input
          v-model="q"
          type="search"
          placeholder="搜索标题、摘要或正文"
          aria-label="搜索内容"
          @keyup.enter="search"
        >
      </div>
      <select v-model="status" aria-label="按状态筛选" @change="search">
        <option value="">全部状态</option>
        <option v-for="option in statuses" :key="option" :value="option">{{ statusLabel(option) }}</option>
      </select>
      <button type="button" class="button button-primary" :disabled="loading" @click="search">查询</button>
      <button type="button" class="button button-secondary" :disabled="loading" @click="reset">重置</button>
    </section>

    <div v-if="feedback" class="feedback-banner" :class="{ 'feedback-error': feedbackError }" role="status">
      {{ feedback }}
    </div>

    <section class="card table-card">
      <div v-if="loading" class="state-block" role="status">
        <span class="loading-spinner" aria-hidden="true"></span>
        <p>正在加载{{ meta.shortLabel }}内容…</p>
      </div>
      <div v-else-if="loadError" class="state-block state-error" role="alert">
        <h3>内容列表暂时无法加载</h3>
        <p>{{ loadError }}</p>
        <button type="button" class="button button-primary" @click="load">重新加载</button>
      </div>
      <div v-else-if="items.length === 0" class="state-block">
        <h3>暂无符合条件的{{ meta.shortLabel }}</h3>
        <p>可调整筛选条件，或新建一条内容。</p>
        <button type="button" class="button button-primary" @click="openCreate">新建{{ meta.shortLabel }}</button>
      </div>
      <template v-else>
        <div class="table-scroll">
          <table class="data-table content-table">
            <thead>
              <tr>
                <th>标题</th>
                <th>摘要</th>
                <th>状态</th>
                <th>作者</th>
                <th>最近更新</th>
                <th>操作</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="item in items" :key="item.id">
                <td class="cell-title">
                  <button type="button" class="title-button" @click="detailId = item.id">{{ item.title }}</button>
                  <small>#{{ item.id }} · v{{ item.version }}</small>
                </td>
                <td class="cell-summary">{{ item.summary || '—' }}</td>
                <td><span class="status-badge" :class="statusClass(item.status)">{{ statusLabel(item.status) }}</span></td>
                <td>{{ item.ownerUsername }}</td>
                <td :title="item.updatedAt">{{ formatDateTime(item.updatedAt) }}</td>
                <td>
                  <div class="row-actions">
                    <button type="button" class="text-button" @click="detailId = item.id">详情与事件</button>
                    <button v-if="canEdit(item.status)" type="button" class="text-button" :disabled="busyId === item.id" @click="openEdit(item)">编辑</button>
                    <button
                      v-if="canPublish(item.status)"
                      type="button"
                      class="text-button action-publish"
                      :disabled="busyId === item.id"
                      @click="runAction(item, 'publish')"
                    >
                      {{ busyId === item.id ? '处理中…' : '发布' }}
                    </button>
                    <button
                      v-if="item.status === 'PUBLISHED'"
                      type="button"
                      class="text-button"
                      :disabled="busyId === item.id"
                      @click="runAction(item, 'archive')"
                    >
                      {{ busyId === item.id ? '处理中…' : '下架' }}
                    </button>
                    <button
                      v-if="canEdit(item.status)"
                      type="button"
                      class="text-button action-danger"
                      :disabled="busyId === item.id"
                      @click="remove(item)"
                    >
                      删除
                    </button>
                  </div>
                </td>
              </tr>
            </tbody>
          </table>
        </div>
        <AdminPagination :page="page" :size="size" :total="total" :disabled="loading" @change="changePage" />
      </template>
    </section>

    <ContentForm
      v-if="formOpen"
      :key="formKey"
      :type="type"
      :content="editingContent"
      @cancel="formOpen = false"
      @saved="handleSaved"
    />
    <ContentDetailDrawer
      v-if="detailId !== null"
      :key="detailId"
      :content-id="detailId"
      mode="readonly"
      @close="detailId = null"
    />
  </div>
</template>
