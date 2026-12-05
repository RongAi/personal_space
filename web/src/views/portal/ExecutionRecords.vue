<script setup lang="ts">
import { computed, ref } from 'vue'
import type { ExecutionRecord, PersistCollection } from './types'
import { todayISO } from './types'

const props = defineProps<{
  records: ExecutionRecord[]
  saving: boolean
  persist: PersistCollection<ExecutionRecord>
}>()

const metricOptions = ['睡眠时长', '专注块', '运动次数', '屏幕时间', '社交样本', '学习产出']
const editingId = ref<string | null>(null)
const date = ref(todayISO())
const facts = ref('')
const selectedMetrics = ref<string[]>([])
const error = ref('')

const formTitle = computed(() => (editingId.value ? '编辑执行记录' : '新增执行记录'))

function resetForm(): void {
  editingId.value = null
  date.value = todayISO()
  facts.value = ''
  selectedMetrics.value = []
  error.value = ''
}

function editRecord(record: ExecutionRecord): void {
  editingId.value = record.id
  date.value = record.date
  facts.value = record.facts
  selectedMetrics.value = [...record.metrics]
  error.value = ''
}

async function submit(): Promise<void> {
  const content = facts.value.trim()
  if (!date.value || !content) {
    error.value = '请填写日期和事实记录。'
    return
  }
  if (content.length > 2000) {
    error.value = '事实记录不能超过 2000 字。'
    return
  }
  error.value = ''
  const now = new Date().toISOString()
  let next: ExecutionRecord[]
  if (editingId.value) {
    next = props.records.map((record) =>
      record.id === editingId.value
        ? {
            ...record,
            date: date.value,
            facts: content,
            metrics: [...selectedMetrics.value],
            updatedAt: now,
          }
        : record,
    )
  } else {
    const record: ExecutionRecord = {
      id: crypto.randomUUID(),
      date: date.value,
      facts: content,
      metrics: [...selectedMetrics.value],
      createdAt: now,
      updatedAt: now,
    }
    next = [record, ...props.records]
  }
  if (await props.persist(next)) resetForm()
  else error.value = '保存失败，请稍后重试。'
}

async function removeRecord(record: ExecutionRecord): Promise<void> {
  if (!window.confirm(`确定删除 ${record.date} 的这条执行记录吗？`)) return
  error.value = ''
  if (await props.persist(props.records.filter((item) => item.id !== record.id))) {
    if (editingId.value === record.id) resetForm()
  } else {
    error.value = '删除失败，请稍后重试。'
  }
}
</script>

<template>
  <section class="rp-card" aria-labelledby="execution-records-title">
    <div class="rp-card-h">
      <span id="execution-records-title">执行记录</span>
      <span class="rp-tag">{{ records.length }} 条</span>
    </div>
    <div class="rp-card-b">
      <form class="rp-form" @submit.prevent="submit">
        <div class="rp-form-heading">
          <strong>{{ formTitle }}</strong>
          <button v-if="editingId" type="button" class="rp-link-btn" @click="resetForm">取消编辑</button>
        </div>
        <div class="rp-field">
          <label for="execution-date">日期</label>
          <input id="execution-date" v-model="date" type="date" required :disabled="saving">
        </div>
        <div class="rp-field">
          <label for="execution-facts">事实记录</label>
          <textarea
            id="execution-facts"
            v-model="facts"
            rows="4"
            maxlength="2000"
            required
            :disabled="saving"
            placeholder="只记录实际发生的动作、时间和触发条件"
          ></textarea>
          <span class="rp-field-tip">{{ facts.length }} / 2000</span>
        </div>
        <fieldset class="rp-fieldset" :disabled="saving">
          <legend>关联指标</legend>
          <div class="rp-checks">
            <label v-for="metric in metricOptions" :key="metric" class="rp-check-pill">
              <input v-model="selectedMetrics" type="checkbox" :value="metric">
              <span>{{ metric }}</span>
            </label>
          </div>
        </fieldset>
        <p v-if="error" class="rp-form-error" role="alert">{{ error }}</p>
        <div class="rp-form-actions">
          <button type="submit" class="rp-primary-btn" :disabled="saving">
            {{ saving ? '保存中…' : editingId ? '保存修改' : '保存执行记录' }}
          </button>
        </div>
      </form>

      <div v-if="records.length" class="rp-record-list">
        <article v-for="record in records" :key="record.id" class="rp-record">
          <div class="rp-record-head">
            <strong>{{ record.date }}</strong>
            <div class="rp-record-actions">
              <button type="button" class="rp-link-btn" :disabled="saving" @click="editRecord(record)">编辑</button>
              <button type="button" class="rp-link-btn rp-danger-text" :disabled="saving" @click="removeRecord(record)">删除</button>
            </div>
          </div>
          <p class="rp-plain-text">{{ record.facts }}</p>
          <div v-if="record.metrics.length" class="rp-record-metrics">
            <span v-for="metric in record.metrics" :key="metric" class="rp-badge rp-badge-min">{{ metric }}</span>
          </div>
          <span v-else class="rp-muted">未关联指标</span>
        </article>
      </div>
      <div v-else class="rp-empty">还没有执行记录。填写第一条真实记录后，会同步保存到个人计划。</div>
    </div>
  </section>
</template>
