<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import {
  emptyProfile,
  exportProfileText,
  fetchProfile,
  fetchProfileOptions,
  resetProfile,
  saveProfile,
  type ProfileDerived,
  type ProfileFieldMeta,
  type ProfileOptions,
  type ProfilePayload,
  type ProfileSectionKey,
} from '@/api/profile'

type AnySection = Record<string, unknown>

const options = ref<ProfileOptions | null>(null)
const form = reactive<ProfilePayload>(emptyProfile())
const listDrafts = reactive<Record<string, string>>({})
const version = ref(0)
const derived = ref<ProfileDerived | null>(null)
const updatedAt = ref<string | null>(null)
const loading = ref(true)
const saving = ref(false)
const error = ref('')
const feedback = ref('')
const feedbackError = ref(false)
const summaryOpen = ref(false)
const summaryText = ref('')
const summaryLoading = ref(false)

const stageClass = computed(() => `stage-${(derived.value?.stage.code || 'UNKNOWN').toLowerCase()}`)

function sectionOf(key: ProfileSectionKey): AnySection {
  return form[key] as unknown as AnySection
}

function sectionScore(key: ProfileSectionKey): number {
  return derived.value?.completeness.sections[key] ?? 0
}

function readField(section: ProfileSectionKey, key: string): unknown {
  return sectionOf(section)[key]
}

function textOf(section: ProfileSectionKey, key: string): string {
  const value = readField(section, key)
  return typeof value === 'string' ? value : ''
}

function numberOf(section: ProfileSectionKey, key: string): number | null {
  const value = readField(section, key)
  return typeof value === 'number' ? value : null
}

function codesOf(section: ProfileSectionKey, key: string): string[] {
  const value = readField(section, key)
  return Array.isArray(value) ? (value as string[]) : []
}

function inputValue(event: Event): string {
  return (event.target as HTMLInputElement).value
}

function writeText(section: ProfileSectionKey, key: string, event: Event): void {
  sectionOf(section)[key] = inputValue(event)
}

function writeNumber(section: ProfileSectionKey, key: string, event: Event): void {
  const raw = inputValue(event)
  sectionOf(section)[key] = raw === '' ? null : Number(raw)
}

function hasCode(section: ProfileSectionKey, key: string, code: string): boolean {
  return codesOf(section, key).includes(code)
}

function toggleCode(section: ProfileSectionKey, key: string, code: string, maxItems: number): void {
  const current = codesOf(section, key).slice()
  const index = current.indexOf(code)
  if (index >= 0) {
    current.splice(index, 1)
  } else {
    if (current.length >= maxItems) {
      showFeedback(`该项最多选择 ${maxItems} 个`, true)
      return
    }
    current.push(code)
  }
  sectionOf(section)[key] = current
}

function draftKey(section: ProfileSectionKey, key: string): string {
  return `${section}.${key}`
}

function readDraft(section: ProfileSectionKey, key: string): string {
  return listDrafts[draftKey(section, key)] ?? ''
}

function writeDraft(section: ProfileSectionKey, key: string, event: Event): void {
  listDrafts[draftKey(section, key)] = inputValue(event)
}

function isWide(field: ProfileFieldMeta): boolean {
  return field.type === 'list' || (field.type === 'text' && (field.maxLength ?? 0) > 200)
}

function isLongText(field: ProfileFieldMeta): boolean {
  return field.type === 'text' && (field.maxLength ?? 0) > 200
}

function numberStep(field: ProfileFieldMeta): string {
  return field.key.toLowerCase().includes('hours') ? '0.5' : '1'
}

function optionsOf(field: ProfileFieldMeta) {
  return field.optionsKey ? (options.value?.enums[field.optionsKey] ?? []) : []
}

function levelLabel(level: string): string {
  return options.value?.riskLevels.find((item) => item.code === level)?.label ?? level
}

function riskClass(level: string): string {
  return `risk-${level.toLowerCase()}`
}

function showFeedback(message: string, isError = false): void {
  feedback.value = message
  feedbackError.value = isError
}

function errorMessage(cause: unknown, fallback: string): string {
  const response = (cause as { response?: { data?: { message?: string } } })?.response
  return response?.data?.message || fallback
}

function applyPayload(payload: ProfilePayload): void {
  Object.assign(form.situation, payload.situation)
  Object.assign(form.identity, payload.identity)
  Object.assign(form.runway, payload.runway)
  Object.assign(form.assets, payload.assets)
  Object.assign(form.goals, payload.goals)
  Object.assign(form.behavior, payload.behavior)
  for (const section of options.value?.sections ?? []) {
    for (const field of section.fields) {
      if (field.type === 'list') {
        const value = readField(section.key, field.key)
        listDrafts[draftKey(section.key, field.key)] = Array.isArray(value)
          ? (value as string[]).join('\n')
          : ''
      }
    }
  }
}

function buildPayload(): ProfilePayload {
  const payload = JSON.parse(JSON.stringify(form)) as ProfilePayload
  for (const section of options.value?.sections ?? []) {
    const target = payload[section.key] as unknown as AnySection
    for (const field of section.fields) {
      const value = target[field.key]
      if (field.type === 'text') {
        target[field.key] = typeof value === 'string' && value.trim() ? value.trim() : null
      } else if (field.type === 'enum') {
        target[field.key] = typeof value === 'string' && value ? value : null
      } else if (field.type === 'list') {
        const raw = listDrafts[draftKey(section.key, field.key)] ?? ''
        const items = Array.from(
          new Set(raw.split(/[\n,;，、]+/).map((item) => item.trim()).filter(Boolean)),
        )
        if (field.maxItems !== null && items.length > field.maxItems) {
          throw new Error(`「${field.label}」最多 ${field.maxItems} 项`)
        }
        target[field.key] = items
      }
    }
  }
  // 空白的联系人 / 指标在保存前剔除，避免产生空行
  payload.assets.contacts = payload.assets.contacts.filter(
    (item) => item.name?.trim() || item.relation?.trim() || item.note?.trim() || item.supportType,
  )
  payload.goals.targetMetrics = payload.goals.targetMetrics.filter(
    (item) => item.current?.trim() || item.target?.trim() || item.dimension,
  )
  return payload
}

async function load(): Promise<void> {
  loading.value = true
  error.value = ''
  try {
    const [opts, view] = await Promise.all([fetchProfileOptions(), fetchProfile()])
    options.value = opts
    version.value = view.version
    derived.value = view.derived
    updatedAt.value = view.updatedAt
    applyPayload(view.profile)
  } catch (cause) {
    error.value = errorMessage(cause, '我的现状加载失败，请稍后重试')
  } finally {
    loading.value = false
  }
}

async function save(): Promise<void> {
  saving.value = true
  showFeedback('')
  try {
    const view = await saveProfile(version.value, buildPayload())
    version.value = view.version
    derived.value = view.derived
    updatedAt.value = view.updatedAt
    applyPayload(view.profile)
    showFeedback('现状已保存，推导结果已更新')
  } catch (cause) {
    showFeedback(errorMessage(cause, '保存失败，请稍后重试'), true)
  } finally {
    saving.value = false
  }
}

async function reset(): Promise<void> {
  if (!window.confirm('确定清空「我的现状」全部内容吗？此操作不影响重启计划数据。')) {
    return
  }
  saving.value = true
  try {
    const view = await resetProfile()
    version.value = view.version
    derived.value = view.derived
    updatedAt.value = view.updatedAt
    applyPayload(view.profile)
    showFeedback('已清空，可重新填写')
  } catch (cause) {
    showFeedback(errorMessage(cause, '清空失败，请稍后重试'), true)
  } finally {
    saving.value = false
  }
}

async function openSummary(): Promise<void> {
  summaryLoading.value = true
  try {
    summaryText.value = await exportProfileText()
    summaryOpen.value = true
  } catch (cause) {
    showFeedback(errorMessage(cause, '摘要生成失败，请先保存后重试'), true)
  } finally {
    summaryLoading.value = false
  }
}

async function copySummary(): Promise<void> {
  try {
    await navigator.clipboard.writeText(summaryText.value)
    showFeedback('摘要已复制，可直接粘贴给大模型')
  } catch {
    showFeedback('浏览器未授权剪贴板，请在文本框中全选后手动复制', true)
  }
}

function selectAll(event: Event): void {
  ;(event.target as HTMLTextAreaElement).select()
}

function addContact(): void {
  if (form.assets.contacts.length >= 5) {
    showFeedback('联系人最多 5 位', true)
    return
  }
  form.assets.contacts.push({ name: '', relation: '', supportType: null, note: '' })
}

function addMetric(): void {
  if (form.goals.targetMetrics.length >= 8) {
    showFeedback('量化目标最多 8 项', true)
    return
  }
  form.goals.targetMetrics.push({ dimension: null, current: '', target: '', unit: '' })
}

onMounted(load)
</script>

<template>
  <div class="ms-page">
    <div v-if="loading" class="ms-card ms-state">正在加载我的现状…</div>
    <div v-else-if="error && !options" class="ms-card ms-state">
      <span>{{ error }}</span>
      <button type="button" class="ms-btn" @click="load">重新加载</button>
    </div>

    <template v-else-if="options">
      <section class="ms-card ms-summary">
        <div class="ms-summary-top">
          <div class="ms-score">
            <div class="ms-score-num">{{ derived?.completeness.total ?? 0 }}<small>%</small></div>
            <div class="ms-score-label">现状完整度</div>
          </div>
          <div class="ms-stage">
            <span class="ms-stage-badge" :class="stageClass">{{ derived?.stage.label || '待填写' }}</span>
            <p class="ms-stage-reason">{{ derived?.stage.reason }}</p>
          </div>
          <div class="ms-actions">
            <button type="button" class="ms-btn ms-btn-primary" :disabled="saving" @click="save">
              {{ saving ? '保存中…' : '保存现状' }}
            </button>
            <button type="button" class="ms-btn" :disabled="summaryLoading" @click="openSummary">
              {{ summaryLoading ? '生成中…' : '生成现状摘要' }}
            </button>
            <button type="button" class="ms-btn ms-btn-danger" :disabled="saving" @click="reset">清空重填</button>
          </div>
        </div>
        <div class="ms-section-scores">
          <div v-for="section in options.sections" :key="section.key" class="ms-mini">
            <span>{{ section.label }}</span>
            <div class="ms-mini-bar"><i :style="{ width: `${sectionScore(section.key)}%` }"></i></div>
            <b>{{ sectionScore(section.key) }}%</b>
          </div>
        </div>
      </section>

      <div v-if="feedback" class="ms-feedback" :class="{ 'is-error': feedbackError }" role="status">
        {{ feedback }}
      </div>

      <section v-if="derived" class="ms-card ms-insight">
        <div class="ms-first-step">
          <span class="ms-fs-tag">第一步建议</span>
          <b>{{ derived.firstStep.title }}</b>
          <p>{{ derived.firstStep.action }}</p>
        </div>
        <div v-if="derived.risks.length" class="ms-risks">
          <div
            v-for="risk in derived.risks"
            :key="`${risk.code}-${risk.level}`"
            class="ms-risk"
            :class="riskClass(risk.level)"
          >
            <span class="ms-risk-level">{{ levelLabel(risk.level) }}</span>
            <span class="ms-risk-label">{{ risk.label }}</span>
            <span class="ms-risk-msg">{{ risk.message }}</span>
          </div>
        </div>
        <div v-if="derived.missingRequired.length" class="ms-missing">
          <span class="ms-missing-title">待补充必答项（可分次填写，不影响保存）：</span>
          <span
            v-for="item in derived.missingRequired"
            :key="`${item.group}.${item.field}`"
            class="ms-missing-chip"
          >{{ item.label }}</span>
        </div>
        <div v-else class="ms-ready">必答项已齐全，可点击「生成现状摘要」交给大模型出方案。</div>
      </section>

      <section
        v-for="section in options.sections"
        :key="section.key"
        class="ms-card ms-section"
        :class="`tone-${section.key}`"
      >
        <div class="ms-sec-head">
          <h3>{{ section.label }}</h3>
          <span class="ms-sec-score">{{ sectionScore(section.key) }}%</span>
        </div>
        <div class="ms-grid">
          <template v-for="field in section.fields" :key="field.key">
            <div v-if="field.type === 'contact'" class="ms-field ms-wide">
              <label class="ms-label">{{ field.label }}</label>
              <div v-for="(contact, index) in form.assets.contacts" :key="index" class="ms-contact-row">
                <input v-model="contact.name" type="text" maxlength="60" placeholder="称呼">
                <input v-model="contact.relation" type="text" maxlength="60" placeholder="关系，如同学/前同事">
                <select v-model="contact.supportType">
                  <option :value="null">能提供什么</option>
                  <option
                    v-for="option in options.enums.supportType"
                    :key="option.code"
                    :value="option.code"
                  >{{ option.label }}</option>
                </select>
                <input v-model="contact.note" type="text" maxlength="120" placeholder="备注">
                <button type="button" class="ms-icon-btn" @click="form.assets.contacts.splice(index, 1)">×</button>
              </div>
              <button type="button" class="ms-btn ms-btn-small" @click="addContact">+ 添加联系人</button>
              <p class="ms-hint">写 3-5 个真能说上话的人，比“认识很多人”更有用。</p>
            </div>

            <div v-else-if="field.type === 'metric'" class="ms-field ms-wide">
              <label class="ms-label">{{ field.label }}</label>
              <div v-for="(metric, index) in form.goals.targetMetrics" :key="index" class="ms-contact-row">
                <select v-model="metric.dimension">
                  <option :value="null">维度</option>
                  <option
                    v-for="option in options.enums.metricDimension"
                    :key="option.code"
                    :value="option.code"
                  >{{ option.label }}</option>
                </select>
                <input v-model="metric.current" type="text" maxlength="60" placeholder="现状">
                <input v-model="metric.target" type="text" maxlength="60" placeholder="目标">
                <input v-model="metric.unit" type="text" maxlength="20" placeholder="单位">
                <button type="button" class="ms-icon-btn" @click="form.goals.targetMetrics.splice(index, 1)">×</button>
              </div>
              <button type="button" class="ms-btn ms-btn-small" @click="addMetric">+ 添加量化目标</button>
              <p class="ms-hint">例如：收入 · 8000 → 20000 · 元/月。</p>
            </div>

            <div v-else class="ms-field" :class="{ 'ms-wide': isWide(field) }">
              <label class="ms-label">
                {{ field.label }}<b v-if="field.required" class="ms-req">*</b>
              </label>

              <textarea
                v-if="isLongText(field)"
                rows="3"
                :maxlength="field.maxLength ?? 1000"
                :value="textOf(section.key, field.key)"
                placeholder="未填写"
                @input="writeText(section.key, field.key, $event)"
              ></textarea>

              <input
                v-else-if="field.type === 'text'"
                type="text"
                :maxlength="field.maxLength ?? 200"
                :value="textOf(section.key, field.key)"
                placeholder="未填写"
                @input="writeText(section.key, field.key, $event)"
              >

              <input
                v-else-if="field.type === 'number'"
                type="number"
                :min="field.min ?? 0"
                :max="field.max ?? undefined"
                :step="numberStep(field)"
                :value="numberOf(section.key, field.key)"
                placeholder="未填写"
                @input="writeNumber(section.key, field.key, $event)"
              >

              <select
                v-else-if="field.type === 'enum'"
                :value="textOf(section.key, field.key)"
                @change="writeText(section.key, field.key, $event)"
              >
                <option value="">未填写</option>
                <option v-for="option in optionsOf(field)" :key="option.code" :value="option.code">
                  {{ option.label }}
                </option>
              </select>

              <div v-else-if="field.type === 'multi'" class="ms-chips">
                <button
                  v-for="option in optionsOf(field)"
                  :key="option.code"
                  type="button"
                  class="ms-chip"
                  :class="{ on: hasCode(section.key, field.key, option.code) }"
                  @click="toggleCode(section.key, field.key, option.code, field.maxItems ?? 6)"
                >{{ option.label }}</button>
              </div>

              <textarea
                v-else-if="field.type === 'list'"
                rows="3"
                :value="readDraft(section.key, field.key)"
                placeholder="每行一项，也可用逗号分隔"
                @input="writeDraft(section.key, field.key, $event)"
              ></textarea>
            </div>
          </template>
        </div>
      </section>

      <div class="ms-footer-bar">
        <span>上次保存：{{ updatedAt || '尚未保存' }}</span>
        <button type="button" class="ms-btn ms-btn-primary" :disabled="saving" @click="save">
          {{ saving ? '保存中…' : '保存现状' }}
        </button>
      </div>

      <section v-if="summaryOpen" class="ms-card ms-summary-panel">
        <div class="ms-sec-head">
          <h3>现状摘要（可粘贴给大模型）</h3>
          <button type="button" class="ms-icon-btn" @click="summaryOpen = false">×</button>
        </div>
        <textarea readonly rows="18" :value="summaryText" @focus="selectAll"></textarea>
        <div class="ms-summary-actions">
          <button type="button" class="ms-btn ms-btn-primary" @click="copySummary">复制摘要</button>
          <span class="ms-hint">摘要来自最近一次保存的内容；如有改动请先保存。</span>
        </div>
      </section>
    </template>
  </div>
</template>

<style scoped>
.ms-page {
  display: flex;
  flex-direction: column;
  gap: 18px;
}

.ms-card {
  min-width: 0;
  border: 1px solid var(--border);
  border-radius: var(--radius);
  background: var(--card);
  box-shadow: var(--shadow);
}

.ms-state {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 22px;
  color: var(--ink-light);
}

.ms-summary {
  padding: 20px 22px;
}

.ms-summary-top {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 20px;
}

.ms-score-num {
  color: var(--accent);
  font-size: 38px;
  font-weight: 700;
  line-height: 1.1;
}

.ms-score-num small {
  margin-left: 2px;
  font-size: 16px;
  font-weight: 500;
}

.ms-score-label {
  margin-top: 4px;
  color: var(--ink-light);
  font-size: 12px;
}

.ms-stage {
  flex: 1;
  min-width: 240px;
}

.ms-stage-badge {
  display: inline-block;
  padding: 4px 14px;
  border-radius: 999px;
  color: #fff;
  background: #8a969b;
  font-size: 13px;
  font-weight: 600;
}

.ms-stage-badge.stage-stabilize { background: var(--dawn); }
.ms-stage-badge.stage-recover { background: var(--accent); }
.ms-stage-badge.stage-explore { background: var(--accent-2); }
.ms-stage-badge.stage-advance { background: var(--green); }

.ms-stage-reason {
  margin: 8px 0 0;
  color: var(--ink-light);
  font-size: 12.5px;
}

.ms-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.ms-section-scores {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 10px 18px;
  margin-top: 18px;
  padding-top: 16px;
  border-top: 1px solid var(--border);
}

.ms-mini {
  display: flex;
  align-items: center;
  gap: 8px;
  color: var(--ink-light);
  font-size: 12px;
}

.ms-mini-bar {
  flex: 1;
  height: 5px;
  overflow: hidden;
  border-radius: 999px;
  background: #edf1f0;
}

.ms-mini-bar i {
  display: block;
  height: 100%;
  border-radius: 999px;
  background: var(--accent-2);
  transition: width .3s;
}

.ms-mini b {
  min-width: 34px;
  color: var(--ink);
  text-align: right;
}

.ms-feedback {
  padding: 10px 16px;
  border: 1px solid rgba(47, 138, 95, .25);
  border-radius: 10px;
  color: var(--green);
  background: rgba(47, 138, 95, .08);
  font-size: 13px;
}

.ms-feedback.is-error {
  border-color: rgba(224, 102, 44, .3);
  color: var(--dawn);
  background: rgba(224, 102, 44, .08);
}

.ms-insight {
  padding: 18px 22px;
}

.ms-fs-tag {
  display: inline-block;
  margin-right: 8px;
  padding: 2px 10px;
  border-radius: 6px;
  color: var(--accent);
  background: rgba(79, 139, 160, .12);
  font-size: 11.5px;
}

.ms-first-step p {
  margin: 8px 0 0;
  color: var(--ink-light);
  font-size: 13px;
}

.ms-risks {
  display: flex;
  flex-direction: column;
  gap: 8px;
  margin-top: 14px;
}

.ms-risk {
  display: flex;
  align-items: baseline;
  gap: 8px;
  padding: 8px 12px;
  border-left: 3px solid var(--border);
  border-radius: 6px;
  background: #fafbfa;
  font-size: 12.5px;
}

.ms-risk-level {
  flex: none;
  font-weight: 700;
}

.ms-risk-label {
  flex: none;
  font-weight: 600;
}

.ms-risk-msg {
  color: var(--ink-light);
}

.ms-risk.risk-high { border-left-color: var(--dawn); }
.ms-risk.risk-high .ms-risk-level { color: var(--dawn); }
.ms-risk.risk-medium { border-left-color: var(--gold); }
.ms-risk.risk-medium .ms-risk-level { color: var(--gold); }
.ms-risk.risk-low { border-left-color: var(--accent-2); }
.ms-risk.risk-low .ms-risk-level { color: var(--accent-2); }

.ms-missing {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 6px;
  margin-top: 14px;
}

.ms-missing-title {
  color: var(--ink-light);
  font-size: 12px;
}

.ms-missing-chip {
  padding: 2px 10px;
  border: 1px dashed var(--border);
  border-radius: 999px;
  color: var(--ink-light);
  font-size: 11.5px;
}

.ms-ready {
  margin-top: 12px;
  color: var(--green);
  font-size: 12.5px;
}

.ms-section {
  padding: 18px 22px 20px;
  border-left: 4px solid var(--accent);
}

.ms-section.tone-situation { border-left-color: var(--dawn); }
.ms-section.tone-identity { border-left-color: var(--accent); }
.ms-section.tone-runway { border-left-color: var(--gold); }
.ms-section.tone-assets { border-left-color: var(--green); }
.ms-section.tone-goals { border-left-color: var(--accent-2); }
.ms-section.tone-behavior { border-left-color: #7c8b93; }

.ms-sec-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 14px;
}

.ms-sec-head h3 {
  margin: 0;
  font-size: 15px;
  letter-spacing: 1px;
}

.ms-sec-score {
  color: var(--ink-light);
  font-size: 12px;
}

.ms-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 14px 18px;
}

.ms-field {
  min-width: 0;
}

.ms-field.ms-wide {
  grid-column: 1 / -1;
}

.ms-label {
  display: block;
  margin-bottom: 6px;
  color: var(--ink);
  font-size: 12.5px;
  font-weight: 600;
}

.ms-req {
  margin-left: 4px;
  color: var(--dawn);
}

.ms-field input,
.ms-field select,
.ms-field textarea,
.ms-contact-row input,
.ms-contact-row select {
  width: 100%;
  padding: 8px 11px;
  border: 1px solid var(--border);
  border-radius: 8px;
  color: var(--ink);
  background: #fff;
  font-size: 13px;
}

.ms-field textarea {
  resize: vertical;
  line-height: 1.6;
}

.ms-field input:focus,
.ms-field select:focus,
.ms-field textarea:focus {
  border-color: var(--accent-2);
  outline: 2px solid rgba(79, 139, 160, .18);
  outline-offset: 0;
}

.ms-chips {
  display: flex;
  flex-wrap: wrap;
  gap: 7px;
}

.ms-chip {
  padding: 5px 12px;
  border: 1px solid var(--border);
  border-radius: 999px;
  color: var(--ink-light);
  background: #fff;
  font-size: 12px;
  transition: all .15s;
}

.ms-chip.on {
  border-color: rgba(46, 85, 97, .4);
  color: var(--accent);
  background: rgba(79, 139, 160, .12);
  font-weight: 600;
}

.ms-contact-row {
  display: grid;
  grid-template-columns: 1fr 1.2fr 1fr 1.4fr 32px;
  gap: 8px;
  margin-bottom: 8px;
}

.ms-icon-btn {
  border: 0;
  border-radius: 8px;
  color: var(--ink-light);
  background: #f0f3f2;
  font-size: 16px;
  line-height: 1;
}

.ms-icon-btn:hover {
  color: var(--dawn);
  background: rgba(224, 102, 44, .1);
}

.ms-btn {
  padding: 8px 16px;
  border: 1px solid var(--border);
  border-radius: 9px;
  color: var(--ink);
  background: #fff;
  font-size: 13px;
  font-weight: 600;
}

.ms-btn:hover:not(:disabled) {
  border-color: var(--accent-2);
}

.ms-btn-primary {
  border-color: transparent;
  color: #fff;
  background: var(--accent);
}

.ms-btn-primary:hover:not(:disabled) {
  background: var(--accent-2);
}

.ms-btn-danger {
  color: var(--dawn);
}

.ms-btn-small {
  padding: 5px 12px;
  font-size: 12px;
}

.ms-hint {
  margin: 8px 0 0;
  color: var(--ink-light);
  font-size: 11.5px;
}

.ms-footer-bar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 12px 18px;
  border: 1px solid var(--border);
  border-radius: var(--radius);
  background: #fff;
  color: var(--ink-light);
  font-size: 12.5px;
}

.ms-summary-panel {
  padding: 18px 22px;
}

.ms-summary-panel textarea {
  width: 100%;
  padding: 12px;
  border: 1px solid var(--border);
  border-radius: 10px;
  background: #fafbfa;
  font-family: inherit;
  font-size: 12.5px;
  line-height: 1.8;
}

.ms-summary-actions {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-top: 10px;
}

@media (max-width: 900px) {
  .ms-grid {
    grid-template-columns: minmax(0, 1fr);
  }

  .ms-section-scores {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }

  .ms-contact-row {
    grid-template-columns: 1fr 1fr;
  }
}
</style>
