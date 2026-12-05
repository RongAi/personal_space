<script setup lang="ts">
import { computed } from 'vue'

const props = defineProps<{
  page: number
  size: number
  total: number
  disabled?: boolean
}>()

const emit = defineEmits<{
  change: [page: number]
}>()

const pageCount = computed(() => Math.max(1, Math.ceil(props.total / props.size)))
const rangeStart = computed(() => (props.total === 0 ? 0 : (props.page - 1) * props.size + 1))
const rangeEnd = computed(() => Math.min(props.page * props.size, props.total))
</script>

<template>
  <nav v-if="total > 0" class="pagination" aria-label="分页">
    <span class="pagination-range">{{ rangeStart }}–{{ rangeEnd }} / 共 {{ total }} 条</span>
    <div class="pagination-actions">
      <button
        type="button"
        class="button button-secondary button-small"
        :disabled="disabled || page <= 1"
        @click="emit('change', page - 1)"
      >
        上一页
      </button>
      <span>第 {{ page }} / {{ pageCount }} 页</span>
      <button
        type="button"
        class="button button-secondary button-small"
        :disabled="disabled || page >= pageCount"
        @click="emit('change', page + 1)"
      >
        下一页
      </button>
    </div>
  </nav>
</template>
