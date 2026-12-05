<script setup lang="ts">
import { onMounted, ref } from 'vue'
import {
  fetchPublishedContents,
  type ContentItem,
  type ContentType,
} from '@/api/content'

const props = defineProps<{
  title: string
  types: ContentType[]
  emptyText: string
}>()

const typeLabels: Record<ContentType, string> = {
  BOOK: '书籍',
  JOURNAL: '日刊',
  QUOTE: '金句',
  PLAN_TEMPLATE: '计划模板',
}
const items = ref<ContentItem[]>([])
const loading = ref(true)
const error = ref('')
const selected = ref<ContentItem | null>(null)

async function load(): Promise<void> {
  loading.value = true
  error.value = ''
  try {
    const pages = await Promise.all(
      props.types.map((type) => fetchPublishedContents({ type, page: 1, size: 100 })),
    )
    items.value = pages
      .flatMap((page) => page.items)
      .filter((item) => item.status === 'PUBLISHED')
      .sort((a, b) => (b.publishedAt || b.updatedAt).localeCompare(a.publishedAt || a.updatedAt))
  } catch {
    error.value = '已发布内容加载失败，请重试。'
  } finally {
    loading.value = false
  }
}

function formatTime(item: ContentItem): string {
  return new Date(item.publishedAt || item.updatedAt).toLocaleDateString('zh-CN')
}

onMounted(load)
</script>

<template>
  <section class="rp-card" aria-labelledby="published-content-title">
    <div class="rp-card-h">
      <span id="published-content-title">{{ title }}</span>
      <span class="rp-tag">仅显示已发布内容</span>
    </div>
    <div class="rp-card-b">
      <div v-if="loading" class="rp-status">正在加载内容…</div>
      <div v-else-if="error" class="rp-error-state" role="alert">
        <span>{{ error }}</span>
        <button type="button" class="rp-secondary-btn" @click="load">重试</button>
      </div>
      <div v-else-if="items.length" class="rp-library-grid">
        <button
          v-for="item in items"
          :key="item.id"
          type="button"
          class="rp-library-item"
          @click="selected = item"
        >
          <span class="rp-badge rp-badge-min">{{ typeLabels[item.type] }}</span>
          <strong>{{ item.title }}</strong>
          <span class="rp-library-summary">{{ item.summary || '暂无摘要，点击查看正文。' }}</span>
          <span class="rp-muted">{{ item.ownerUsername }} · {{ formatTime(item) }}</span>
        </button>
      </div>
      <div v-else class="rp-empty">{{ emptyText }}</div>
    </div>

    <div v-if="selected" class="rp-modal-backdrop" role="presentation" @click.self="selected = null">
      <section class="rp-modal" role="dialog" aria-modal="true" :aria-label="selected.title">
        <div class="rp-modal-head">
          <div>
            <span class="rp-badge rp-badge-min">{{ typeLabels[selected.type] }}</span>
            <h2>{{ selected.title }}</h2>
          </div>
          <button type="button" class="rp-close-btn" aria-label="关闭详情" @click="selected = null">×</button>
        </div>
        <div class="rp-modal-body">
          <p v-if="selected.summary" class="rp-plain-text rp-modal-summary">{{ selected.summary }}</p>
          <p class="rp-plain-text">{{ selected.body || '暂无正文。' }}</p>
        </div>
        <div class="rp-modal-foot">
          <span class="rp-muted">{{ selected.ownerUsername }} · {{ formatTime(selected) }}</span>
          <button type="button" class="rp-secondary-btn" @click="selected = null">关闭</button>
        </div>
      </section>
    </div>
  </section>
</template>
