<script setup lang="ts">
import { computed } from 'vue'
import { useRouter } from 'vue-router'
import { useAuthStore } from '@/stores/auth'

/**
 * 工作台占位页（骨架阶段）。
 * 二三步接入业务后端后，此处将加载 /api/v1/me 等真实数据。
 */
const router = useRouter()
const auth = useAuthStore()

const displayName = computed(
  () => auth.user?.name || auth.user?.preferred_username || auth.user?.sub || '用户',
)

function logout() {
  // 骨架阶段：仅清空前端内存态并回登录页；
  // 全局登出（SLO）后续对接认证中心 /connect/logout + 清理 HttpOnly Cookie。
  auth.clear()
  void router.replace('/signin')
}
</script>

<template>
  <div class="dashboard">
    <div class="container">
      <el-card shadow="never">
        <template #header>
          <div class="card-head">
            <span>工作台</span>
            <el-button size="small" @click="logout">退出登录</el-button>
          </div>
        </template>

        <h2>欢迎回来，{{ displayName }}</h2>
        <p class="muted">
          当前为前端骨架阶段，业务功能将在后续阶段接入。你已通过 OIDC 授权码 + PKCE 完成登录。
        </p>

        <el-descriptions :column="1" border size="small" class="desc">
          <el-descriptions-item label="租户 ID (tid)">
            {{ auth.tid || '—' }}
          </el-descriptions-item>
          <el-descriptions-item label="用户标识 (sub)">
            {{ auth.user?.sub || '—' }}
          </el-descriptions-item>
          <el-descriptions-item label="Access Token">
            <el-tag type="success" size="small">内存持有 (Pinia)</el-tag>
            <span class="muted inline-tip">（刷新页面即丢失，不持久化）</span>
          </el-descriptions-item>
        </el-descriptions>
      </el-card>
    </div>
  </div>
</template>

<style scoped>
.dashboard {
  padding: 24px;
}

.container {
  max-width: 960px;
  margin: 0 auto;
}

.card-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
  font-weight: 600;
}

h2 {
  margin: 0 0 8px;
  font-size: 20px;
}

.muted {
  color: #909399;
  font-size: 13px;
}

.inline-tip {
  margin-left: 8px;
}

.desc {
  margin-top: 16px;
}
</style>
