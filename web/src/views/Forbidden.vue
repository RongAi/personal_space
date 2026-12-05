<script setup lang="ts">
import { useRouter } from 'vue-router'

const router = useRouter()
</script>

<template>
  <main class="forbidden-page">
    <section class="forbidden-card">
      <span class="code">403</span>
      <h1>当前账号没有管理权限</h1>
      <p>你的个人计划和投稿不受影响。如需管理内容，请使用管理员账号登录。</p>
      <button type="button" @click="router.replace('/portal')">返回我的执行台</button>
    </section>
  </main>
</template>

<style scoped>
.forbidden-page {
  min-height: 100vh;
  display: grid;
  place-items: center;
  padding: 24px;
  background: #f4f6f5;
  color: #232a2e;
}
.forbidden-card {
  width: min(520px, 100%);
  padding: 42px;
  text-align: center;
  background: #fff;
  border: 1px solid #dde4e3;
  border-radius: 14px;
  box-shadow: 0 6px 24px rgba(30, 50, 58, .1);
}
.code { color: #e0662c; font-size: 48px; font-weight: 700; letter-spacing: 4px; }
h1 { margin: 12px 0; font-size: 22px; }
p { color: #6c7a80; line-height: 1.8; }
button {
  margin-top: 20px;
  padding: 10px 22px;
  border: 0;
  border-radius: 9px;
  color: #fff;
  background: #2e5561;
  cursor: pointer;
}
</style>
