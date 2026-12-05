import axios, { AxiosError, type AxiosResponse } from 'axios'
import { ElMessage } from 'element-plus'
import { useAuthStore } from '@/stores/auth'

/**
 * 业务 API axios 实例（baseURL = /api，经网关联调）。
 *  - 请求拦截：从内存 auth store 取 AT 注入 Authorization: Bearer。
 *  - 响应拦截：401 清内存态并跳登录；403/404 统一错误提示。
 *
 * 注意：AT 仅从内存读取，不做任何持久化；401 时内存态清空即视为未登录。
 */
const http = axios.create({
  baseURL: '/api',
  timeout: 15000,
})

http.interceptors.request.use(
  (config) => {
    const auth = useAuthStore()
    if (auth.accessToken) {
      config.headers.Authorization = `Bearer ${auth.accessToken}`
    }
    return config
  },
  (error) => Promise.reject(error),
)

// 延迟引入 router，避免与视图层形成循环依赖
async function redirectToLogin() {
  const { default: router } = await import('@/router')
  const current = router.currentRoute.value.fullPath
  await router.replace({ path: '/signin', query: { redirect: current } })
}

http.interceptors.response.use(
  (response: AxiosResponse) => response,
  (error: AxiosError<{ message?: string }>) => {
    const status = error.response?.status
    const message = error.response?.data?.message || error.message

    if (status === 401) {
      const auth = useAuthStore()
      auth.clear()
      ElMessage.error('登录已过期，请重新登录')
      void redirectToLogin()
    } else if (status === 403) {
      ElMessage.error('没有权限执行该操作')
    } else if (status === 404) {
      ElMessage.error('请求的资源不存在')
    } else {
      ElMessage.error(message || '请求异常，请稍后重试')
    }
    return Promise.reject(error)
  },
)

export default http
