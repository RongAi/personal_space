<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { fetchAdminContents, type ContentItem, type ContentStatus } from '@/api/content'
import AdminPagination from './AdminPagination.vue'
import ContentDetailDrawer from './ContentDetailDrawer.vue'
import {
  contentTypeMeta,
  formatDateTime,
  getErrorMessage,
  statusClass,
  statusLabel,
} from './shared'

const items = ref<ContentItem[]>([])
const q = ref('')
const status = ref<ContentStatus | ''>('PENDING')
const page = ref(1)
const size = 10
const total = ref(0)
const loading = ref(true)
const loadError = ref('')
const feedback = ref('')
const detailId = ref<number | null>(null)
const statuses: ContentStatus[] = ['PENDING', 'PUBLISHED', 'REJECTED', 'ARCHIVED', 'DRAFT']

async function load(): Promise<void> {
  loading.value = true
  loadError.value = ''
  try {
    const result = await fetchAdminContents({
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
    loadError.value = getErrorMessage(error, '审批列表加载失败，请稍后重试')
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
  status.value = 'PENDING'
  page.value = 1
  feedback.value = ''
  void load()
}

function changePage(nextPage: number): void {
  page.value = nextPage
  void load()
}

function handleChanged(message: string): void {
  feedback.value = message
  void load()
}

onMounted(() => {
  void load()
})
</script>

<template>
  <div class="admin-page approval-page">
    <div class="page-h">
      <div>
        <h2>审批中心</h2>
        <span>默认展示待审批投稿，可切换查看历史处理状态</span>
      </div>
      <button type="button" class="button button-secondary" :disabled="loading" @click="load">刷新列表</button>
    </div>

    <section class="card filter-card" aria-label="审批筛选">
      <div class="filter-search">
        <input
          v-model="q"
          type="search"
          placeholder="搜索投稿标题或内容"
          aria-label="搜索投稿"
          @keyup.enter="search"
        >
      </div>
      <select v-model="status" aria-label="按审批状态筛选" @change="search">
        <option value="">全部状态</option>
        <option v-for="option in statuses" :key="option" :value="option">{{ statusLabel(option) }}</option>
      </select>
      <button type="button" class="button button-primary" :disabled="loading" @click="search">查询</button>
      <button type="button" class="button button-secondary" :disabled="loading" @click="reset">重置</button>
    </section>

    <div v-if="feedback" class="feedback-banner" role="status">{{ feedback }}</div>

    <section class="card table-card">
      <div v-if="loading" class="state-block" role="status">
        <span class="loading-spinner" aria-hidden="true"></span>
        <p>正在加载审批列表…</p>
      </div>
      <div v-else-if="loadError" class="state-block state-error" role="alert">
        <h3>审批列表暂时无法加载</h3>
        <p>{{ loadError }}</p>
        <button type="button" class="button button-primary" @click="load">重新加载</button>
      </div>
      <div v-else-if="items.length === 0" class="state-block">
        <h3>{{ status === 'PENDING' ? '暂无待审批投稿' : '暂无符合条件的投稿' }}</h3>
        <p>{{ status === 'PENDING' ? '新的投稿进入待审批状态后会显示在这里。' : '可切换状态或调整搜索条件。' }}</p>
      </div>
      <template v-else>
        <div class="table-scroll">
          <table class="data-table approval-table">
            <thead>
              <tr>
                <th>投稿</th>
                <th>类型</th>
                <th>作者</th>
                <th>状态</th>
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
                <td>{{ contentTypeMeta[item.type].shortLabel }}</td>
                <td>{{ item.ownerUsername }}</td>
                <td><span class="status-badge" :class="statusClass(item.status)">{{ statusLabel(item.status) }}</span></td>
                <td :title="item.updatedAt">{{ formatDateTime(item.updatedAt) }}</td>
                <td>
                  <button type="button" class="button button-secondary button-small" @click="detailId = item.id">
                    {{ item.status === 'PENDING' ? '查看并处理' : '查看详情' }}
                  </button>
                </td>
              </tr>
            </tbody>
          </table>
        </div>
        <AdminPagination :page="page" :size="size" :total="total" :disabled="loading" @change="changePage" />
      </template>
    </section>

    <ContentDetailDrawer
      v-if="detailId !== null"
      :key="detailId"
      :content-id="detailId"
      mode="approval"
      @close="detailId = null"
      @changed="handleChanged"
    />
  </div>
</template>
