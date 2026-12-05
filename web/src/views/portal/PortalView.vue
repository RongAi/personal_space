<script setup lang="ts">
import { computed, onMounted, ref, type CSSProperties } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import RebootPlan from '@/views/RebootPlan.vue'
import { saveRestartState, type RestartState } from '@/api/restart'
import { fetchRestartMe, type ContentType, type RestartMe } from '@/api/content'
import { changeAccountPassword, logoutAccount } from '@/utils/account'
import ExecutionRecords from './ExecutionRecords.vue'
import MyStatus from './MyStatus.vue'
import CustomGoals from './CustomGoals.vue'
import ContentSubmissions from './ContentSubmissions.vue'
import PublishedContents from './PublishedContents.vue'
import type { CustomGoal, ExecutionRecord } from './types'
import '@/styles/portal.css'

type TabKey = 'overview' | 'status' | 'execution' | 'goals' | 'review' | 'learning' | 'travel' | 'reward'
interface PlanExpose {
  syncState: (state: RestartState) => void
  getState: () => RestartState | null
}

const tabs: Array<{ key: TabKey; label: string }> = [
  { key: 'overview', label: '总览' },
  { key: 'status', label: '我的现状' },
  { key: 'execution', label: '今日执行' },
  { key: 'goals', label: '阶段目标' },
  { key: 'review', label: '复盘表' },
  { key: 'learning', label: '学习健身' },
  { key: 'travel', label: '阅历旅行' },
  { key: 'reward', label: '奖励' },
]
const startItems = [
  '把手机充电器从床头移到客厅',
  '把一双好走的鞋放到门口',
  '找一本想读的纸质书放在枕边',
  '下楼走 5 分钟',
  '在纸上写明天 3 件事',
  '给今天打第 1 个勾',
]
const phaseDefinitions = [
  { key: 'g1', title: '第 1-3 月 · 恢复启动', range: 'M1-M3', color: '#2f8a5f' },
  { key: 'g2', title: '第 4-6 月 · 能力与样本', range: 'M4-M6', color: '#4f8ba0' },
  { key: 'g3', title: '第 7-12 月 · 输出与节奏', range: 'M7-M12', color: '#c2a25a' },
]
const scoreDefinitions = [
  ['活力体能', 'energy'],
  ['心力情绪', 'mind'],
  ['执行力', 'exec'],
  ['自信力', 'conf'],
  ['专业能力', 'skill'],
  ['社会阅历', 'social'],
] as const
const learningTypes: ContentType[] = ['BOOK', 'QUOTE']
const travelTypes: ContentType[] = ['PLAN_TEMPLATE']

const router = useRouter()
const activeTab = ref<TabKey>('overview')
const me = ref<RestartMe | null>(null)
const meLoading = ref(true)
const meError = ref('')
const plan = ref<PlanExpose | null>(null)
const planState = ref<RestartState>({})
const stateReady = ref(false)
const stateLoading = ref(true)
const stateLoadError = ref('')
const stateActionError = ref('')
const stateSaving = ref(false)

const displayName = computed(() => me.value?.displayName || me.value?.username || '用户')
const avatarText = computed(() => Array.from(displayName.value)[0] || '用')
const todayText = new Intl.DateTimeFormat('zh-CN', {
  year: 'numeric',
  month: 'long',
  day: 'numeric',
  weekday: 'long',
}).format(new Date())

const checks = computed(() => (planState.value.checks || {}) as Record<string, boolean>)
const heat = computed(() => (planState.value.heat || {}) as Record<string, string>)
const scores = computed(() => (planState.value.scores || {}) as Record<string, number>)
const notes = computed(() => (planState.value.notes || {}) as Record<string, string>)
const executionRecords = computed<ExecutionRecord[]>(() =>
  Array.isArray(planState.value.executionRecords)
    ? (planState.value.executionRecords as ExecutionRecord[])
    : [],
)
const customGoals = computed<CustomGoal[]>(() =>
  Array.isArray(planState.value.customGoals)
    ? (planState.value.customGoals as CustomGoal[])
    : [],
)
const checkedCount = computed(() => Object.values(checks.value).filter(Boolean).length)
const heatCells = computed(() =>
  Array.from({ length: 84 }, (_, index) => {
    const value = heat.value[String(index)] || ''
    const level = value === 'plus' ? 4 : value === 'std' ? 3 : value === 'low' ? 1 : 0
    return { index, value, level }
  }),
)
const heatCount = computed(() => heatCells.value.filter((cell) => cell.level > 0).length)
const longestStreak = computed(() => {
  let current = 0
  let longest = 0
  heatCells.value.forEach((cell) => {
    current = cell.level > 0 ? current + 1 : 0
    longest = Math.max(longest, current)
  })
  return longest
})
const startDone = computed(() =>
  startItems.reduce((count, _, index) => count + (checks.value[`start-${index}`] ? 1 : 0), 0),
)
const startDay = computed(() => {
  const value = planState.value.startDate
  if (typeof value !== 'string' || !value) return 1
  const start = new Date(`${value}T00:00:00`)
  if (Number.isNaN(start.getTime())) return 1
  const now = new Date()
  const today = new Date(now.getFullYear(), now.getMonth(), now.getDate())
  return Math.max(1, Math.floor((today.getTime() - start.getTime()) / 86400000) + 1)
})
const currentStage = computed(() => {
  if (startDay.value <= 90) return '第 1-3 月「恢复启动」'
  if (startDay.value <= 180) return '第 4-6 月「能力与样本」'
  return '第 7-12 月「输出与节奏」'
})
const averageScore = computed(() => {
  const total = scoreDefinitions.reduce((sum, [, key]) => sum + Number(scores.value[key] || 0), 0)
  return Math.round(total / scoreDefinitions.length)
})
const scoreRows = computed(() =>
  scoreDefinitions.map(([label, key]) => {
    const value = Math.max(0, Math.min(100, Number(scores.value[key] || 0)))
    return { label, key, value }
  }),
)
const phases = computed(() =>
  phaseDefinitions.map((phase) => {
    const done = Array.from({ length: 6 }, (_, index) => index).reduce(
      (count, index) => count + (checks.value[`${phase.key}-${index}`] ? 1 : 0),
      0,
    )
    return {
      ...phase,
      done,
      percent: Math.round((done / 6) * 100),
      style: { '--pc': phase.color, '--w': `${Math.round((done / 6) * 100)}%` } as CSSProperties,
    }
  }),
)
const currentHeatIndex = computed(() => Math.max(0, Math.min(83, startDay.value - 1)))
const currentWeekHeat = computed(() => {
  const start = Math.floor(currentHeatIndex.value / 7) * 7
  return heatCells.value.slice(start, start + 7).filter((cell) => cell.level > 0).length
})
const currentMonthHeat = computed(() => {
  const start = Math.floor(currentHeatIndex.value / 28) * 28
  return heatCells.value.slice(start, start + 28).filter((cell) => cell.level > 0).length
})
const monthReviewDone = computed(() =>
  ['m1', 'm2', 'm3', 'm4', 'm5', 'm6'].every((key) => Boolean(notes.value[key]?.trim())),
)
const rewardProgress = computed(() => [
  {
    level: '即时',
    className: 'week',
    title: '完成当前热力格后兑现',
    detail: heatCells.value[currentHeatIndex.value]?.level
      ? '当前热力格已记录，可按原计划选择今日奖励'
      : '当前热力格未记录',
  },
  {
    level: '周奖',
    className: 'week',
    title: '本周打勾达到 5 天',
    detail: `当前周热力记录 ${currentWeekHeat.value} / 5`,
  },
  {
    level: '月奖',
    className: 'month',
    title: '完成月检且保持记录',
    detail: `当前 28 天热力记录 ${currentMonthHeat.value} 条 · 月复盘${monthReviewDone.value ? '已填写' : '未填写完整'}`,
  },
  {
    level: '季奖',
    className: 'quarter',
    title: '阶段验收通过',
    detail: `第一阶段任务 ${phases.value[0].done} / 6 · 第一季热力记录 ${heatCount.value} / 84`,
  },
])
const completedGoalCount = computed(() => customGoals.value.filter((goal) => goal.completed).length)

async function loadMe(): Promise<void> {
  meLoading.value = true
  meError.value = ''
  try {
    me.value = await fetchRestartMe()
  } catch {
    meError.value = '账号信息加载失败。'
  } finally {
    meLoading.value = false
  }
}

function onPlanLoaded(state: RestartState): void {
  planState.value = state
  stateReady.value = true
  stateLoading.value = false
  stateLoadError.value = ''
}

function onPlanSaved(state: RestartState): void {
  planState.value = state
}

function onPlanLoadError(): void {
  stateLoading.value = false
  stateReady.value = false
  stateLoadError.value = '计划数据加载失败，请重试。'
}

async function persistCollection(
  key: 'executionRecords' | 'customGoals',
  value: ExecutionRecord[] | CustomGoal[],
): Promise<boolean> {
  stateSaving.value = true
  stateActionError.value = ''
  try {
    const latest = plan.value?.getState() || planState.value
    const next = { ...latest, [key]: value }
    const response = await saveRestartState(next)
    planState.value = response.state
    plan.value?.syncState(response.state)
    ElMessage.success('已保存并同步计划')
    return true
  } catch {
    stateActionError.value = '计划保存失败，请稍后重试。'
    return false
  } finally {
    stateSaving.value = false
  }
}

function saveExecutionRecords(records: ExecutionRecord[]): Promise<boolean> {
  return persistCollection('executionRecords', records)
}

function saveCustomGoals(goals: CustomGoal[]): Promise<boolean> {
  return persistCollection('customGoals', goals)
}

function goAdmin(): void {
  void router.push('/admin')
}

function reloadPage(): void {
  window.location.reload()
}

onMounted(loadMe)
</script>

<template>
  <div class="restart-portal">
    <header class="rp-topbar">
      <div class="rp-brand-mini">
        <div class="rp-bm">启</div>
        <div><b>重启计划</b><span>RESTART PLAN</span></div>
      </div>
      <nav class="rp-tabs" aria-label="计划页签" role="tablist">
        <button
          v-for="tab in tabs"
          :key="tab.key"
          type="button"
          class="rp-tab"
          :class="{ active: activeTab === tab.key }"
          role="tab"
          :aria-selected="activeTab === tab.key"
          @click="activeTab = tab.key"
        >{{ tab.label }}</button>
      </nav>
      <div class="rp-user-box">
        <div class="rp-user-menu">
          <button type="button" class="rp-user-trigger" aria-haspopup="menu">
            <span class="rp-avatar">{{ avatarText }}</span>
            <span class="rp-uname">{{ meLoading ? '加载中…' : displayName }}</span>
            <span class="rp-caret" aria-hidden="true"></span>
          </button>
          <div class="rp-dropdown">
            <div class="rp-dropdown-card" role="menu">
              <button v-if="me?.admin" type="button" class="rp-dropdown-item" role="menuitem" @click="goAdmin">管理后台</button>
              <button type="button" class="rp-dropdown-item" role="menuitem" @click="changeAccountPassword">修改密码</button>
              <div class="rp-dropdown-sep" aria-hidden="true"></div>
              <button type="button" class="rp-dropdown-item is-danger" role="menuitem" @click="logoutAccount">退出登录</button>
            </div>
          </div>
        </div>
      </div>
    </header>

    <div class="rp-wrap">
      <aside class="rp-col-side">
        <section class="rp-card rp-profile">
          <div class="rp-big-avatar">{{ avatarText }}</div>
          <div class="rp-name">{{ meLoading ? '正在加载…' : displayName }}</div>
          <div class="rp-handle">@{{ me?.username || '—' }} · 启动第 {{ stateReady ? startDay : '—' }} 天</div>
          <div class="rp-stage-line">当前阶段 · {{ stateReady ? currentStage : '等待计划数据' }}</div>
          <div class="rp-bio">先发生，再谈感受。只记录真实动作，不用连续天数评价自己。</div>
          <div class="rp-p-stats">
            <div><b>{{ stateReady ? checkedCount : 0 }}</b><span>实际勾选数</span></div>
            <div><b>{{ stateReady ? heatCount : 0 }}</b><span>热力记录数</span></div>
            <div><b>{{ stateReady ? averageScore : 0 }}</b><span>六维均分</span></div>
          </div>
          <button type="button" class="rp-p-btn" @click="activeTab = 'execution'">填写今日执行 →</button>
        </section>

        <section class="rp-lock-card">
          <div class="rp-lk">私人数据说明</div>
          <p>仅本人可见，后台不读取未投稿私人草稿</p>
        </section>

        <section class="rp-card">
          <div class="rp-card-h">六维状态<span class="rp-tag">来自进度追踪</span></div>
          <div class="rp-card-b">
            <div v-for="row in scoreRows" :key="row.key" class="rp-metric">
              <span class="rp-mk">{{ row.label }}</span>
              <div class="rp-bar"><i :style="{ width: `${stateReady ? row.value : 0}%` }"></i></div>
              <span class="rp-mv">{{ stateReady ? row.value : 0 }}</span>
            </div>
          </div>
        </section>
      </aside>

      <main class="rp-col-main">
        <div v-if="meError" class="rp-error-state" role="alert">
          <span>{{ meError }}</span>
          <button type="button" class="rp-secondary-btn" @click="loadMe">重试</button>
        </div>
        <div v-if="stateActionError" class="rp-error-state" role="alert">{{ stateActionError }}</div>
        <div v-if="stateLoading" class="rp-card rp-status">正在加载个人计划与统计数据…</div>
        <div v-else-if="stateLoadError" class="rp-card rp-error-state" role="alert">
          <span>{{ stateLoadError }}</span>
          <button type="button" class="rp-secondary-btn" @click="reloadPage">重新加载</button>
        </div>

        <div v-show="stateReady" class="rp-portal-flow">
          <template v-if="activeTab === 'overview'">
            <section class="rp-hero">
              <div class="rp-day">DAY {{ startDay }} · {{ currentStage }}</div>
              <h1>启动动作已完成 <b>{{ startDone }} / {{ startItems.length }}</b></h1>
              <p v-if="startDone === 0">从任意一个低启动成本动作开始，完成后再打勾。</p>
              <p v-else-if="startDone < startItems.length">保留已经完成的事实，下一步仍可以从最小的动作开始。</p>
              <p v-else>启动清单已全部勾选，继续按每日计划保持真实记录。</p>
              <div class="rp-date">{{ todayText }}</div>
            </section>

            <section class="rp-card">
              <div class="rp-card-h">启动清单<span class="rp-tag">勾选状态来自今日执行</span></div>
              <div class="rp-card-b">
                <div v-for="(task, index) in startItems" :key="task" class="rp-task">
                  <div class="rp-chk" :class="{ done: checks[`start-${index}`] }">{{ checks[`start-${index}`] ? '✓' : '' }}</div>
                  <div class="rp-tt"><b>{{ task }}</b><span>启动动作 {{ index + 1 }}</span></div>
                  <span class="rp-badge" :class="checks[`start-${index}`] ? 'rp-badge-ok' : 'rp-badge-min'">
                    {{ checks[`start-${index}`] ? '已完成' : '待执行' }}
                  </span>
                </div>
                <div class="rp-fallback">状态不佳时可以使用原计划保底档；是否完成以实际勾选和热力记录为准。</div>
              </div>
            </section>

            <section class="rp-card">
              <div class="rp-card-h">执行热力图<span class="rp-tag">近 12 周 · 真实记录</span></div>
              <div class="rp-card-b">
                <div class="rp-heat" aria-label="84 格执行热力图">
                  <i
                    v-for="cell in heatCells"
                    :key="cell.index"
                    :class="cell.level ? `l${cell.level}` : ''"
                    :title="`第 ${Math.floor(cell.index / 7) + 1} 周 · 第 ${cell.index % 7 + 1} 天`"
                  ></i>
                </div>
                <div class="rp-heat-legend">少 <i></i><i class="l1"></i><i class="l2"></i><i class="l3"></i><i class="l4"></i> 多</div>
                <div class="rp-heat-sum">热力记录 <b>{{ heatCount }}</b> 条 · 最长连续 <b>{{ longestStreak }}</b> 天</div>
                <div v-if="heatCount === 0" class="rp-empty">还没有热力记录，可在下方进度追踪中点击格子开始。</div>
              </div>
            </section>

            <section class="rp-card">
              <div class="rp-card-h">阶段目标 · 3 / 6 / 12 个月<span class="rp-tag">按实际任务勾选计算</span></div>
              <div class="rp-card-b">
                <div class="rp-phase-grid">
                  <div v-for="phase in phases" :key="phase.key" class="rp-phase" :style="phase.style">
                    <div class="rp-ph-t">{{ phase.title }}</div>
                    <div class="rp-ph-r">{{ phase.range }} · 实际完成 {{ phase.percent }}%</div>
                    <div class="rp-pbar"><i></i></div>
                    <div class="rp-pnum"><span>阶段任务清单</span><b>{{ phase.done }} / 6</b></div>
                    <div class="rp-check">进度只来自已勾选任务；未勾选时显示 0，不预设完成比例。</div>
                  </div>
                </div>
              </div>
            </section>

            <div class="rp-row2">
              <section class="rp-card rp-reward">
                <div class="rp-card-h">奖励进度<span class="rp-tag">不自动标记已获奖</span></div>
                <div class="rp-card-b">
                  <div v-for="reward in rewardProgress" :key="reward.level" class="rp-rw-item">
                    <span class="rp-lv" :class="reward.className">{{ reward.level }}</span>
                    <div class="rp-rw-t"><b>{{ reward.title }}</b><span>{{ reward.detail }}</span></div>
                  </div>
                </div>
              </section>
              <section class="rp-card">
                <div class="rp-card-h">个人记录<span class="rp-tag">真实集合数据</span></div>
                <div class="rp-card-b rp-summary-list">
                  <div><span>执行记录</span><b>{{ executionRecords.length }} 条</b></div>
                  <div><span>自定义目标</span><b>{{ completedGoalCount }} / {{ customGoals.length }} 已完成</b></div>
                  <div><span>累计勾选</span><b>{{ checkedCount }} 项</b></div>
                </div>
              </section>
            </div>
          </template>

          <MyStatus v-if="activeTab === 'status'" />
          <ExecutionRecords
            v-if="activeTab === 'execution'"
            :records="executionRecords"
            :saving="stateSaving"
            :persist="saveExecutionRecords"
          />
          <CustomGoals
            v-if="activeTab === 'goals'"
            :goals="customGoals"
            :saving="stateSaving"
            :persist="saveCustomGoals"
          />
          <ContentSubmissions v-if="activeTab === 'review'" />
          <PublishedContents
            v-if="activeTab === 'learning'"
            title="已发布书籍与金句"
            :types="learningTypes"
            empty-text="暂无已发布的书籍或金句。"
          />
          <PublishedContents
            v-if="activeTab === 'travel'"
            title="已发布旅行计划模板"
            :types="travelTypes"
            empty-text="暂无已发布的旅行计划模板。"
          />
          <section v-if="activeTab === 'reward'" class="rp-card rp-reward">
            <div class="rp-card-h">真实奖励进度<span class="rp-tag">从勾选与热力记录计算</span></div>
            <div class="rp-card-b">
              <div v-for="reward in rewardProgress" :key="reward.level" class="rp-rw-item">
                <span class="rp-lv" :class="reward.className">{{ reward.level }}</span>
                <div class="rp-rw-t"><b>{{ reward.title }}</b><span>{{ reward.detail }}</span></div>
              </div>
              <div class="rp-fallback">这里只展示条件进度，不虚构已获得的奖励；兑现规则以原有奖励制度为准。</div>
            </div>
          </section>

          <RebootPlan
            ref="plan"
            embedded
            :active-group="activeTab"
            @loaded="onPlanLoaded"
            @saved="onPlanSaved"
            @load-error="onPlanLoadError"
          />
        </div>
      </main>
    </div>
  </div>
</template>
