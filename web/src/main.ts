import { createApp } from 'vue'
import { createPinia } from 'pinia'
import ElementPlus from 'element-plus'
import 'element-plus/dist/index.css'

import App from './App.vue'
import router from './router'
import { perm } from './directives/perm'
import './styles.css'

const app = createApp(App)

// Pinia 先于 Router 安装，确保路由守卫内可读取 auth store
app.use(createPinia())
app.use(router)
// 骨架阶段全量引入 Element Plus；后续按需替换为自动导入以减小产物体积
app.use(ElementPlus)
app.directive('perm', perm)

app.mount('#app')
