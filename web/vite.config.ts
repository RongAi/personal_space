import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'
import { fileURLToPath, URL } from 'node:url'

// https://vitejs.dev/config/
export default defineConfig({
  plugins: [vue()],
  resolve: {
    alias: {
      '@': fileURLToPath(new URL('./src', import.meta.url)),
    },
  },
  server: {
    port: 5173,
    // 开发期联调代理：
    //  - /api        → 业务后端（资源服务器），默认 8080
    //  - /oauth2     → 认证中心 OIDC 端点（authorize / token / revoke ...）
    //  - /.well-known → 认证中心 OIDC 发现元数据（openid-configuration / jwks）
    // 生产（B1 同站主选）下由网关统一域名对外暴露，前端仍以相对路径调用，
    // 无需改动这里的路径前缀；跨域 / CORS 由网关统一处理，前端不直连后端。
    proxy: {
      '/api': {
        target: 'http://localhost:8080',
        changeOrigin: true,
      },
      '/oauth2': {
        target: 'http://localhost:9000',
        changeOrigin: true,
      },
      '/.well-known': {
        target: 'http://localhost:9000',
        changeOrigin: true,
      },
    },
  },
  build: {
    target: 'es2020',
    sourcemap: false,
  },
})
