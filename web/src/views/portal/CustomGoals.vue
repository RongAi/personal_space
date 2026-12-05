<script setup lang="ts">
import { computed, ref } from 'vue'
import type { CustomGoal, PersistCollection } from './types'
import { todayISO } from './types'

const props = defineProps<{
  goals: CustomGoal[]
  saving: boolean
  persist: PersistCollection<CustomGoal>
}>()

const editingId = ref<string | null>(null)
const title = ref('')
const targetDate = ref(todayISO())
const description = ref('')
const error = ref('')
const formTitle = computed(() => (editingId.value ? '编辑自定义目标' : '新增自定义目标'))

function resetForm(): void {
  editingId.value = null
  title.value = ''
  targetDate.value = todayISO()
  description.value = ''
  error.value = ''
}

function editGoal(goal: CustomGoal): void {
  editingId.value = goal.id
  title.value = goal.title
  targetDate.value = goal.targetDate
  description.value = goal.description
  error.value = ''
}

async function submit(): Promise<void> {
  const name = title.value.trim()
  if (!name || !targetDate.value) {
    error.value = '请填写目标标题和目标日期。'
    return
  }
  if (name.length > 120 || description.value.length > 1000) {
    error.value = '标题不能超过 120 字，说明不能超过 1000 字。'
    return
  }
  error.value = ''
  const now = new Date().toISOString()
  let next: CustomGoal[]
  if (editingId.value) {
    next = props.goals.map((goal) =>
      goal.id === editingId.value
        ? {
            ...goal,
            title: name,
            targetDate: targetDate.value,
            description: description.value.trim(),
            updatedAt: now,
          }
        : goal,
    )
  } else {
    next = [
      {
        id: crypto.randomUUID(),
        title: name,
        targetDate: targetDate.value,
        description: description.value.trim(),
        completed: false,
        createdAt: now,
        updatedAt: now,
      },
      ...props.goals,
    ]
  }
  if (await props.persist(next)) resetForm()
  else error.value = '保存失败，请稍后重试。'
}

async function toggleGoal(goal: CustomGoal, event: Event): Promise<void> {
  const input = event.target as HTMLInputElement
  const completed = input.checked
  error.value = ''
  const now = new Date().toISOString()
  const next = props.goals.map((item) =>
    item.id === goal.id
      ? {
          ...item,
          completed,
          completedAt: completed ? now : undefined,
          updatedAt: now,
        }
      : item,
  )
  if (!(await props.persist(next))) {
    input.checked = goal.completed
    error.value = '完成状态保存失败，请重试。'
  }
}

async function removeGoal(goal: CustomGoal): Promise<void> {
  if (!window.confirm(`确定删除目标“${goal.title}”吗？`)) return
  error.value = ''
  if (await props.persist(props.goals.filter((item) => item.id !== goal.id))) {
    if (editingId.value === goal.id) resetForm()
  } else {
    error.value = '删除失败，请稍后重试。'
  }
}
</script>

<template>
  <section class="rp-card" aria-labelledby="custom-goals-title">
    <div class="rp-card-h">
      <span id="custom-goals-title">我的自定义目标</span>
      <span class="rp-tag">{{ goals.filter((goal) => goal.completed).length }} / {{ goals.length }} 已完成</span>
    </div>
    <div class="rp-card-b">
      <form class="rp-form" @submit.prevent="submit">
        <div class="rp-form-heading">
          <strong>{{ formTitle }}</strong>
          <button v-if="editingId" type="button" class="rp-link-btn" @click="resetForm">取消编辑</button>
        </div>
        <div class="rp-form-grid">
          <div class="rp-field">
            <label for="custom-goal-title">目标标题</label>
            <input id="custom-goal-title" v-model="title" type="text" maxlength="120" required :disabled="saving" placeholder="写一个可验收的目标">
          </div>
          <div class="rp-field">
            <label for="custom-goal-date">目标日期</label>
            <input id="custom-goal-date" v-model="targetDate" type="date" required :disabled="saving">
          </div>
        </div>
        <div class="rp-field">
          <label for="custom-goal-description">说明</label>
          <textarea id="custom-goal-description" v-model="description" rows="3" maxlength="1000" :disabled="saving" placeholder="补充验收标准或降级方案"></textarea>
          <span class="rp-field-tip">{{ description.length }} / 1000</span>
        </div>
        <p v-if="error" class="rp-form-error" role="alert">{{ error }}</p>
        <div class="rp-form-actions">
          <button type="submit" class="rp-primary-btn" :disabled="saving">
            {{ saving ? '保存中…' : editingId ? '保存修改' : '添加目标' }}
          </button>
        </div>
      </form>

      <div v-if="goals.length" class="rp-goal-list">
        <article v-for="goal in goals" :key="goal.id" class="rp-goal" :class="{ 'is-done': goal.completed }">
          <label class="rp-goal-check">
            <input type="checkbox" :checked="goal.completed" :disabled="saving" @change="toggleGoal(goal, $event)">
            <span>{{ goal.completed ? '已完成' : '标记完成' }}</span>
          </label>
          <div class="rp-goal-content">
            <strong>{{ goal.title }}</strong>
            <span class="rp-muted">目标日期：{{ goal.targetDate }}</span>
            <p v-if="goal.description" class="rp-plain-text">{{ goal.description }}</p>
          </div>
          <div class="rp-record-actions">
            <button type="button" class="rp-link-btn" :disabled="saving" @click="editGoal(goal)">编辑</button>
            <button type="button" class="rp-link-btn rp-danger-text" :disabled="saving" @click="removeGoal(goal)">删除</button>
          </div>
        </article>
      </div>
      <div v-else class="rp-empty">还没有自定义目标。原有 3 / 6 / 12 月阶段计划会继续显示在下方。</div>
    </div>
  </section>
</template>
