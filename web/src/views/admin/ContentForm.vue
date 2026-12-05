<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import {
  createAdminContent,
  updateAdminContent,
  type ContentInput,
  type ContentItem,
  type ContentType,
} from '@/api/content'
import { contentTypeMeta, getErrorMessage } from './shared'

const props = defineProps<{
  type: ContentType
  content?: ContentItem
}>()

const emit = defineEmits<{
  cancel: []
  saved: [message: string]
}>()

const title = ref('')
const summary = ref('')
const body = ref('')
const extraValue = ref('')
const saving = ref(false)
const formError = ref('')

const meta = computed(() => contentTypeMeta[props.type])
const extraKey = computed(() => {
  if (props.type === 'BOOK') return 'author'
  if (props.type === 'QUOTE') return 'source'
  if (props.type === 'PLAN_TEMPLATE') return 'duration'
  return ''
})
const extraLabel = computed(() => {
  if (props.type === 'BOOK') return '作者（author）'
  if (props.type === 'QUOTE') return '来源（source）'
  if (props.type === 'PLAN_TEMPLATE') return '建议时长（duration，分钟）'
  return ''
})

function reset(): void {
  title.value = props.content?.title ?? ''
  summary.value = props.content?.summary ?? ''
  body.value = props.content?.body ?? ''
  const key = extraKey.value
  const value = key ? props.content?.extra?.[key] : ''
  extraValue.value = value === null || value === undefined ? '' : String(value)
  formError.value = ''
}

watch(() => props.content, reset, { immediate: true })

async function submit(): Promise<void> {
  if (!title.value.trim() || !body.value.trim()) {
    formError.value = '请填写标题和正文'
    return
  }

  const extra: Record<string, unknown> = { ...(props.content?.extra ?? {}) }
  const key = extraKey.value
  const rawExtra = extraValue.value.trim()
  if (key) {
    if (!rawExtra) {
      delete extra[key]
    } else if (props.type === 'PLAN_TEMPLATE') {
      const duration = Number(rawExtra)
      if (!Number.isFinite(duration) || duration <= 0) {
        formError.value = '建议时长必须是大于 0 的数字'
        return
      }
      extra[key] = duration
    } else {
      extra[key] = rawExtra
    }
  }

  const input: ContentInput = {
    type: props.type,
    title: title.value.trim(),
    summary: summary.value.trim(),
    body: body.value.trim(),
    extra,
    ...(props.content ? { version: props.content.version } : {}),
  }

  saving.value = true
  formError.value = ''
  try {
    if (props.content) {
      await updateAdminContent(props.content.id, input)
      emit('saved', '内容已更新，列表已刷新')
    } else {
      await createAdminContent(input)
      emit('saved', '内容已创建，列表已刷新')
    }
  } catch (error) {
    formError.value = getErrorMessage(error, '保存失败，请稍后重试')
  } finally {
    saving.value = false
  }
}
</script>

<template>
  <div class="modal-layer" @click.self="emit('cancel')">
    <section class="dialog content-form-dialog" role="dialog" aria-modal="true" :aria-label="content ? '编辑内容' : '新建内容'">
      <div class="dialog-h">
        <div>
          <h3>{{ content ? '编辑' : '新建' }}{{ meta.shortLabel }}</h3>
          <p>内容类型由当前栏目固定为 {{ type }}</p>
        </div>
        <button type="button" class="icon-button" aria-label="关闭" :disabled="saving" @click="emit('cancel')">×</button>
      </div>

      <form class="content-form" @submit.prevent="submit">
        <label class="form-field">
          <span>标题 <b aria-hidden="true">*</b></span>
          <input v-model="title" type="text" maxlength="120" required placeholder="请输入内容标题" :disabled="saving">
        </label>
        <label class="form-field">
          <span>摘要</span>
          <input v-model="summary" type="text" maxlength="500" placeholder="请输入简要摘要" :disabled="saving">
        </label>
        <label v-if="extraKey" class="form-field">
          <span>{{ extraLabel }}</span>
          <input
            v-if="type === 'PLAN_TEMPLATE'"
            v-model="extraValue"
            type="number"
            min="1"
            step="1"
            placeholder="例如：30"
            :disabled="saving"
          >
          <input
            v-else
            v-model="extraValue"
            type="text"
            maxlength="200"
            :placeholder="type === 'BOOK' ? '请输入作者' : '请输入来源'"
            :disabled="saving"
          >
        </label>
        <label class="form-field">
          <span>正文 <b aria-hidden="true">*</b></span>
          <textarea v-model="body" rows="12" required placeholder="请输入纯文本正文" :disabled="saving"></textarea>
        </label>

        <p v-if="formError" class="form-error" role="alert">{{ formError }}</p>
        <div class="dialog-actions">
          <button type="button" class="button button-secondary" :disabled="saving" @click="emit('cancel')">取消</button>
          <button type="submit" class="button button-primary" :disabled="saving">
            {{ saving ? '保存中…' : '保存' }}
          </button>
        </div>
      </form>
    </section>
  </div>
</template>
