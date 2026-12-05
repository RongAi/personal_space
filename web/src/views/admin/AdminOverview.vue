<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { fetchAdminOverview, type AdminOverview as OverviewData, type ContentType } from '@/api/content'
import { contentTypeMeta, contentTypeOrder, getErrorMessage } from './shared'

const router = useRouter()
const overview = ref<OverviewData | null>(null)
const loading = ref(true)
const loadError = ref('')

const stats = computed(() => {
  if (!overview.value) return []
  return [
    {
      label: '注册用户',
      value: overview.value.totalUsers,
      unit: '人',
      detail: `管理员 ${overview.value.adminUsers} · 成员 ${overview.value.memberUsers}`,
      tone: 'accent',
    },
    {
      label: '活跃用户',
      value: overview.value.activeUsers,
      unit: '人',
      detail: '当前活跃账号',
      tone: 'green',
    },
    {
      label: '管理员',
      value: overview.value.adminUsers,
      unit: '人',
      detail: '拥有后台访问权限',
      tone: 'purple',
    },
    {
      label: '待审批',
      value: overview.value.pendingCount,
      unit: '条',
      detail: '等待人工处理的投稿',
      tone: 'dawn',
    },
    {
      label: '已发布',
      value: overview.value.publishedCount,
      unit: '条',
      detail: '当前处于发布状态的内容',
      tone: 'blue',
    },
    {
      label: '今日内容事件',
      value: overview.value.todayEventCount,
      unit: '次',
      detail: '今日新增的内容操作记录',
      tone: 'gold',
    },
  ]
})

const isEmpty = computed(() => {
  if (!overview.value) return false
  const counts = contentTypeOrder.reduce((sum, type) => sum + contentCount(type), 0)
  return (
    overview.value.totalUsers === 0 &&
    overview.value.activeUsers === 0 &&
    overview.value.pendingCount === 0 &&
    overview.value.publishedCount === 0 &&
    overview.value.todayEventCount === 0 &&
    counts === 0
  )
})

function contentCount(type: ContentType): number {
  return overview.value?.contentCounts[type] ?? 0
}

async function load(): Promise<void> {
  loading.value = true
  loadError.value = ''
  try {
    overview.value = await fetchAdminOverview()
  } catch (error) {
    overview.value = null
    loadError.value = getErrorMessage(error, '总览数据加载失败，请稍后重试')
  } finally {
    loading.value = false
  }
}

onMounted(() => {
  void load()
})
</script>

<template>
  <div class="admin-page overview-page">
    <div class="page-h">
      <div>
        <h2>总览</h2>
        <span>账号、审批与内容数据来自管理接口</span>
      </div>
      <button type="button" class="button button-secondary" :disabled="loading" @click="load">
        刷新数据
      </button>
    </div>

    <div v-if="loading" class="card state-block" role="status">
      <span class="loading-spinner" aria-hidden="true"></span>
      <p>正在加载总览数据…</p>
    </div>

    <div v-else-if="loadError" class="card state-block state-error" role="alert">
      <h3>总览暂时无法加载</h3>
      <p>{{ loadError }}</p>
      <button type="button" class="button button-primary" @click="load">重新加载</button>
    </div>

    <template v-else-if="overview">
      <div v-if="isEmpty" class="inline-empty">暂无用户、内容或事件数据，后续数据产生后会显示在这里。</div>

      <div class="stat-grid" aria-label="管理统计">
        <article v-for="stat in stats" :key="stat.label" class="stat-card" :class="`tone-${stat.tone}`">
          <div class="k">{{ stat.label }}</div>
          <div class="v">{{ stat.value }}<small>{{ stat.unit }}</small></div>
          <div class="d">{{ stat.detail }}</div>
        </article>
      </div>

      <section class="card">
        <div class="card-h">内容管理入口<span class="tag">四类内容 · 实时数量</span></div>
        <div class="card-b">
          <div class="entry-grid">
            <button
              v-for="type in contentTypeOrder"
              :key="type"
              type="button"
              class="entry"
              :class="`entry-${contentTypeMeta[type].tone}`"
              @click="router.push(contentTypeMeta[type].path)"
            >
              <span class="en-ico" aria-hidden="true">{{ contentTypeMeta[type].icon }}</span>
              <span class="et">{{ contentTypeMeta[type].label }}</span>
              <span class="ed">{{ contentTypeMeta[type].description }}</span>
              <span class="entry-count"><strong>{{ contentCount(type) }}</strong> 条内容</span>
              <span class="go">进入管理 →</span>
            </button>
          </div>
        </div>
      </section>
    </template>
  </div>
</template>
