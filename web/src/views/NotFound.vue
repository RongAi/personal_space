<script setup lang="ts">
import { useRouter } from 'vue-router'
import ErrorState from '@/components/ErrorState.vue'

const router = useRouter()

function goHome() {
  void router.replace('/')
}
</script>

<template>
  <ErrorState title="404" message="抱歉，你访问的页面不存在。" action-text="返回首页" @action="goHome" />
</template>
