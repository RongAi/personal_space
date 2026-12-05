# Personal Space Web（前端骨架）

智能体应用 · Personal Space 的 Vue3 前端工程骨架，可独立编译构建。遵循《SSO 交付方案》架构卷 v1.2 与基线 HC-1/HC-2/HC-3 约束。

## 技术栈

- Vue `3.4.21` + Vite `4.5.3` + TypeScript `5.2.2`
- Pinia `2.1.7`（状态管理，AT 内存持有）
- Vue Router `4.3.0`（路由 + 登录守卫）
- Element Plus `2.6.2` + `@element-plus/icons-vue` `2.3.1`（UI，骨架阶段全量引入）
- axios `1.6.8`（业务 API 客户端）

> 依赖版本已锁定为兼容 **Node 14** 的范围。本机 Node `v14.18.1` / npm `6.14.15` 可正常 `npm install` + `npm run build`。

## 本地开发

```bash
# 安装依赖
npm install

# 启动开发服务器（端口 5173）
npm run dev

# 类型检查（独立脚本，不阻塞 build）
npm run type-check

# 生产构建（仅 vite build，不跑 vue-tsc）
npm run build

# 本地预览构建产物
npm run preview
```

开发服务器默认端口 `5173`。

## 开发代理（联调）

`vite.config.ts` 已配置开发代理：

| 前缀 | 目标 | 说明 |
|---|---|---|
| `/api` | `http://localhost:8080` | 业务后端（资源服务器） |
| `/oauth2` | `http://localhost:9000` | 认证中心 OIDC 端点（authorize / token / revoke …） |
| `/.well-known` | `http://localhost:9000` | OIDC 发现元数据（openid-configuration / jwks） |

生产（**B1 同站主选**）下，由 API 网关统一域名对外暴露上述路径，前端仍以相对路径调用，无需改动路径前缀；CORS 由网关统一处理，前端不直连后端。

## 环境变量

复制 `.env.example` 为对应环境文件并填写：

| 变量 | 说明 | 开发占位值 |
|---|---|---|
| `VITE_SSO_ISSUER` | OIDC Provider issuer | `http://localhost:9000` |
| `VITE_CLIENT_ID` | OIDC public client 标识 | `rp-portal` |

> `client_id` 是 public client 标识，非密钥，可暴露于前端；真正的 `client_secret` 不下发前端，由 PKCE(S256) 替代共享密钥保护授权码交换。

## 路由

| 路径 | 视图 | 说明 |
|---|---|---|
| `/login` | `LoginEntryPanel` | 登录入口（仅「前往登录」按钮，**无密码表单**，HC-1） |
| `/callback` | `AuthCallback` | OIDC 授权码回调：校验 state → PKCE 换 token → 存内存 → 清临时态 → 跳首页 |
| `/` | `Dashboard` | 工作台占位（需登录） |
| `/:pathMatch(.*)*` | `NotFound` | 404 |

全局守卫：未登录访问受保护路由 → 跳转 `/login`（带回跳地址）。

## Token 安全红线（务必遵守）

1. **Access Token 仅存内存**（Pinia store），页面刷新即丢失；**禁止**写入 `localStorage` / `sessionStorage` / `IndexedDB` / 可读 Cookie / URL。
2. **B1 主选下 Refresh Token 走 `HttpOnly + Secure + SameSite` Cookie**（认证中心域），脚本不可读，前端 store 不持有也无法持有 RT；刷新后由网关/认证中心凭 Cookie 静默续期。
3. **认证中心托管登录页（HC-1）**：业务 SPA 不渲染账号/密码表单，不出现 `type="password"` 输入，密码输入发生在认证中心域。
4. `state` / `nonce` / `code_verifier` 仅在「发起授权 → 回调校验」窗口内**一次性**存于 `sessionStorage`，回调完成后立即清除。
5. 强制 **PKCE(S256)**；public client 无 `client_secret`；授权码一次性使用。
6. 日志与前端埋点**脱敏**：禁止打印/上报 Token、code、code_verifier、密码；只记事件与耗时。

## 与网关 / SSO 联调

1. 启动认证中心（`:9000`）与业务后端（`:8080`），确保客户端 `rp-portal` 已注册，且 `redirect_uri` 白名单包含 `http://localhost:5173/callback`，`allowed_origins` 包含 `http://localhost:5173`。
2. `npm run dev` 访问 `http://localhost:5173` → 未登录自动跳 `/login` → 点「前往登录」→ 跳转认证中心 `/oauth2/authorize`（携带 PKCE）→ 认证中心托管页登录 → 回跳 `/callback?code=...&state=...` → 前端用 `code_verifier` 调 `/oauth2/token` 换 AT → AT 存内存 → 跳 `/`。
3. 业务请求经 `src/api/http.ts` 自动注入 `Authorization: Bearer <AT>`；`401` 自动清内存态并回登录页。

## Docker 构建

```bash
docker build -t personal-space-web .
docker run -p 80:80 personal-space-web
```

多阶段构建：`node:18-alpine` 构建产物 → `nginx:alpine` 托管静态文件，`EXPOSE 80`。

## 目录结构

```
web/
├── index.html
├── package.json
├── vite.config.ts
├── tsconfig.json / tsconfig.node.json
├── .env.development / .env.example / .env.production
├── Dockerfile
└── src/
    ├── main.ts
    ├── App.vue
    ├── styles.css
    ├── vite-env.d.ts
    ├── api/http.ts          # axios 实例 + 拦截器
    ├── config/index.ts      # SSO issuer / client_id 配置
    ├── router/index.ts      # 路由表 + 登录守卫
    ├── stores/auth.ts       # Pinia：AT 内存持有
    ├── utils/oidc.ts        # PKCE / state / nonce / JWT 解码
    ├── components/ErrorState.vue
    └── views/
        ├── LoginEntryPanel.vue
        ├── AuthCallback.vue
        ├── Dashboard.vue
        └── NotFound.vue
```
