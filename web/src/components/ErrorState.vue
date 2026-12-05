<script setup lang="ts">
/**
 * 统一错误态组件（回调失败 / 会话过期 / 404 等场景复用）。
 * 仅展示文案与可选操作按钮，不回显任何敏感信息（Token / 堆栈 / 内部主机名）。
 */
defineProps<{
  title?: string
  message?: string
  actionText?: string
}>()

const emit = defineEmits<{
  (e: 'action'): void
}>()
</script>

<template>
  <div class="error-state">
    <el-result icon="warning" :title="title || '出错了'" :sub-title="message || '请稍后重试'">
      <template #extra>
        <el-button v-if="actionText" type="primary" @click="emit('action')">
          {{ actionText }}
        </el-button>
      </template>
    </el-result>
  </div>
</template>

<style scoped>
.error-state {
  display: flex;
  align-items: center;
  justify-content: center;
  min-height: calc(100vh - 56px);
  padding: 24px;
}
</style>
