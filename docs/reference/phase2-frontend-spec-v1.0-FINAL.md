# 前端体验工程设计卷 v1.0 · FINAL（② 前后端分离页面 · 定稿）

> 作者：颜可心（前端体验工程师）｜Phase 2 收口定稿｜主理人：高屋建（team-lead）
> **效力**：本文件为 **Phase 4 汇编唯一前端侧输入**，取代此前 `SSO-Frontend-v1.0.md`（初稿，作废，不得混用）。
> 交付性质：**三步全量设计文档**，非实现上线（基线 §0 Q-02）；本期不产出可运行代码。
> 输入优先级：`phase1-baseline.md` 全文（含 **§13 架构卷 v1.2 定稿增量**、**§14 收口裁决增量**，优先级最高）> `SSO-Architecture-v1.2-FINAL.md` 正式原文（§4.1 / §4.4 / §4.6 / §4.7 / §4.8 / §6 / §7.1）。凡冲突以基线为准；成员卷内残留的「待裁决 / 请核对」语句按基线 §14 视为**已关闭**，本卷统一收敛为【待确认】登记项。
> 数字纪律：所有版本、时长、体积、阈值、比例、断点、百分比均为**假设前提**，一律标【待确认】，不构成承诺。
> 边界纪律：不写后端实现、不写建表 DDL、不写部署脚本；端点只描述**前端如何消费正式契约**；不新增需求；不与其他成员直连，信息流经主理人中转。
> 安全红线：AT 仅浏览器内存，禁止 `localStorage` / `sessionStorage` / `IndexedDB` / 可读 Cookie / URL；RT = opaque，按 Q-18 分支条件式（B1 主选 / B2 降级 / B3 本期不做）；强制 PKCE S256，禁 implicit 与 ROPC；**前端不实现鉴权判定**（fail-closed，判定归后端）；预留扩展点 ≠ 本期实现（MFA / 多语言仅框架位）。

---

## 0. 定稿说明与冻结增量承接核对

### 0.1 本卷定位

| 输入 | 承接方式 |
|---|---|
| 用户拍板 Vue3（Vite + TS + Pinia + Vue Router + 组件库自选） | §1 选型表逐项落地，每项含被否决备选 |
| OIDC + 自建账号中心、授权码 + PKCE S256、JWT AT + opaque RT 轮换 | §7 全流程时序 + §9 安全落地 |
| 公网多租户 SaaS，角色 R1/R2/R3 + RP 系统角色 | §2 信息架构 + §3 页面清单 + §5 守卫（UX 层） |
| **认证中心托管登录页**（基线 §13.2） | §2 / §3 / §4 / §5 / §7 / §11 全面改写 SPA 侧边界 |
| **正式端点契约**（基线 §13.3） | §10 一律用正式路径，禁止沿用 §8 简写索引 |
| **Token 形态定稿**（基线 §13.4） | §6 / §7.2 重写 |
| **网关统一 CORS**（基线 §13.8） | §9.3 前端不自行设计 CORS |
| **Q-18 / B2 技术澄清**（基线 §13.7，D-5 关闭） | §7.3 B1/B2 对照表重写，J-3 不删、指标不降级 |
| **B2 补偿控制 11 项**（基线 §13.7 B-1） | §9.5 逐条落地，安全评审批准为 gate |
| **基线 §14 五条裁决** | §8.2（C-1 语义三分）、§12（C-2~C-5）对齐 |
| Must 页面 US-17/18/21/22/23/24；Should US-19/20 | §3 标注 Must/Should |
| 不白屏、不裸错误码、会话过期保留 return_to 与未提交上下文（US-24） | §8 错误映射 + 上下文快照 |
| RUM 体验埋点 vs 服务端 L1 安全审计分两层、不重复采集、不承载凭据 | §11.5 |
| 指标：登录 P95 / 免登 P95 / 静默刷新成功率 / 刷新期间失败率 | §11.4，全部【待确认】 |
| 智能体仅预留边界、本期零模型调用 | §12 |

### 0.2 冻结增量逐条核对表（收口指令 6 项 + 基线 §13/§14 相关项）

| # | 冻结项 | 出处 | 本卷落点 | 状态 |
|---|---|---|---|---|
| 1 | **认证中心托管登录页**：密码输入在认证中心域，业务 SPA 不自建登录表单直传密码；SPA「统一登录页」= 登录入口/跳转发起 + 回调页 + 错误页；品牌化/自定义登录域【待确认】 | 基线 §13.2、架构卷 §4.1/§4.4 | §2.2 边界声明、§3.1 P-01/P-03/P-04/P-11 语义修正、§3.2 线框重写、§4.1 认证专用组件去密码表单、§7.1 时序图、§11.5 RUM 可观测边界 | **已吸收** |
| 2 | **正式端点契约一律用基线 §13.3**，禁止沿用 §8 简写索引 | 基线 §13.3、架构卷 §6 | §10.1 端点表全量替换；§5 / §8 / §10.3 Mock 桩同步 | **已吸收** |
| 3 | **Token 形态**：AT=JWT 15min 仅内存；id_token 5min 前端校验 nonce/iss/aud/exp 后丢弃、不用于 API 鉴权；RT=opaque（非 JWT），B1 HttpOnly+Secure+SameSite=Lax Cookie / B2 前端内存；不放角色进 AT；跨租户 404 而非 403 | 基线 §13.4/§13.6、架构卷 §4.2 | §6.1 / §7.2 / §8.1 / §8.2 | **已吸收** |
| 4 | **CORS 由网关统一处理**（精确 origin 白名单、禁 `*`、`Allow-Credentials` 时回显具体 origin、后端不下放）；前端不各自配置，只按约束设置 `withCredentials` | 基线 §13.8、架构卷 §4.6/§6 | §9.3 重写为「前端仅遵守，不设计」 | **已吸收** |
| 5 | **Q-18/B2 技术澄清**：`/oauth2/authorize` 是跨站顶级导航 GET，`SameSite=Lax` SSO Cookie 仍携带 → J-3 跨应用免登在 B2 下依然成立；受限的是 iframe `check_session_iframe` 与 `/token` 的 fetch 凭据请求（影响 J-4 静默刷新）；**S-2 ≥99.9% / S-3 P95 ≤2s 仍按原值判定**（待 Q-18 冻结）、不标「待重新定义」、不降级、J-3 不删；`iframe + prompt=none` 不可作跨站解药，但**跨站顶级导航的 `prompt=none` 可用** | 基线 §13.7、架构卷 §4.4/§4.6 | §5.2 / §7.3 对照表 / §11.4 / §13.1 | **已吸收** |
| 6 | **B2 补偿控制 11 项**作为条件式验收 + 「安全评审批准」为 gate；B2 下**撤回**「脚本读取不到认证令牌」AC，改为「认证令牌不得落持久化/可读存储 + 补偿控制齐备 + 安全评审批准」；登记残余风险「XSS 可窃取内存态 RT」 | 基线 §13.7 B-1/§6 US-11、架构卷 §4.6 | §9.5 全 11 项 + §7.3 + §13.3 | **已吸收** |
| 7 | 安全响应头 HSTS / CSP / `X-Content-Type-Options` / `Referrer-Policy: no-referrer` / `Permissions-Policy` | 基线 §13.8、架构卷 §4.6/§7.1 | §9.1 | **已吸收** |
| 8 | 组件库仍【待确认】自选；Vue3+Vite+TS+Pinia+Vue Router 既定；React/Next.js、Vue2、jQuery 多页已否决 | 主理人增量、基线 §13.1 | §1 #1/#6 | **已吸收** |
| 9 | 基线 §14 C-1：`401` 未认证 / `403` **仅限本租户内** scope 或权限不足 / `429` 配额 / `404` **专用于伪造或越权指向他租户 tid 或跨租户资源** / `504` 网关超时 | 基线 §14.1 | §8.2 语义三分 | **已吸收** |
| 10 | 基线 §14 C-2~C-5：AI 边界「存量业务请求 vs 新发起 AI 调用」区分、`ai_*` L2 演进预留命名、T1/T2 唯一硬触发、本期零模型调用零编排 | 基线 §14.1/§14.2 | §12 | **已吸收** |
| 11 | 初稿 §14「8 个待裁决疑问」 | 基线 §14 | 全部关闭：已裁决项并入正文，其余收敛为 §13.2【待确认】登记项，**不再作为待裁决往返** | **已关闭** |

---

## 1. 前端技术选型表（定稿）

> 版本建议统一原则：**锁定主版本 + 次版本由 lockfile 冻结，禁止浮动大版本**；具体版本号一律【待确认】（以立项时依赖审计与 CSP/SRI / Trusted Types 兼容性验证结果为准）。

| # | 制品 | 选型 | 版本建议 | 理由 | 被否决备选及理由 |
|---|---|---|---|---|---|
| 1 | 框架 / 运行时 | **Vue 3（Composition API + `<script setup>`）** | 3.5.x【待确认】 | 用户已拍板、基线 §13.1 既定；组合式 API 便于把 PKCE、single-flight、五态封装为可测试 composable；TS 推断满足契约型 DTO | **React / Next.js**：用户已拍板 Vue3，改选属越权；Next.js 引入 SSR/Node 渲染层与 Token 服务端驻留，与「AT 仅浏览器内存」「本期无 BFF」相悖。**Vue 2**：已 EOL，组合式 API / TS 支持弱。**jQuery 多页 / MPA**：页面跳转打断 SPA 内存态，会话需反复恢复。**以 Options API 为主**：大型控制台逻辑复用与类型推断差 |
| 2 | 构建工具 | **Vite** | 6.x【待确认】 | 冷启动/HMR 快；原生 ESM；`import.meta.env` 构建期注入非敏感配置；按路由 code-splitting 与产物 hash 化开箱即用；与 Vitest 同源 | **Webpack 5 / Vue CLI**：配置重、冷启动慢，Vue CLI 已停止维护。**单文件内联打包**：无法 CDN 长缓存、体积失控 |
| 3 | 语言 / 类型 | **TypeScript strict** | 5.x【待确认】 | 端点 DTO、错误码联合类型、Token/事务态类型在 M0 契约冻结后静态校验，直接降低 ②∥③ 并行返工（RK-07） | **纯 JavaScript**：契约字段漂移只能运行时发现。**TS 但关闭 strict**：等于放弃主要收益 |
| 4 | 状态管理 | **Pinia** | 2.x / 3.x【待确认】 | 模块化 store 便于划清「内存态 / 绝不持久化」边界；DevTools 可控（生产禁用）；无 mutations 样板；架构卷 §4.6 明确「AT 仅浏览器内存（Pinia）」 | **Vuex 4**：官方已弃用、TS 推断弱。**纯 `provide/inject` + `reactive`**：跨页面会话态缺订阅与调试能力，single-flight 难落 |
| 5 | 路由 | **Vue Router 4** | 4.x【待确认】 | 守卫链、路由懒加载、滚动/焦点复位、`meta` 标注公开页与角色提示，正是 §5 所需 | **自研 hash 路由**：守卫/懒加载/return_to 全需自造。**无路由单页多视图**：会话过期与返回地址难管理 |
| 6 | 组件库 | **推荐 Element Plus，最终自选【待确认】**（由主理人/UI 规范冻结；本卷仅给倾向与 CSP 约束） | 2.x【待确认】 | 桌面控制台组件最全（Table 虚拟滚动 / Form / Descriptions / Tree / DatePicker / Message）；主题基于 CSS 变量，便于 §4.3 设计令牌映射；样式为**静态 CSS**，与严格 CSP `style-src 'self'` 相容 | **Ant Design Vue 4.x**：包体积更大，主题走 Less 变量链路长，运行时动态样式注入需 nonce 分发，增加 CSP 面。**Naive UI 2.x**：TS 优秀但为 **CSS-in-JS 运行时注入样式**，严格 CSP 下需 `unsafe-inline` 或逐响应 nonce，与基线 §13.7 B-1「CSP 严格化」硬约束冲突。**无组件库纯自研**：五态与无障碍一致性无法保障、工期失控 |
| 7 | 样式与令牌载体 | **原生 CSS 变量 + SCSS/PostCSS，组件库按需引入** | —【待确认】 | 令牌集中、可被主题覆盖；静态产物可 SRI；不引入运行时样式注入（Trusted Types 友好） | **CSS-in-JS 运行时**：同上，CSP / Trusted Types 冲突。**原子类方案全量引入**：与令牌双轨、控制台可读性下降【待确认】 |
| 8 | HTTP 客户端 | **Axios + 自研拦截器层**（重试 / single-flight / 重放队列 / 错误归一化 / `X-Request-Id` 注入） | 1.x【待确认】 | 拦截器是 §6 并发刷新合并与重放队列的落点；超时、取消（AbortController）、自动 JSON 开箱即用；`withCredentials` 可按 B1/B2 分支配置 | **原生 fetch**：无拦截器、无超时、无取消，重试队列需整套自造。**ky / ofetch**：浏览器侧并发刷新编排不如 Axios 直白 |
| 9 | OIDC 客户端 | **自研轻量 OIDC 适配层**（Web Crypto API PKCE + state/nonce + token/refresh/logout 编排，约百行级） | — | ① 强制「AT 仅写 Pinia 内存」；② 只把**授权事务态**（verifier/state/nonce/return_to）一次性存 `sessionStorage` 并在消费后立即删除，绝不含任何 Token；③ 可禁用 iframe 静默认证；④ 与 single-flight、埋点、错误映射同层可控可审计；⑤ 凭据表单归认证中心托管，SPA 无需承担凭据提交逻辑 | **oidc-client-ts（主否决）**：`UserManager` 默认把含 `access_token` 的 user 对象写入 `WebStorageStateStore`，直接违反「AT 不落盘」；`signinRedirectCallback` 依赖跨 302 导航后仍可读的事务态，改纯内存 store 则回调必失败；自动 `silent renew` 依赖 iframe / `check_session_iframe`，基线 §13.7 已排除其跨站有效性。**AppAuth-JS**：面向原生/Node，浏览器适配弱。**完全裸写无封装**：PKCE/state/nonce 校验分散易漏 |
| 10 | 契约 Mock | **MSW + OpenAPI 生成 TS 类型** | 2.x【待确认】 | 浏览器侧拦截、业务代码零侵入；`VITE_MOCK` 开关；M0 冻结的行为级契约（端点 + 错误码 + Token 声明 + 状态转换 + SLO 广播格式 + 时序）生成类型与 mock 响应做 schema 校验，支撑 ②∥③ 并行（基线 §13.1 Q-01 最终口径） | **手写 axios adapter mock**：与真实请求路径分叉、难覆盖 302 与 Cookie 语义。**直接连未完成的后端**：违背并行前提 |
| 11 | 单元 / 组件测试 | **Vitest + @vue/test-utils** | 2.x/3.x【待确认】 | 与 Vite 同源、ESM 原生、快；可对 PKCE、错误映射、single-flight、脱敏白名单做纯函数断言 | **Jest**：Vite/ESM 适配需 babel 转换、慢。**纯手工回归**：五态与双分支不可控 |
| 12 | E2E 测试 | **Playwright** | 1.x【待确认】 | 多标签/多上下文、网络拦截、跨站多 RP、慢响应与 401 注入最贴合 SSO；可跑 B1/B2 双分支、越权用例，以及基线 §13.7 要求的「跨站顶级导航携带 SSO Cookie、无 iframe」真实浏览器验证与隐私模式复核 | **Cypress**：跨站多 RP / 多标签与 iframe 限制较多，网络层拦截不如 Playwright。**纯单元覆盖**：无法验证 302 回调与 SSO 免登 |
| 13 | 构建部署产物 | **静态 SPA 产物**：`index.html` + hash 化 JS/CSS + 按路由分包 + **全部依赖自托管**，部署于 CDN/WAF 之后（基线 §7.1 / §13.7 B-1 第 5 项） | —【待确认】 | 与「客户端 → CDN/WAF → API 网关」分层一致；产物不可变长缓存；自托管是 B2「禁外部 CDN 脚本 + SRI」前提；不引入服务端渲染层，保证 AT 只驻浏览器内存 | **SSR / SSG（Nuxt 等）**：引入 Node 渲染层与 Token 服务端驻留，与「AT 仅浏览器内存」「本期无 BFF」相悖。**MPA 多页**：页面跳转打断 SPA 内存态。**外部 CDN 托管脚本**：B2 分支明令禁止（第三方脚本 / SRI 不可控） |
| 14 | 体验埋点 / RUM | **自研轻量采集器 + `web-vitals`**，上报通道【待确认】（不得承载凭据原文） | —【待确认】 | 采集出口可强制 payload 白名单、剥离凭据、加 `rum.` 命名空间；与服务端 L1 审计不重复采集 | **第三方全量 RUM SDK**：违反「禁第三方脚本」与 CSP `script-src`，存在数据外发与凭据泄漏面。**无埋点**：登录成功率/P95 无法验收 |
| 15 | 代码规范工具链 | ESLint + Prettier + `vue-tsc` + 自定义安全 lint + lockfile + **SCA 扫描** | —【待确认】 | 可用 lint 硬性禁止 `localStorage/sessionStorage` 直接调用、`v-html`、`eval`、凭据进日志；SCA 为 B2 必选项 | **仅靠 Code Review**：安全红线（Token 不落盘）易被偶然违反 |

---

## 2. 信息架构与角色可见范围

### 2.1 信息架构图（Mermaid）

```mermaid
flowchart TB
  R1["R1 终端外部客户"]
  R2["R2 租户管理员"]
  R3["R3 平台运营 / 安全管理员"]

  subgraph AS["认证中心域 · 托管登录页（非本 SPA 路由，前端不承载凭据表单）"]
    direction TB
    Z1["凭据输入 / 统一错误文案 / 限流锁定"]
    Z2["找回申请表单 / 重置新密码表单"]
    Z3["改密表单（账号安全）"]
  end

  subgraph D1["① 统一登录域 · SPA 侧 · 匿名可达 · 无 AT"]
    direction TB
    A1["/login 登录入口与授权跳转发起（无凭据表单）"]
    A2["/oauth2/callback 授权回调页"]
    A3["/forgot-password 找回入口与结果态"]
    A4["/reset-password 重置链接校验与结果态"]
    A5["/error/:code 统一错误页"]
    A6["/session-expired 会话过期 / 重认证"]
    A7["/logout 与 /logged-out 登出"]
  end

  subgraph D2["② 门户域 · 全部已登录角色"]
    direction TB
    B1["/portal 应用门户 · 仅本租户已授权应用"]
    B2["/portal/sso/:clientId 一键免登中转"]
    B3["/tenant-switch 租户切换器 Should"]
  end

  subgraph D3["③ 租户控制台域 · R2 仅本租户"]
    direction TB
    C1["/tenant 概览"]
    C2["/tenant/members 成员与角色"]
    C3["/tenant/apps 应用授权"]
    C4["/tenant/audit 审计事件"]
    C5["/tenant/settings 配置 Should"]
  end

  subgraph D4["④ 平台控制台域 · R3"]
    direction TB
    E1["/platform 风控大盘"]
    E2["/platform/tenants 租户管理"]
    E3["/platform/clients 客户端与凭据"]
    E4["/platform/keys 密钥轮换 · 二次确认"]
    E5["/platform/audit 审计检索"]
    E6["/platform/risk 风控与限流 Should"]
  end

  subgraph D5["⑤ 账号安全域 · SPA 侧 · 全部已登录角色"]
    direction TB
    F1["/account/security 改密入口与结果态"]
    F2["/account/sessions 会话列表"]
    F3["/account/login-history 登录记录"]
    F4["/account/profile 个人资料"]
  end

  A1 -->|"顶级导航 GET /oauth2/authorize"| AS
  A3 -->|"找回/重置链接入口"| AS
  F1 -->|"改密入口"| AS

  R1 -->|可见| D1
  R2 -->|可见| D1
  R3 -->|可见| D1
  R1 -->|可见| D2
  R2 -->|可见| D2
  R3 -->|可见| D2
  R1 -->|可见| D5
  R2 -->|可见| D5
  R3 -->|可见| D5
  R2 -->|"仅本租户 · 越权交后端 404"| D3
  R3 -->|"仅元数据/策略级 · 敏感操作二次确认"| D4

  N1["不可见：租户控制台 / 平台控制台 / 他人与他租户数据"]
  N2["不可见：平台控制台 / 他租户数据 / 用户明文密码 / 平台级策略"]
  N3["不可见：他租户业务数据 / 用户明文凭据"]
  R1 -.- N1
  R2 -.- N2
  R3 -.- N3
```

**导航主干**：匿名 → `D1` 登录入口 → **顶级导航至认证中心域托管登录页** → 认证成功 302 回 `A2` 回调页 → `D2 /portal`（默认落地页）→ 按 `/api/v1/me` 角色提示展开 `D3`（R2）或 `D4`（R3）入口；`D5` 从全局用户菜单进入，三角色皆可达。跨应用免登由 `D2/B2` 顶级导航至 `GET /oauth2/authorize`，随后落到 RP（**不回到本 SPA 回调**）。

### 2.2 认证中心托管登录页边界声明（冻结项 1）

| 项 | 定稿口径 |
|---|---|
| 凭据输入位置 | **认证中心域**（`HttpOnly` 会话 + 统一错误文案 + 四级限流/锁定在此域完成），业务 SPA **不自建登录表单、不直传密码**（基线 §13.2、架构卷 §4.4） |
| SPA「统一登录页」语义 | **登录入口 / 授权跳转发起 + 回调页 + 错误页**（US-17 三件套）；不含账号/密码输入框 |
| SPA 侧禁止 | 承载任何密码字段：登录密码、旧密码、新密码、确认密码；不得用 iframe 内嵌托管登录页变相收集（且 iframe 受第三方 Cookie 限制，`frame-src 'none'`） |
| P-03 / P-04 找回流程 | SPA 侧 = 入口引导、一次性链接校验状态、结果反馈；「申请标识 / 新密码」表单归认证中心托管域（与登录页同原则） |
| P-11 账号安全设置 | SPA 侧 = 改密入口、结果态、会话列表、登录记录；改密表单归认证中心托管域 |
| 品牌化 / 自定义登录域 | **【待确认】**（是否同 eTLD+1 子域、是否允许自定义品牌模板、与本 SPA 视觉一致性规范均待冻结） |
| 前端可观测边界 | 凭据校验类失败与放弃明细 SPA 不可直接观测，由服务端 L1 审计 `login_fail` 承载；前端 RUM 只记可观测漏斗与耗时，两者按 `trace_id` 关联、**不重复采集**（§11.5） |

### 2.3 角色可见范围矩阵

| 域 | R1 终端客户 | R2 租户管理员 | R3 平台管理员 | 说明 |
|---|---|---|---|---|
| 认证中心托管登录页 | 可见 | 可见 | 可见 | 认证中心域，非 SPA 路由；品牌化【待确认】 |
| ① 统一登录域（SPA 侧） | 可见 | 可见 | 可见 | 匿名页，无 AT 亦可访问 |
| ② 门户域 | 可见（**仅本租户已授权应用**） | 可见 | 可见 | 清单由后端按签名 `tid` 返回，前端不自行过滤作为安全边界 |
| ③ 租户控制台域 | 不可见 | **可见（严格本租户）** | 不可见（不做业务数据） | R2 不可改平台级策略 |
| ④ 平台控制台域 | 不可见 | 不可见 | **可见（元数据/策略级）** | 敏感操作二次确认 + 留痕 |
| ⑤ 账号安全域 | 可见 | 可见 | 可见 | 改密入口 / 会话列表 / 登录记录 |
| RP 接入应用 | — | — | — | 系统角色，仅获显式授权范围 |

> **红线**：上表是**渲染与导航可见范围（UX 层）**，不是权限判定。前端守卫只负责「不展示明显无权的入口」；任何数据访问由后端/网关按签名 `tid` + RBAC **fail-closed** 判定（基线 §5 / §13.6）。**前端不解码 JWT 作为鉴权依据**；AT 不放角色（基线 §13.4），角色提示只取 `GET /api/v1/me` 返回的可信上下文。

---

## 3. 页面地图与完整页面清单

### 3.1 页面清单表

> 「关键状态」列浓缩标注；每页**五态全覆盖**见 §3.3。路由前缀与 `redirect_uri` 精确取值以 M0 契约冻结为准【待确认】。

| 页面 ID | 名称 | 路由 | 角色 | 来源故事 | 关键状态（加载/空/错误/无权限/会话过期） | Must |
|---|---|---|---|---|---|---|
| P-01 | **登录入口与授权跳转发起页**（无凭据表单） | `/login` | 匿名 | US-01/02/10/17 | 跳转发起中 / 无 / 授权发起失败·回调 error 统一文案 / N/A（匿名页无角色门禁） / 被动过期提示条 | **Must** |
| P-02 | 授权回调页 | `/oauth2/callback` | 匿名 | US-04/17 | 校验与交换进度 / 无 / state 不符·code 失效·网络错 / N/A / 交换失败转重认证 | **Must** |
| P-03 | 找回·入口与结果态 | `/forgot-password` | 匿名 | US-08/21 | 提交引导中 / 无 / 链接过期提示 / N/A / 链接过期→引导重申请 | **Must** |
| P-04 | 找回·重置链接校验与结果态 | `/reset-password` | 匿名 | US-08/21 | 令牌校验中 / 无 / 链接失效/过期 / N/A / 令牌过期→引导重申请 | **Must** |
| P-05 | 统一错误页 | `/error/:code` | 全部 | US-17/24 | 无 / 无 / **主态**：错误码映射文案 + trace_id + 重试 / 承载 403 / 承载会话过期兜底 | **Must** |
| P-06 | 会话过期 / 重认证 | `/session-expired` | 全部 | US-24 | 静默探测中 / 无 / 重认证失败 / N/A / **主态**：保留 return_to 与草稿 | **Must** |
| P-07 | 登出中转与完成 | `/logout`、`/logged-out` | 全部 | US-07/17 | 清理与跳转中 / 无 / 登出失败可重试 / N/A / 已在别处登出提示 | **Must** |
| P-08 | 应用门户（已授权应用列表） | `/portal` | R1/R2/R3 | US-18 | 卡片骨架 / **本租户无已授权应用** / 取数失败重试 / 隐藏无权应用 / 全局过期覆盖层 | **Must** |
| P-09 | 一键免登中转 | `/portal/sso/:clientId` | R1/R2/R3 | US-18 | 构造授权请求中 / 无 / 应用未授权/停用/白名单失败 / 越权交后端 / 先重认证再继续 | **Must** |
| P-10 | 租户切换器 | `/tenant-switch` | 多租户成员 | US-19 | 切换中禁用 / 仅 1 租户时隐藏 / 切换失败回滚 / 无成员关系由后端判定 / 重授权后重放队列 | Should |
| P-11 | 账号安全设置（**改密入口与结果态**） | `/account/security` | R1/R2/R3 | US-20 | 跳转引导中 / 无 / 结果态失败 / N/A / 保存草稿（**无密码字段**） | Should |
| P-12 | 会话列表 | `/account/sessions` | R1/R2/R3 | US-20 | 列表骨架 / 仅当前会话 / 取数失败 / N/A / 主动下线后本会话过期 | Should |
| P-13 | 登录记录（含异地提醒钩子） | `/account/login-history` | R1/R2/R3 | US-20/16 | 表格骨架 / 暂无记录 / 取数失败 / N/A / 过期覆盖层 | Should |
| P-14 | 个人资料 | `/account/profile` | R1/R2/R3 | US-20 | 骨架 / 无 / 保存失败 / N/A / 草稿保留 | Should |
| P-15 | 租户概览 | `/tenant` | R2 | US-22 | 指标卡骨架 / 暂无数据 / 取数失败 / 403 态 / 过期覆盖层 | **Must** |
| P-16 | 成员与角色管理 | `/tenant/members` | R2 | US-13/22 | 表格骨架 / 无成员 / 增删改失败 / 403 态 / 过期覆盖层 | **Must** |
| P-17 | 本租户应用授权 | `/tenant/apps` | R2 | US-22/27 | 列表骨架 / 暂无应用 / 操作失败 / 403 态 / 过期覆盖层 | **Must** |
| P-18 | 租户审计事件 | `/tenant/audit` | R2 | US-12/22 | 表格骨架 / 无匹配事件 / 检索失败 / 403 态 / 过期覆盖层 | **Must** |
| P-19 | 租户配置 | `/tenant/settings` | R2 | US-22 | 表单骨架 / 无 / 保存失败 / 403 态 / 草稿保留 | Should |
| P-20 | 平台风控大盘 | `/platform` | R3 | US-14/23 | 图表骨架 / 暂无数据 / 取数失败 / 403 态 / 过期覆盖层 | **Must** |
| P-21 | 租户管理 | `/platform/tenants` | R3 | US-23 | 表格骨架 / 暂无租户 / 操作失败 / 403 态 / 过期覆盖层 | **Must** |
| P-22 | 接入应用注册与凭据 | `/platform/clients` | R3 | US-27 | 表单骨架 / 暂无应用 / 校验失败 / 403 态 / 凭据展示中过期需重新确认 | **Must** |
| P-23 | 密钥轮换（常规/紧急·二次确认） | `/platform/keys` | R3 | US-36/23 | JWK 列表骨架 / 无轮换记录 / 轮换失败 / 403 态 / 二次确认中过期须重新确认 | **Must** |
| P-24 | 平台审计检索 | `/platform/audit` | R3 | US-12/23 | 表格骨架 / 无匹配事件 / 检索失败 / 403 态 / 过期覆盖层 | **Must** |
| P-25 | 风控与限流策略 | `/platform/risk` | R3 | US-10/14/23 | 表单骨架 / 无 / 保存失败 / 403 态 / 草稿保留 | Should |

> 本期**不建页面**：自助注册（基线 §4 Won't / Q-04 未改判）、手机号/社交登录、MFA 设置页、多语言切换页、智能体任何页面（§12）。

### 3.2 关键页面设计（布局骨架 / 核心交互 / 五态）

#### P-01 登录入口与授权跳转发起页（**改写：无凭据表单**）
```
┌──────────────────────────────────────────────┐
│  [品牌位]                    [语言框架位·禁用] │  ← 多语言仅框架位，本期不实现
│                                              │
│         ┌──────────────────────────┐        │
│         │  欢迎登录                 │        │
│         │  （本页不含账号/密码输入） │        │
│         │  [ 前往安全登录 ]         │        │  ← 顶级导航至认证中心域托管登录页
│         │  忘记密码？               │        │
│         │  ⓘ 提示条（发起失败/过期） │        │  ← 统一文案，不裸错误码
│         └──────────────────────────┘        │
│  [底部：隐私/合规说明占位【待确认】]         │
└──────────────────────────────────────────────┘
```
- **核心交互**：进入 → `rum.login_start` → 点击「前往安全登录」→ 生成 `state/nonce/code_verifier`（S256）→ **顶级导航 `GET /oauth2/authorize`** → 浏览器落到**认证中心域托管登录页**（凭据在此输入，不在 SPA）→ 认证中心校验/风控/建 SSO 会话 → 302 回 P-02 带 `code&state` → 换 Token → 消费 `return_to` → `/portal`。
- **五态**：正常=入口按钮可用；空=N/A（无列表，表单默认空值不算空态）；加载=跳转发起中禁用按钮 + 进度；错误=授权发起失败 / 回调 `error=*` → 统一文案 + trace_id + 重试（**不重试同一 code**）；无权限=N/A（匿名页无角色门禁，已登录访问则按 `return_to` 或 `/portal` 重定向）；会话过期=顶部「登录状态已失效，请重新登录」提示条。
- **不可观测项**：凭据错误明细、锁定、限流、托管页内放弃 —— 归认证中心域 + 服务端 L1 审计，前端不重复采集（§11.5）。

#### P-02 授权回调页（**不白屏**）
```
┌──────────────────────────────────────┐
│  正在完成安全登录…                    │
│  ▓▓▓▓▓▓▓▓░░░░░  阶段指示            │  ← ①校验 state ②id_token 声明校验 ③换 AT ④写内存 ⑤跳转
│  [ 若失败：友好文案 + trace_id + 重试 ]│
└──────────────────────────────────────┘
```
- **核心交互**：解析 `code`/`state` → 校验 `state` 原样回传、一次性消费事务态 → `POST /oauth2/token` → **id_token 校验 `nonce/iss/aud/exp` 后丢弃** → AT 写入内存 → `history.replaceState` 清除 URL 中 `code`/`state`（防 Referer/日志/埋点泄漏）→ 消费 `return_to` 跳转。
- **五态**：正常=阶段进度后跳转；空=N/A；加载=**主态**阶段指示；错误=`state` 不符 / `invalid_grant` / code 复用 / 网络错 → 统一文案 + trace_id + 「重新登录」；无权限=N/A；会话过期=交换返回会话失效 → 转 P-06 保留 return_to。

#### P-08 应用门户
```
┌──────────────────────────────────────────────────┐
│ [门户头]  [租户切换器▾]  [应用搜索]  [用户菜单▾]  │
│  本租户已授权应用                                 │
│  ┌────────┐ ┌────────┐ ┌────────┐                │
│  │ 图标   │ │ 图标   │ │ 图标   │  ← 仅后端返回清单 │
│  │ 应用名 │ │ 应用名 │ │ 应用名 │    （不自行拼装）   │
│  │ [进入] │ │ [进入] │ │ [已停用]│                │
│  └────────┘ └────────┘ └────────┘                │
└──────────────────────────────────────────────────┘
```
- **核心交互**：`GET /api/v1/{resource}` 取已授权清单 → 点击「进入」→ `rum.sso_start` → P-09 免登中转（`GET /api/v1/auth/session` 辅助静默认证，或跨站顶级导航 `prompt=none`）→ **顶级导航 `GET /oauth2/authorize`**（携该 RP 的 `client_id`/`redirect_uri`，取值来自后端清单白名单）→ 落到 RP。
- **五态**：正常=卡片网格；空=「本租户暂无已授权应用，请联系管理员」+ 引导；加载=卡片骨架；错误=取数失败重试；无权限=**后端不返回的应用不渲染**，前端不把隐藏当安全边界；会话过期=全局覆盖层（P-06），恢复后回 `/portal`。

#### P-23 平台密钥轮换（敏感操作二次确认，US-36 / R-05 两模式）
```
┌────────────────────────────────────────────────────┐
│ 密钥轮换   当前 kid: xxx  [常规轮换] [紧急轮换(危险)]│
│ 轮换记录表格 (骨架 / 空 / 错误)                      │
│ ┌─ 二次确认弹窗 ──────────────────────────────────┐ │
│ │ 模式：紧急轮换（密钥泄漏）                        │ │
│ │ ⚠ 将立即下线旧公钥、吊销 RT 家族、强制重认证，    │ │
│ │   **允许会话中断**，不承诺零中断                  │ │
│ │ 原因码* [下拉]  说明 [____]                      │ │
│ │ [取消]  [我已知悉并确认]                          │ │
│ └──────────────────────────────────────────────────┘ │
└────────────────────────────────────────────────────┘
```
- **核心交互**：常规/紧急**共用同一管理入口、由原因码区分**（基线 §6 R-05 / §13.8）；紧急模式强制 `SensitiveActionConfirm`（风险说明 + 原因码 + 二次确认）；确认后前端只透传，判定与 `key_rotate` 审计留痕归后端。轮换模式对应基线 §13.8「常规四步零中断 / 紧急允许中断」。
- **五态**：正常=JWK 列表；空=无轮换记录；加载=表格骨架；错误=轮换失败 + trace_id；无权限=403 态（前端守卫仅隐藏入口，后端 fail-closed）；会话过期=二次确认中过期 → 丢弃未确认操作、重认证后须**重新确认**。

#### P-05 / P-06 统一错误与会话过期态
```
统一错误页： [友好标题] [可读说明] [重试 / 返回门户 / 重新登录] [trace_id 可复制]
会话过期覆盖层： 「登录状态已失效」+ 是否已保存未提交内容 + [重新登录] [放弃草稿]
```
- **五态**：正常=N/A；空=N/A；错误=P-05 主态；无权限=P-05 承载 403；会话过期=P-06 主态（P-01/P-08 等以覆盖层复用）。二者为「不白屏、不裸错误码」兜底容器。

### 3.3 全页面五态覆盖矩阵

| 页面 ID | 加载 | 空 | 错误 | 无权限 | 会话过期 |
|---|---|---|---|---|---|
| P-01 | 跳转发起中禁用+进度 | N/A（无列表/无凭据表单） | 授权发起失败/回调 error→统一文案+trace_id | N/A（已登录访问按 return_to 重定向） | 顶部提示条 |
| P-02 | 阶段进度（主态） | N/A | state 不符/invalid_grant/网络错→友好文案+重试登录 | N/A | 交换失效→转 P-06 保留 return_to |
| P-03 | 提交引导中 | N/A | 链接过期/发起失败统一文案 | N/A | 链接过期→引导重申请 |
| P-04 | 令牌校验中 | N/A | 链接失效/过期 | N/A | 令牌过期→引导重申请 |
| P-05 | N/A（静态兜底页） | N/A | 主态：错误码→文案+trace_id+重试 | 承载 403 文案 | 承载会话过期兜底 |
| P-06 | 静默探测中 | N/A | 重认证失败可重试 | N/A | 主态：保留 return_to 与脱敏草稿 |
| P-07 | 清理与跳转中 | N/A | 登出失败可重试 | N/A | 「已在其他位置登出」文案 |
| P-08 | 卡片骨架 | 本租户暂无已授权应用 | 取数失败重试 | 后端未返回的应用不渲染 | 全局覆盖层→恢复回 /portal |
| P-09 | 构造授权请求中 | N/A | 应用未授权/停用/白名单失败 | 越权交后端判定 | 先重认证再继续，保留目标应用 |
| P-10 | 切换中禁用 | 仅 1 租户时隐藏组件 | 失败回滚并提示 | 无成员关系由后端判定 | 重授权换发新 Token 后重放挂起队列 |
| P-11 | 跳转引导中 | N/A | 结果态失败（**无密码字段**） | N/A | 保存草稿（排除一切密码字段） |
| P-12 | 列表骨架 | 仅当前会话 | 取数失败重试 | N/A | 下线本会话后转 P-06 |
| P-13 | 表格骨架 | 暂无记录 | 取数失败重试 | N/A | 过期覆盖层 |
| P-14 | 骨架 | N/A | 保存失败重试 | N/A | 草稿保留并回填 |
| P-15 | 指标卡骨架 | 暂无数据 | 取数失败重试 | 403 态 | 过期覆盖层 |
| P-16 | 表格骨架 | 无成员 | 增删改失败 | 403 态 | 过期覆盖层 |
| P-17 | 列表骨架 | 暂无应用 | 操作失败 | 403 态 | 过期覆盖层 |
| P-18 | 表格骨架 | 无匹配事件 | 检索失败 | 403 态 | 过期覆盖层 |
| P-19 | 表单骨架 | N/A | 保存失败 | 403 态 | 草稿保留 |
| P-20 | 图表骨架 | 暂无数据 | 取数失败 | 403 态 | 过期覆盖层 |
| P-21 | 表格骨架 | 暂无租户 | 操作失败 | 403 态 | 过期覆盖层 |
| P-22 | 表单骨架 | 暂无应用 | 校验/保存失败 | 403 态 | 凭据展示中过期→须重新确认 |
| P-23 | JWK 列表骨架 | 无轮换记录 | 轮换失败+trace_id | 403 态 | 二次确认中过期→须重新确认 |
| P-24 | 表格骨架 | 无匹配事件 | 检索失败 | 403 态 | 过期覆盖层 |
| P-25 | 表单骨架 | N/A | 保存失败 | 403 态 | 草稿保留 |

---

## 4. 组件体系

### 4.1 分层与关键组件清单

| 组件 | 层级 | 职责 | Props（契约） | Events | 复用场景 |
|---|---|---|---|---|---|
| `AppStateBlock` | 基础 UI | **五态统一容器**：加载/空/错误/无权限/会话过期 | `state: 'ready'\|'empty'\|'loading'\|'error'\|'forbidden'\|'expired'`, `errorCode?`, `traceId?`, `retryable?` | `retry`, `go-login` | 全部 25 页 |
| `AppButton` / `AppInput` / `AppForm` / `AppTable` / `AppModal` / `AppSkeleton` / `AppToast` / `AppTag` | 基础 UI | 对组件库二次封装，统一禁用态、错误关联、无障碍属性（**`AppInput` 不含 `type=password` 用途**） | 透传 + `loading`, `disabled`, `aria-*`, `errorText` | 标准 `update:*` / `submit` | 全域 |
| `PublicLayout` | 布局 | 登录入口/找回/错误/会话过期外壳，无侧栏无导航 | `showBrand?` | — | D1 |
| `PortalLayout` | 布局 | 门户头 + 租户切换器 + 用户菜单 | `tenantName?` | `navigate` | D2 |
| `ConsoleLayout` | 布局 | 侧栏 + 面包屑 + 角色提示裁剪导航 | `scope: 'tenant'\|'platform'`, `navItems` | `nav` | D3/D4 |
| `AccountLayout` / `PageHeader` / `SideNav` / `BreadcrumbNav` | 布局 | 通用骨架 | `title`, `breadcrumbs`, `items` | `select` | D5/D3/D4 |
| `LoginEntryPanel` | 认证专用 | **登录入口 / 授权跳转发起（无凭据字段）**；点击后触发 PKCE 生成与顶级导航 | `returnTo?`, `launching?`, `notice?` | `launch`, `abandon` | P-01 |
| `ForgotEntryPanel` / `ResetStatusBoundary` | 认证专用 | 找回入口引导 / 一次性链接校验与结果态（**无新密码字段**） | `token?`, `status` | `launch`, `retry` | P-03/P-04 |
| `OidcCallbackHandler` | 认证专用 | 校验 state、消费事务态、**id_token 声明校验后丢弃**、换 AT、清 URL、写内存 | 无（内部读事务态） | `success`, `failure` | P-02 |
| `IdTokenValidator` | 认证专用 | 校验 `nonce / iss / aud / exp`（+ `auth_time`【待确认】）后丢弃，**不用于 API 鉴权、不持久化** | `idToken`, `expectedNonce`, `issuer`, `audience` | `valid`, `invalid` | P-02 内部 |
| `SessionExpiredBoundary` | 认证专用 | 全局会话过期覆盖层 + 草稿快照/恢复 | `snapshotDraft?: () => DraftSnapshot` | `reauth`, `discard` | 全局（App 根） |
| `SilentRefreshIndicator` | 认证专用 | 静默刷新中的轻量提示（不打断） | `active` | — | 全局 |
| `SsoLauncher` | 认证专用 | 免登请求构造与白名单校验（不可信 `clientId` 不直接拼 URL） | `app: AuthorizedApp` | `launch`, `denied` | P-09 |
| `LogoutHandler` | 认证专用 | 清内存/定时器/队列 + 发起 `GET /connect/logout`（兜底 `POST /api/v1/auth/logout`） | `reason?: 'user'\|'remote'\|'expired'` | `done` | P-07 |
| `SensitiveActionConfirm` | 认证专用/控制台 | **敏感操作二次确认**（R3 / US-23 / US-36 紧急轮换） | `title`, `description`, `riskLevel`, `requireReason: boolean`, `confirmText` | `confirmed({reason, traceId})`, `cancelled` | P-23/P-21/P-22/P-25 |
| `AppCard` / `AppGrid` | 业务 | 已授权应用磁贴与网格 | `app: AuthorizedApp`, `disabled?` | `launch` | P-08 |
| `TenantSwitcher` | 业务 | 切换租户（**不发租户覆盖头**，触发重新授权换发新 Token） | `tenants`, `currentTid`, `loading` | `switch` | 全局头 |
| `AuditEventTable` | 业务 | 审计事件只读表格（R2 仅本租户 / R3 跨租户元数据） | `events`, `total`, `page`, `pageSize`, `scope` | `query-change` | P-18/P-24 |
| `LoginHistoryTable` / `SessionList` / `MemberRoleTable` / `ClientCredentialReveal` | 业务 | 账号安全与租户管理 | 各自 DTO + `loading` | 标准 | D5/D3 |
| `RiskDashboard` / `TenantTable` / `ClientRegisterForm` / `RiskPolicyForm` / `KeyRotationWizard` | 控制台 | 平台/租户控制台业务块 | 各自 DTO + `scope` | `submit`, `query-change` | D4/D3 |

> **托管边界**：`LoginForm`（账号/密码）、`ForgotForm` / `ResetForm`（新密码）、改密表单、`PasswordStrengthMeter` 均**不在本 SPA 组件清单内**，归认证中心托管登录页（基线 §13.2）。SPA 侧组件不得出现 `type="password"` 输入。

### 4.2 Props / Events 强约束

- 所有列表/表格组件**必须**接 `AppStateBlock` 或自带 `state`，禁止页面内散落 `v-if="loading"` 手写分支。
- `SensitiveActionConfirm` 永不渲染凭据原文；`reason` 仅透传，审计留痕归后端。
- `SsoLauncher` 的 `app` 必须来自后端返回的已授权清单；**禁止**从路由参数 `clientId` 直接构造 `redirect_uri`（防开放重定向，§5.3）。
- `IdTokenValidator` 校验后立即丢弃 id_token，不写入任何 store / 持久化 / 日志 / 埋点。
- `SessionExpiredBoundary` 的 `snapshotDraft` 返回脱敏对象，凭据字段由类型层禁止（§8.3）。
- `OidcCallbackHandler` 只 `emit` 结果，不在组件内跳转（跳转归守卫链，便于单测）。
- 组件间通信一律 props/events/store，**禁止**把 AT/RT/事务态放进组件 props 或全局事件总线。

### 4.3 设计令牌（Design Token）

> 无 UI/视觉规范输入（基线 §10【待确认】）。以下为**占位草案**，所有取值【待确认】，仅定义命名与结构；前缀 `--sso-`，映射到组件库 CSS 变量。

| 类别 | 令牌示例 | 取值 | 说明 |
|---|---|---|---|
| 色彩·品牌 | `--sso-color-primary` / `-hover` / `-active` | 【待确认】 | 主色；**与认证中心托管登录页的品牌一致性【待确认】** |
| 色彩·语义 | `--sso-color-success` / `-warning` / `-danger` / `-info` | 【待确认】 | 紧急轮换强制 `danger` |
| 色彩·中性 | `--sso-color-text-1..4` / `-bg-1..3` / `-border` / `-disabled` | 【待确认】 | 文本/背景层级 |
| 字号 | `--sso-font-xs..3xl` + `--sso-line-height-*` | 【待确认】 | 至少 5 级；正文不小于无障碍下限【待确认】 |
| 间距 | `--sso-space-1..8`（4/8 栅格【待确认】） | 【待确认】 | 表单/卡片/控制台栅格 |
| 圆角 | `--sso-radius-sm/md/lg/full` | 【待确认】 | 卡片/按钮/弹窗一致 |
| 层级 | `--sso-z-dropdown/modal/toast/overlay` | 【待确认】 | 会话过期覆盖层置顶 |
| 动效 | `--sso-duration-fast/normal` | 【待确认】 | 遵守 `prefers-reduced-motion` |
| 断点 | `xs / sm / md / lg / xl` | 【待确认】 | 见 §4.5 |

**主题规范**：CSS 变量一层覆盖；明暗主题开关【待确认】；多租户白标（按 `tid` 换品牌色）【待确认，本期不作为安全边界】；组件库主题变量构建期映射，不引入运行时样式注入。

### 4.4 无障碍基线【待确认】

| 项 | 基线要求 | 状态 |
|---|---|---|
| 目标等级 | WCAG 2.2 AA / 国内无障碍标准适用性 | 【待确认】 |
| 键盘可达 | 全部交互可 Tab 到达；`AppModal`/`SensitiveActionConfirm` 焦点陷阱 + Esc 关闭；路由切换后焦点复位 | 设计承诺 |
| 语义与 ARIA | 表单 `label` 关联、错误 `aria-describedby`、进度 `aria-live="polite"`、图标按钮 `aria-label` | 设计承诺 |
| 对比度 | 文本 ≥4.5:1、大字/UI 组件 ≥3:1【待确认口径】 | 【待确认】 |
| 减少动效 | `prefers-reduced-motion` 下关闭过渡 | 设计承诺 |
| 不依赖颜色 | 错误/危险态同时有文案与图标 | 设计承诺 |
| E2E 冒烟 | axe 或等价【待确认工具】纳入 CI | 【待确认】 |
| 托管页一致性 | 认证中心托管登录页的无障碍等级须与本 SPA 一致【待确认】 | 【待确认】 |

### 4.5 响应式与浏览器兼容 / 国际化基线【待确认】

- 断点是**假设前提**【待确认】：`xs` 手机 / `sm` 平板 / `md` 小桌面 / `lg` 桌面 / `xl` 大屏；控制台以桌面为主（≥ `md` 完整可用），登录入口/找回/错误/会话过期在 `xs` 亦须 100% 可用。
- 大表格虚拟滚动 + 列折叠；门户卡片栅格自适应。
- **浏览器兼容范围【待确认】**：需 `Web Crypto API`（`crypto.subtle`，HTTPS 安全上下文）、`navigator.locks`（Web Locks）、`BroadcastChannel`、`AbortController`、CSS 变量、`Trusted Types`【待确认支持矩阵】；PKCE SHA-256 **无法降级**，不兼容浏览器只能阻断而非降级；是否需信创/旧版浏览器【待确认】。B2 分支另需按基线 §13.7 在主流浏览器隐私模式下复核跨站顶级导航携带 SSO Cookie。
- 国际化：**仅框架位**——文案抽到 `locales/`、组件不硬编码中文、`lang` 属性可设置；本期单一语言包，不实现切换（基线 §4 Could / R-06）。

---

## 5. 路由与导航守卫

### 5.1 守卫链（`router.beforeEach` 全局唯一链）

| 序 | 守卫 | 职责 | 失败动作 |
|---|---|---|---|
| 1 | `bootstrapGuard` | 校验构建期配置、M0 契约版本、静态资源就绪；初始化 RUM | 转 P-05（不白屏） |
| 2 | `sessionHydrateGuard` | **首屏恢复内存 AT**：B1 尝试静默刷新（RT Cookie）；B2 内存 RT 已丢 → 改走重新授权或**跨站顶级导航静默认证**（基线 §13.7 B-1 第 1 项） | 不阻断，交后续守卫 |
| 3 | `publicRouteGuard` | 白名单：`/login`、`/oauth2/callback`、`/forgot-password`、`/reset-password`、`/error/:code`、`/session-expired`、`/logout`、`/logged-out` → 无需 AT 放行 | — |
| 4 | `authGuard` | 无有效内存 AT → 记录 `return_to` + 快照草稿 → 转 P-06 或 P-01（发起授权跳转） | 重定向 |
| 5 | `tenantContextGuard` | 校验路由 `tid` 与 `GET /api/v1/me` 返回的可信 `tid` 一致；**不发送任何租户覆盖头**；不一致不静默放行 | 交后端（跨租户 404） |
| 6 | `roleHintGuard` | **仅 UX 渲染门禁**：按 `GET /api/v1/me` 角色提示显示/隐藏导航与路由入口；**不从 AT 解码角色**（基线 §13.4「不放角色进 AT」） | 显式声明「非鉴权」，后端 fail-closed |
| 7 | `returnToRestoreGuard` | 认证成功后消费 `return_to`（同源校验后） | 不匹配则回 `/portal` |
| after | `afterEach` | `rum.page_view`、文档标题、焦点复位、滚动复位 | — |

> 守卫**不是安全边界**：前端不解码 JWT、不据 role claim 判定权限；越权由网关/后端按签名 `tid` + RBAC 拒绝，跨租户返回 **404**（基线 §13.6 / §14.1 C-1）。E2E 必含「绕过守卫直连他租户资源 → 404」用例。

### 5.2 登录跳转、免登跳转与回调处理（三条链路必须区分）

| 链路 | 触发 | 流程 | 回调归属 |
|---|---|---|---|
| **A. 本 SPA 自身登录取 AT** | P-01 登录入口 / 首屏无 AT | 生成 PKCE → **顶级导航 `GET /oauth2/authorize`**（本 SPA `client_id` + 精确 `redirect_uri`）→ **浏览器落到认证中心域托管登录页**（凭据在此输入）→ 302 `GET /oauth2/callback?code&state` → 本 SPA 校验 state / id_token 声明、`POST /oauth2/token` → AT 写内存 | **本 SPA P-02** |
| **B. 门户一键免登到 RP（J-3）** | P-09 点击应用 | `GET /api/v1/auth/session` 辅助静默认证 + **跨站顶级导航 `GET /oauth2/authorize`**（携该 RP `client_id`/`redirect_uri`，取值来自后端清单白名单）→ SSO Cookie 在顶级导航下携带 → 认证中心签发该 RP 的 code → 落到 **RP** | **RP 侧**，不回本 SPA |
| **C. 页面刷新后恢复（B2）** | B2 下 F5 / 新标签 | 内存 RT 不恢复 → **重新授权**或**跨站顶级导航 `prompt=none` 静默认证**（成功直接回 code；`login_required` / `interaction_required` → 转交互） | 本 SPA P-02 |

**Q-18 / B2 技术澄清（基线 §13.7，主理人采纳，D-5 关闭）**：

| 机制 | 跨站下是否成立 | 说明 |
|---|---|---|
| `GET /oauth2/authorize` **跨站顶级导航 GET** 携 `SameSite=Lax` SSO Cookie | **成立** | 认证中心域第一方 Cookie 在顶级导航下仍携带 → **J-3 跨应用免登在 B2 下依然成立**，S-2 ≥99.9% / S-3 P95 ≤2s **仍按原值判定**【待 Q-18 冻结】、不降级、不标「待重新定义」、J-3 不删 |
| 跨站顶级导航的 `prompt=none` | **可用** | 静默认证可用；失败返回 `login_required` / `interaction_required` → 转交互登录 |
| **iframe 内 `prompt=none` / `check_session_iframe`** | **不可用（明确排除）** | 依赖认证中心域 Cookie 在 iframe 子请求中可读，受第三方 Cookie 限制，**不能作为跨站场景的解药** |
| `POST /oauth2/token` 的 **fetch 凭据请求** | **受限制（影响 J-4 静默刷新）** | 这正是 B2 降级要解决的问题：RT 改由前端内存持有、请求体传递，`Allow-Credentials: false` + `withCredentials=false` |

> **J-3 判定句（只看是否需重新提交凭据，不限机制）**：Given 用户已在同一浏览器会话内登录任一已注册 RP；When 在同一浏览器会话内访问第二个已注册 RP；Then 用户**无需重新输入账号与密码**即进入已登录态，成功率 ≥99.9%、P95 ≤2s【待确认，随 Q-18 冻结】。**不要求 iframe `check_session_iframe`、不要求共享凭据 Cookie**。Phase 3 需增加真实浏览器验证（跨站顶级导航携带 SSO Cookie、无 iframe）并在主流浏览器隐私模式下复核【待确认】。
>
> 链路 B 中本 SPA **导航后无法直接观测结果**：`sso_silent_ok` / `sso_denied` 由导航前的会话探测与 `prompt=none` 结果判定；免登端到端 P95 的**终点信号**由谁上报【待确认】（建议 RP 首屏或网关提供不含凭据的落地事件；若无信号按 Q-18 同款标「待冻结」，前端不得伪造）。

### 5.3 `return_to` 保持与防开放重定向

- `return_to` 只允许**站内相对路径**：以 `/` 开头、非 `//`、经 `URL` API 解析后 `origin` 同源；拒绝绝对 URL、`javascript:`、`data:`、含 `@` 的用户信息、控制字符、反斜杠。
- 生成随机 `state` 与 `return_to` 绑定写入一次性事务态；回调校验 `state` 后**一次性消费并删除**；不匹配一律回 `/portal`。
- 跨应用跳转目标（RP `redirect_uri`）走**后端白名单**（应用清单 / `GET/POST /api/v1/clients` 注册的精确白名单），前端不拼接用户可控值；`redirect_uri` / `post_logout_redirect_uri` 精确注册精确匹配、禁通配、禁 fragment（架构卷 §7.2）。
- 登录后 `return_to` 消费即清除；切换租户 / 登出 / TTL 过期【待确认】一律清除。
- **被否决**：`window.location = query.redirect`（开放重定向）；Base64 编码外部 URL（可解码篡改）；`return_to` 明文放 URL 跨站传递。
- 回调成功后立即 `history.replaceState` 清除 `code`/`state`；配合 `Referrer-Policy: no-referrer` 防 URL/Referer 泄漏。

### 5.4 租户上下文 / 切换 / 角色守卫补充

- 认证态以 **Pinia 内存 AT + `expiresAt`** 为准；页面刷新后 B1 靠 RT Cookie 静默恢复、B2 靠重新授权或顶级导航静默认证。
- **切换租户 = 重新授权换发新 Token**（基线 §13.6），不原地改声明、需重新鉴权/风控、禁止静默跨租户：前端调用 `POST /api/v1/tenants/{tid}/switch` → 后端 membership 校验 → 换发新 Token → 前端用新 AT 覆盖内存、清空 `appListStore`（授权范围可能变化）、挂起请求按新凭据重放；**禁止仅改本地 `tid`**。
- 角色提示仅来自 `GET /api/v1/me`，不缓存到持久化存储。

---

## 6. 状态管理（Pinia）

### 6.1 Store 划分与持久化边界（Token 形态定稿）

| Store | 主要状态 | 持久化 | 说明 |
|---|---|---|---|
| `sessionStore` | `accessToken`（**AT = JWT，仅内存**）、`tokenType`、`expiresAt`、`status: 'anonymous'\|'hydrating'\|'authenticated'\|'refreshing'\|'expired'`、`sid`（仅展示/关联用） | **绝不持久化** | 红线：不落 `localStorage` / `sessionStorage` / `IndexedDB` / 可读 Cookie / **URL** / 日志 / 埋点 / 错误上报；生产禁用 DevTools 与 `$state` 导出 |
| `idTokenStore`（**不设独立 store**） | id_token = JWT，5min【待确认】；`IdTokenValidator` 校验 `nonce/iss/aud/exp` 后**立即丢弃** | **绝不持久化** | 不用于 API 鉴权、不写入任何 store / 日志 / 埋点；签名真伪由 IdP 信任链与 `/token` 交换保证，**前端不实现鉴权判定** |
| `rtHolder`（**非 Pinia，独立模块闭包**） | RT = **opaque 不透明高熵随机串（非 JWT）** | B1：**HttpOnly+Secure+SameSite=Lax Cookie**（`__Host-` 前缀、Path 收敛 `/oauth2/token`），脚本**完全不可读**；B2：前端内存持有、绝不序列化 | B1 前端不持有 RT 值；B2 每次使用必轮换、旧 RT 立即丢弃。被否决：JWT 型 RT（无法即时吊销）、RT 落 localStorage（基线 §13.4） |
| `tenantStore` | `currentTid`、`tenants[]`、`switching` | **绝不持久化** | `tid` 是安全上下文，启动从 `GET /api/v1/me` 重新解析；不记住「上次租户」以免残留 |
| `appListStore` | 已授权应用清单、`fetchedAt`、五态 | **绝不持久化** | 授权撤销须实时生效 |
| `profileStore` | `me`（userId / displayName / **角色提示** / tid / avatar）、登录记录、会话列表 | **绝不持久化** | 含个人信息；**角色不放 AT，只取 `/api/v1/me`** |
| `errorStore` | 当前全局错误、`traceId`、`returnTo`、**脱敏草稿快照** | **仅草稿**可一次性 `sessionStorage` 备份（白名单 + TTL【待确认】 + 一次性消费），其余不持久化 | 见 §8.3 |
| `configStore` | issuer、`client_id`（公开）、`redirect_uri` 常量、API baseURL、feature flags、RUM 开关/采样率、Mock 开关 | 构建期 / 网关注入，**不持久化** | 前端为 public client，**绝无 `client_secret` / 任何密钥 / Token** |
| `uiStore` | 主题、侧栏折叠、列表密度 | **不持久化**（内存态） | 全站禁用持久化插件，避免与「Token 不落盘」红线产生歧义 |

**唯一豁免**：`auth/transaction.ts` 的一次性 **PKCE 事务参数**（`state` / `nonce` / `code_verifier` / `return_to` / `ts`）—— 因 302 为整页导航、内存必丢，且**非认证令牌**；一次性、TTL【待确认】、消费即删、绝不含任何 Token。`draft.ts` 的脱敏草稿（非凭据）同属白名单。二者均【待确认】安全评审口径登记（§13.2 #8）。

**强制执行**：ESLint 自定义规则禁止业务代码直接调用 `localStorage.*` / `sessionStorage.*`，仅上述两处白名单；`vue-tsc` + 单测断言 `sessionStore` 不含可序列化 Token 字段、不含 `password` 字段。

### 6.2 并发刷新去重（single-flight）与刷新期间业务请求队列

```
                 ┌─ 定时器(expiresAt - skew【待确认】)
触发源 ──────────┼─ 401 响应拦截器          ──► refreshOnce()
                 └─ visibilitychange 前台恢复
                                              │
                       refreshPromise ? ──是──► 直接返回同一 Promise（合并去重）
                                              │否
                                              ▼
                        Web Locks / BroadcastChannel 跨标签选主【待确认】
                                              │
                        POST /oauth2/token (grant_type=refresh_token)
                           B1: RT Cookie（credentials=include）
                           B2: 请求体携内存 opaque RT（withCredentials=false）
                                     ┌────────┴────────┐
                                   成功                 失败
                        新 AT 覆盖内存、丢弃旧 AT    分类处理（下）
                        B2 新 RT 覆盖、旧 RT 丢弃
                        pendingQueue 按序重放
```

- **single-flight 去重**：`refreshPromise` 为模块级单例（非响应式，避免无谓渲染）。存在则复用；`finally` 清空。一次合并只上报一次 `rum.token_refresh_start/ok`【待确认是否新增 `refresh_coalesced` 计数事件，体验层可扩展但需登记】。
- **跨标签协调（关键）**：B1 下多标签共享同一 RT Cookie，若各自并发刷新会命中「旧 RT 复用吊销整个 RT 家族」**误判**（架构卷 §4.3）。主选 `navigator.locks`（Web Locks）选主，`BroadcastChannel` 广播结果兜底；浏览器兼容【待确认】。B2 每标签各自持有内存 RT，主要为登出同步（按 `sid` 批量吊销，基线 §13.4 二级索引）。
- **刷新期间业务请求队列 `pendingQueue`**：401 的请求连同原 config / `AbortSignal` / 重试次数入队；刷新成功后按序替换 `Authorization` 头重放；失败整队 reject 并触发 P-06。目标「刷新期间业务请求失败率 ≤0.1%【待确认】」由该队列保障。
- **边界**：单请求最多重放 1 次【待确认】；队列上限【待确认】防内存膨胀；`/oauth2/token`、`/connect/logout`、`/api/v1/auth/logout`、`/api/v1/auth/session` **永不入队**（防递归）；**非幂等写请求**重放须携带幂等键【待确认】，否则不自动重放，改为提示「操作状态未知，请确认后重试」，防重复提交。
- **失败分类**：网络 / 5xx → 有限退避重试【待确认次数】；`invalid_grant`、RT 重放检测命中 → **立即终止、不重试**（防放大与家族吊销），清态 → P-06。
- **计时器只是体验优化，不是安全边界**：AT 真实有效性由网关/资源服务器本地验签判定；页面后台暂停定时器、前台恢复再触发。

---

## 7. 认证与 Token 处理全流程

### 7.1 Mermaid 时序图（对齐架构卷 §4.1，凭据提交归认证中心托管页）

```mermaid
sequenceDiagram
    autonumber
    actor U as 用户 / 浏览器
    participant SPA as Vue3 SPA（内存态）
    participant TX as 一次性事务态<br/>sessionStorage（仅 PKCE 参数）
    participant AS as 认证中心域（含托管登录页）
    participant CK as HttpOnly RT Cookie (B1 分支)
    participant GW as API 网关（统一 CORS / 本地验签）
    participant API as 业务后端 / 资源服务器

    U->>SPA: 访问受保护路由，未登录
    SPA->>SPA: 生成 state / nonce / code_verifier<br/>计算 code_challenge (S256)
    SPA->>TX: 写入 {state, verifier, nonce, return_to, ts}，TTL【待确认】<br/>仅事务态，绝不含任何 Token
    SPA->>AS: 顶级导航 GET /oauth2/authorize<br/>client_id + redirect_uri(精确白名单) + response_type=code<br/>scope=openid profile + code_challenge + S256 + state + nonce
    AS->>AS: 校验 client_id / redirect_uri 精确白名单、检查 SSO Cookie
    alt 已有 SSO 会话（免登，含跨站顶级导航 prompt=none）
        AS-->>SPA: 302 redirect_uri?code&state
    else 无会话
        AS-->>U: 呈现【认证中心托管登录页】（凭据在此域输入，非本 SPA）
        U->>AS: 提交凭据 HTTPS（统一文案 / 四级限流 / 锁定）
        AS->>AS: 凭据校验 + 风控 + 租户识别 + 建 SSO 会话
        AS-->>SPA: 302 redirect_uri?code&state
    end

    SPA->>TX: 校验 state 原样回传 / TTL；一次性消费并立即删除
    SPA->>SPA: history.replaceState 清除 URL 中 code/state
    SPA->>AS: POST /oauth2/token<br/>grant_type=authorization_code + code + code_verifier<br/>+ redirect_uri + client_id（public client 无 secret）
    AS-->>SPA: {access_token(AT JWT), id_token(JWT), token_type, expires_in, scope}
    AS-->>CK: Set-Cookie RT = opaque，HttpOnly+Secure+SameSite=Lax（仅 B1）
    SPA->>SPA: IdTokenValidator 校验 nonce/iss/aud/exp 后【丢弃 id_token】
    SPA->>SPA: AT 写入 sessionStore（仅内存）
    Note over SPA: 绝不写 localStorage / sessionStorage / IndexedDB / 可读 Cookie / URL / 日志

    SPA->>GW: 业务请求 Authorization: Bearer AT + X-Request-Id
    GW->>API: 本地验签 JWKS + aud/exp/tid 后转发（拒绝客户端租户头覆盖）
    API-->>SPA: 业务数据

    rect rgb(235,244,255)
    Note over SPA,AS: 静默刷新 J-4（single-flight + 跨标签选主）
    SPA->>SPA: 定时器 / 401 / 前台恢复 触发 refreshOnce()
    SPA->>AS: POST /oauth2/token grant_type=refresh_token<br/>B1 携 RT Cookie(credentials=include)；B2 请求体携内存 opaque RT
    alt 成功
        AS-->>SPA: 新 AT（B2 另含轮换后的新 opaque RT）
        AS-->>CK: B1 轮换 RT Cookie（HttpOnly，脚本不可读）
        SPA->>SPA: 覆盖内存 AT、丢弃旧 AT；pendingQueue 按序重放
    else invalid_grant / RT 重放 / 网络终失败
        AS-->>SPA: 错误（不重试同一凭证）
        SPA->>SPA: 清空内存态 + 定时器 + 队列；快照脱敏草稿 + 保存 return_to
        SPA->>U: 转 P-06 会话过期 / 重认证（B2 走重新授权或顶级导航静默认证）
    end
    end

    rect rgb(255,240,240)
    Note over U,AS: 全局登出 SLO（RP-Initiated + Back-Channel）
    U->>SPA: 点击登出
    SPA->>SPA: 清内存 / 定时器 / 队列 / 草稿 / BroadcastChannel 广播多标签
    SPA->>AS: GET /connect/logout?id_token_hint<br/>+ post_logout_redirect_uri(精确白名单) + state + CSRF
    AS->>AS: 销毁 SSO 会话 + 按 sid 批量吊销全部 RT 家族<br/>+ 写 jti 短期黑名单 + Back-Channel 广播
    AS-->>U: 清除 Cookie 并 302 /logged-out
    Note over SPA,GW: 前端被动感知（不接收 logout_token）：<br/>①下次业务请求 401（网关 jti 黑名单）→ 清态转 P-06<br/>②BroadcastChannel 同浏览器多标签同步<br/>③GET /api/v1/auth/session 轻量探测【待确认】<br/>④POST /api/v1/auth/logout 为 SPA 侧兜底入口<br/>禁用 iframe check_session_iframe / iframe prompt=none
    end
```

### 7.2 关键节点约束（Token 形态定稿）

| 节点 | 前端约束 | 出处 |
|---|---|---|
| **Token 三形态** | AT = JWT（RS256/ES256），15min【待确认】，**仅内存**；id_token = JWT，5min【待确认】，前端校验 `nonce/iss/aud/exp` 后丢弃、不用于 API 鉴权；RT = **opaque 不透明高熵随机串（不是 JWT）**，服务端仅存哈希，前端**不解析、不解码** | 基线 §13.4 / 架构卷 §4.2 |
| PKCE | 仅 `S256`；`crypto.subtle.digest('SHA-256')`；BASE64URL 无 padding；**单测断言**不出现 `response_type=token`、`grant_type=password`、`code_challenge_method=plain` | 基线 §6 US-04 |
| verifier 暂存 | 302 整页导航内存必丢 → 一次性 `sessionStorage` 存**仅事务参数**（TTL【待确认】、消费即删、绝不含 Token）。被否决：localStorage（长期残留）、纯内存（导航即丢）、iframe 方案 | 本卷设计，安全评审口径【待确认】 |
| 授权参数 | `client_id` / `redirect_uri` 构建期常量、精确白名单；`scope=openid profile`【待确认】；禁止从 query 拼接不可信值 | 架构卷 §7.2 |
| **凭据输入** | **不在本 SPA**：认证中心托管登录页承接；SPA 无 `type="password"` 输入 | 基线 §13.2 |
| 回调 | 校验 `state` 原样回传 + `nonce` 绑定 + **Mix-Up 防护**（`iss`/`state`/client 绑定关系）；**authorization code 一次性**，同一 code 绝不二次交换 | 架构卷 §7.2 |
| id_token | `IdTokenValidator` 校验 `nonce / iss / aud / exp`（`auth_time`【待确认】）后丢弃；签名校验归 IdP 信任链与网关侧，**前端不实现鉴权判定** | 基线 §13.4 |
| AT | 仅 Pinia 内存；`Authorization: Bearer` 由拦截器注入；不进任何持久化 / 日志 / 埋点 / URL | 基线 §6 / §13.4 |
| RT | B1 脚本完全不可读（HttpOnly Cookie）；B2 仅内存、绝不序列化、每次使用必轮换、旧 RT 立即丢弃 | 基线 §13.4 / §13.7 |
| 角色 | **AT 不放角色**；角色提示只取 `GET /api/v1/me`；由资源服务器按 `tid + sub` 实时查权限 | 基线 §13.4 / §13.6 |
| 登出 | 前端只做**本地态清理与引导**；生效判定归服务端（基线 §7.6 / 架构卷 §4.5 D-4）；前端不承诺「所有 RP 原子即刻拒绝旧 AT」 | 基线 §7.6 |
| BC Logout | 服务端到服务端，前端不接收 `logout_token`；通过 401 / BroadcastChannel / `GET /api/v1/auth/session` / `POST /api/v1/auth/logout` 配合 | 架构卷 §4.5 |

### 7.3 B1 / B2 分支差异对照表（Q-18 条件式，**不可写死**；已吸收基线 §13.7 澄清）

| 维度 | B1 同站（**主选，架构侧优先推荐**） | B2 跨站降级（须安全评审批准） |
|---|---|---|
| RT 载体 | `HttpOnly + Secure + SameSite=Lax` Cookie（`__Host-` 前缀、Domain 锁认证中心域、Path 收敛 `/oauth2/token`），**脚本不可读** | **前端 JS 内存持有 opaque RT**，禁止任何持久化 / 可读存储 / 全局变量；**页面刷新不恢复 RT**，改走重新授权或顶级导航静默认证 |
| 脚本可读 RT | 否 | **是** → **撤回**「脚本读取不到认证令牌」AC，改为「认证令牌不得落持久化/可读存储 + 补偿控制齐备 + 安全评审批准」；登记残余风险「XSS 可窃取内存态 RT」 |
| `/oauth2/token` 凭据 | `credentials: 'include'`；网关 `Allow-Credentials: true` 并回显具体 origin | 请求体携内存 opaque RT；`withCredentials=false`；网关 `Allow-Credentials: false`；精确 origin 白名单、禁 `*` |
| **J-3 跨应用免登** | 成立（同站第一方 Cookie） | **依然成立**：`GET /oauth2/authorize` 是跨站顶级导航 GET，`SameSite=Lax` SSO Cookie **仍会携带**；**S-2 ≥99.9% / S-3 P95 ≤2s 仍按原值判定**【待 Q-18 冻结】，**不降级、不标「待重新定义」、J-3 不删** |
| 静默认证机制 | `GET /api/v1/auth/session` / 顶级导航 `prompt=none` | **跨站顶级导航 `prompt=none` 可用**；**iframe 内 `prompt=none` / `check_session_iframe` 明确排除**（受第三方 Cookie 限制，不能作跨站解药） |
| **J-4 静默刷新** | 携 RT Cookie 自动刷新 | `/token` 的 fetch 凭据请求受第三方 Cookie 限制 → 正由 B2 降级解决：内存 opaque RT + 请求体传递 + 无凭据 CORS；静默刷新成功率 ≥99.9%【待确认】按原值判定（不重定义）；F5 后走重新授权/顶级导航静默认证，不计入同一分母【待确认口径】 |
| 页面刷新（F5） | AT 内存丢失，靠 RT Cookie 静默恢复 | AT 与 RT 双双丢失 → 重新授权或顶级导航静默认证（体验降级，登记但**不降级 S-2/S-3 指标**） |
| US-07 登出四要件 | 按基线 §6 原值 | 按基线 §13.7 **B-3 抽检口径**：四要件第 ② 项为「按 `sid`(+sub+tid) **批量吊销该会话下全部 RT 家族**」；对每一个已登记 RP 各抽一条登出后携旧 AT 请求断言下一次校验 401，并断言该 `sid` 下任一 RT 家族均不可再换发新 AT（前提 RP 在线且广播送达） |
| CSP / 补偿控制 | 严格基线（§9.1） | **额外严格化 + 11 项必选补偿控制（§9.5）+ 安全评审批准 gate** |
| 设备绑定 | 由服务端判定 | 设备指纹 + UA 粗粒度 + client_id 绑定，跨设备拒绝；前端**仅采集/透传信号、不判定**，字段与隐私口径【待确认】 |
| 代码组织 | 以 `TokenTransport` 策略接口抽象，由**配置驱动**选择实现 | 同左；**业务代码不出现 `if (B2)` 硬编码分支** |
| 冻结时点 | 免登成功率 / P95 等【待 Q-18 冻结】 | 同左，标「待冻结」但**指标数值不降级、判定句不变** |

> B3（BFF）本期**不在范围**，前端不预留任何与其耦合的实现（基线 D-3 / R-01 / §13.7 分支 3）。
> **可选增强**：DPoP（RFC 9449）绑定 Token 与密钥【待确认】，**不进 AC 硬门槛**。

---

## 8. 统一错误与会话过期态

### 8.1 错误码 → 用户可读文案映射表（**不白屏、不裸错误码**）

> 统一错误体 `{code, message, trace_id, details?}`（基线 §13.3）；OIDC 端点遵循 `{error, error_description, state}`（`state` 原样回传）。前端**不渲染后端 `message` / `error_description` 原文**（防信息泄漏 / 注入 / 账号枚举），一律走本地映射表；`trace_id` 仅用于排障复制，绝不含凭据。

| 类别 | 错误码 / HTTP | 用户可读文案（草案【待确认】） | 前端动作 | 可重试 | 体验层埋点 |
|---|---|---|---|---|---|
| 授权入口 | `login_required` | 「需要重新登录以继续」 | 重新发起授权跳转，保留 return_to | 是 | `rum.login_fail` / `rum.sso_denied` |
| 授权入口 | `interaction_required` | 「需要补充验证以继续」 | 重新发起授权跳转 | 是 | 同上 |
| 授权入口 | `access_denied` | 「你没有访问该应用的权限」 | 回 P-08 + 引导联系管理员 | 否 | `rum.sso_denied` |
| 授权入口 | `unauthorized_client` / `invalid_scope` / `invalid_request` | 「登录请求无效，请重新发起」 | 清事务态 → 重新授权 | 否 | `rum.login_fail` |
| 回调 | `state_mismatch` / `nonce_mismatch`（前端本地判定） | 「安全校验未通过，请重新登录」 | 清事务态 → P-01；**不重试同一 code** | 是（重新授权） | `rum.login_fail` |
| 令牌 | `invalid_grant`（PKCE 失败 / code 复用 / RT 重放） | 「登录状态已失效，请重新登录」 | 清态 → P-06 | 否 | `rum.token_refresh_reject` |
| 令牌 | `invalid_client` / `unsupported_grant_type` | 「登录服务暂时不可用，请稍后重试」 | P-05 + trace_id | 有限 | `rum.login_fail` |
| 令牌 | `invalid_token` / **401** | 「登录状态已过期」 | single-flight 刷新 → 重放；失败转 P-06 | 是（一次） | `rum.token_refresh_start/ok/reject` |
| 会话 | 401 `session_expired` / 419【待确认是否采用】 | 「登录状态已失效，已为你保留未提交内容」 | 快照草稿 → P-06 | 是（重认证） | `rum.session_expired_shown` |
| 权限 | **403（仅限本租户内 scope / 权限不足）** | 「你没有执行此操作的权限」 | 403 态；**不刷新、不重试** | 否 | `rum.api_error` |
| 越权 | **404（专用于伪造或越权指向他租户 tid / 跨租户资源）** | 「内容不存在或无权访问」 | 统一 404 态，**不泄露资源存在性** | 否 | `rum.api_error` |
| 配额 | **429（限流 / 配额超限）** | 「操作过于频繁，请稍后再试」 | 禁用提交 + `Retry-After` 倒计时【待确认】 | 是（倒计时后） | `rum.api_error` |
| 冲突 / 校验 | 409 / 422 | 「提交内容有误，请检查后重试」 | 表单内联错误 | 是 | `rum.api_error` |
| 服务端 | 5xx / **504 网关超时** | 「服务暂时不可用，请稍后重试」 | P-05 + trace_id + 有限退避 | 有限【待确认】 | `rum.api_error` |
| 网络 | 超时 / 断网 / CORS / CSP 违规 | 「网络连接异常，请检查后重试」 | 离线提示 + 重连后重放幂等请求 | 是 | `rum.api_error` |
| 凭据类（托管页） | 认证中心统一防枚举响应 | 「账号或密码错误」等（**由认证中心托管页渲染，非本 SPA**） | 前端不渲染、不采集明细 | — | 服务端 L1 `login_fail` |
| 找回 | 统一防枚举响应 | 「若账号存在，重置链接将发送」（认证中心托管页 / SPA 结果态一致） | 无论账号是否存在**同一文案**（US-02/10/21） | 否 | 服务端侧，前端不细分 |
| CSP | `securitypolicyviolation` | 不向用户展示细节 | 仅上报安全观测【待确认】 | 否 | `rum.csp_violation`【待确认登记】 |

### 8.2 HTTP 语义三分（基线 §14.1 C-1，前端错误归一化唯一口径）

| 状态 | 语义（**不合并**） | 前端动作 |
|---|---|---|
| **401** | 未认证 / AT 无效 | `refreshOnce()` → 成功重放队列；失败 → 清态 + P-06。**不展示裸 401** |
| **403** | **仅限本租户内** scope / 权限不足（主体合法、能力未授权） | 403 态；不刷新、不重试；记 `rum.api_error`。前端守卫仅 UX，后端 fail-closed |
| **404** | **专用于伪造或越权指向他租户 `tid`、或引用跨租户资源**（防资源存在性探测） | 统一「内容不存在或无权访问」，不区分存在性；同步由服务端记录越权告警 |
| **429** | 限流 / 配额超限 | 倒计时 + 禁用提交；不自动重试风暴 |
| **504** | 网关超时（保留） | P-05 + trace_id + 有限退避 |
| **419** | 非标准（部分框架用于 CSRF / 会话超时）。**是否采用由后端契约定【待确认】** | 错码归一化层与 401 会话过期**同路径**处理；前端不硬编码 419 语义 |
| **5xx / 网络** | 服务不可用 | P-05 + trace_id + 有限退避【待确认】 |
| `/api/v1/auth/session` 401 | 静默认证失败（`login_required`） | 非错误页：转交互登录（P-01）并保留 return_to；记 `rum.sso_denied` |

- 前端归一化层输出 `ApiError { code, httpStatus, traceId, retryable, userMessage }`。
- 禁止：错误信息回显账号是否存在、堆栈、Token、密码、内部主机名（基线 §13.3）。
- `trace_id` 由网关注入并贯穿全链路与审计；`X-Request-Id` 前端生成，关联口径【待确认】。

### 8.3 不静默丢失未提交上下文（US-24）

- **快照内容**：业务表单模型（**字段白名单**）+ 当前路由 + `return_to` + 滚动位置 + schema 版本 + `tid` + `userId` 指纹。
- **脱敏红线**：`password` / `oldPassword` / `newPassword` / `confirmPassword` / `token` / `code` / `code_verifier` / `state` / `nonce` / `access_token` / `refresh_token` / `id_token` / 凭据展示内容 **一律不进入快照**，由类型层 `DraftSnapshot` 排除 + 单测断言。SPA 侧本无密码字段，此约束同时防未来误引入。
- **存储**：优先 `errorStore` 内存；为跨 302 重认证导航，附**一次性 `sessionStorage` 备份**（键带随机后缀、TTL【待确认】、一次性消费、标注「非凭据草稿」）。
- **时机**：401 / 419 / 会话过期广播 / `visibilitychange` 隐藏前。
- **恢复**：重认证回到 `return_to` 后比对 `tid` + `userId` + 路由 + schema 版本，全部一致才回填并提示「已恢复未提交内容」；否则丢弃并提示。
- **清除**：恢复后 / 登出 / 切换租户 / TTL 过期 / 用户点「放弃草稿」。
- **埋点**（体验层、不含草稿内容）：`rum.session_expired_shown` / `rum.draft_saved` / `rum.draft_restored` / `rum.draft_discarded`【待确认登记】。
- **不承诺**：跨设备 / 跨浏览器 / 无痕模式恢复；敏感字段一律不保存。
- **被否决**：整份表单（含密码）序列化进 `sessionStorage`；上下文放 URL query；静默丢弃（违反 US-24）。

### 8.4 登录 / 登出 / 找回 / 租户切换交互汇总

| 流程 | 前端交互（正式端点） | 状态要点 |
|---|---|---|
| 登录 | P-01 入口 → 顶级导航 `GET /oauth2/authorize` → **认证中心托管登录页输凭据** → P-02 回调 → `POST /oauth2/token` → AT 内存 → `/portal` | 不白屏；凭据不在 SPA；error 统一文案 |
| 登出 | 清内存 → `GET /connect/logout`（`id_token_hint` + `post_logout_redirect_uri` + `state` + CSRF）→ `/logged-out`；兜底 `POST /api/v1/auth/logout` | 前端不判生效；被动感知转 P-06 |
| 找回 | P-03 入口 → 认证中心托管页（申请/新密码）→ P-04 链接校验与结果态 → `POST /api/v1/accounts/password/forgot` / `/reset` | 统一响应防枚举；链接失效/过期态 |
| 租户切换 | `TenantSwitcher` → `POST /api/v1/tenants/{tid}/switch` → **重新授权换发新 Token** → 覆盖内存 AT、清 `appListStore`、重放挂起队列 | 禁止静默跨租户；失败回滚 |

---

## 9. 安全前端落地

> 安全响应头由**服务端 / 网关注入**（基线 §13.8、架构卷 §4.6 / §7.1）；前端提供策略草案与前端侧配合要求，**不写部署脚本、不自行下发 CORS 或响应头**。

### 9.1 安全响应头与 CSP 草案

| 响应头 | 草案 / 要求 | 前端配合 |
|---|---|---|
| `HSTS` | TLS 1.2+ 强制、HTTPS 全链路 | 不产生 `http://` 资源或跳转；`upgrade-insecure-requests` |
| `CSP` | `default-src 'self'`；`script-src 'self'` + nonce / `strict-dynamic`，禁 `unsafe-inline` / `unsafe-eval`；`style-src 'self'`（组件库静态 CSS）；`img-src 'self' data: [CDN 精确域【待确认】]`；`font-src 'self' data:`；`connect-src 'self' https://{api-origin} https://{auth-origin} https://{rum-origin}`（精确白名单、禁 `*`）；**`object-src 'none'`**；**`base-uri 'none'`**；**`frame-src 'none'`**（禁 iframe，配合排除 `check_session_iframe`）；**`frame-ancestors` 限制**（防点击劫持，合法嵌入需精确白名单【待确认】）；`form-action 'self' https://{auth-origin}`；**启用 Trusted Types**；`report-uri` / `report-to`【待确认端点】 | 不用 `eval` / `new Function` / 内联事件 / `javascript:` URL；组件库不引入运行时样式注入；nonce 由网关注入并由构建产物消费【待确认】 |
| `X-Content-Type-Options` | `nosniff` | 静态资源 MIME 正确 |
| **`Referrer-Policy`** | **`no-referrer`** | 配合 `history.replaceState` 清 `code`/`state`，防 URL/Referer 泄漏 |
| `Permissions-Policy` | 最小化（禁不必要 API）【待确认清单】 | 不申请无关权限 |
| `CORS` | **网关统一**：精确 origin 白名单、禁 `*`；`Allow-Credentials: true` 时**回显具体 origin**；仅放行必要方法与头（`Authorization` / `Content-Type` / `X-Request-Id`）；预检缓存；后端不下放 CORS | 见 §9.3 |

### 9.2 通用前端安全（B1 / B2 皆适用）

| 项 | 落地 |
|---|---|
| Token 不落盘 | `localStorage` ✗｜`sessionStorage`（仅 PKCE 事务态 / 脱敏草稿白名单）｜`IndexedDB` ✗｜前端可写 Cookie ✗｜**URL / hash / Referer** ✗｜console / 日志 / 错误上报 / 埋点 / 崩溃栈 ✗｜组件 props / 全局事件总线 ✗｜生产公网 source map ✗｜DevTools `$state` 导出 ✗ |
| 防 XSS 输出编码 | 框架默认转义 + 输出编码；**禁止 `v-html` 承载后端/用户数据**（本期控制台无富文本场景）；富文本例外须 **DOMPurify** 白名单消毒【待确认】；`href`/`src` 协议白名单（`https:` 与站内相对路径，`img` 图标可 `data:`），禁 `javascript:` |
| 错误文案 | 本地映射表常量，**不渲染后端 `message` 原文**（防回显注入 / 信息泄漏 / 账号枚举） |
| SRI / 禁第三方脚本 | **全部前端依赖自托管**；任何跨源静态资源强制 `integrity` + `crossorigin`；Vite 产物 hash 化；**禁外部 CDN 脚本 / 分析 / 广告 / 客服 / 在线字体外链 JS**；RUM 自研 |
| 依赖供应链 | lockfile 锁定 + **SCA 扫描**【待确认】；SAST / 镜像扫描纳入 CI |
| 防 CSRF 配合 | `state` 绑定校验、`nonce` 绑定 id_token、PKCE（public client 无 secret）、`SameSite` Cookie、敏感请求自定义头触发预检、登出端点 CSRF Token；**不用 GET 做状态变更**；Origin/Referer 校验归服务端 |
| 回调 URL | 消费 `code`/`state` 后立即 `replaceState` 清除 |
| 防 Mix-Up | 校验 `iss` / `state` / client 绑定关系（架构卷 §7.2） |
| 前端不做鉴权判定 | 所有守卫 / 隐藏 / 二次确认为 UX 层；后端/网关 403/404 是唯一安全边界；前端不解码 JWT 判定权限 |

### 9.3 CORS 与凭据配置（**网关统一，前端不自行设计**）

| 分支 | 网关侧（冻结，前端不配置） | 前端侧唯一动作 |
|---|---|---|
| **B1 同站** | 精确 origin 白名单、禁 `*`；`Allow-Credentials: true` 且**回显具体 origin**；仅放行必要方法与头 | `credentials: 'include'`（Axios `withCredentials=true`）用于 `/oauth2/token` 等需携 RT / SSO Cookie 的请求 |
| **B2 跨站** | 精确 origin 白名单、禁 `*`；**`Allow-Credentials: false`** | **`withCredentials=false`**（`credentials: 'omit'`）；opaque RT 走请求体；`/oauth2/token` 不依赖凭据 Cookie |

- 前端**不发送**任何 `Access-Control-Allow-*` 头、**不**自行做预检处理、**不**下放 CORS 逻辑到业务代码。
- 前端**绝不发送自定义租户标识头覆盖**（基线 §13.2 / §13.6）；`tid` 只来自签名 Token 与 `GET /api/v1/me` 可信上下文。
- 公共请求头：`Authorization: Bearer <AT>`（仅内存读取）、`X-Request-Id`、`Content-Type: application/json`、`Accept`；CSRF 头【待确认是否由后端下发】。

### 9.4 B1 分支安全落地（基线）

`HttpOnly + Secure + SameSite=Lax` Cookie（脚本不可读）+ `state` / `nonce` + PKCE S256 + CSRF 自定义头 + §9.1 安全响应头 + §9.2 通用防护。AT 15min【待确认】、RT 按 `sid` 即时吊销（基线 §13.4 二级索引）。

### 9.5 B2 分支必选补偿控制 11 项（基线 §13.7 B-1 / 架构卷 §4.6，**条件式验收**）

| # | 必选控制 | 前端落点 |
|---|---|---|
| 1 | **RT 仅存 JS 内存且页面刷新不恢复**（改走重新授权或顶级导航静默认证）；禁止 `localStorage` / `sessionStorage` / `IndexedDB` / 可读 Cookie / URL / 全局变量 | `rtHolder` 独立模块闭包；`sessionHydrateGuard` B2 分支；§7.3 |
| 2 | RT 每次使用必轮换 + **旧 RT 复用吊销整个家族**（reuse detection），服务端记录 `family_id` / `token_hash` / `sid` | `refresh.ts`：新 RT 覆盖、旧 RT 立即丢弃；`invalid_grant` 不重试；前端配合不缓存、不用旧 RT 重试 |
| 3 | **设备 / 浏览器绑定**（设备指纹 + UA 粗粒度 + `client_id`，跨设备拒绝） | 前端**仅采集 / 透传信号、不判定**；判定归服务端；字段与隐私口径【待确认】 |
| 4 | `/oauth2/token` **CORS 精确 origin 白名单 + `Allow-Credentials: false` + `withCredentials=false` + 禁 `*`** | §9.3 拦截器按分支配置；Mock 桩额外断言 |
| 5 | **CSP 严格化**：`script-src 'self'` + nonce / `strict-dynamic`，禁 `unsafe-inline` / `unsafe-eval`；`object-src 'none'`；`base-uri 'none'`；`frame-ancestors` 限制；`connect-src` 仅网关 / 认证中心域；**Trusted Types** | §9.1；lint 禁 `eval` / 内联事件 / 运行时样式注入 |
| 6 | **禁外部 CDN 脚本 + 依赖自托管 + SRI + 依赖锁定与 SCA 扫描** | §9.2；构建产物自托管；CI SCA 门禁 |
| 7 | **框架转义 / 输出编码 / DOM XSS 消毒**（富文本用 DOMPurify 白名单） | §9.2；`v-html` 禁用 |
| 8 | **HSTS + HTTPS 强制 + `Referrer-Policy: no-referrer`**，防 URL / Referer 泄漏 | §9.1；`replaceState` 清 `code`/`state` |
| 9 | **日志与前端 RUM 埋点脱敏**：禁打印 / 上报 Token、`code`、`code_verifier`、密码；只记事件与耗时 | §9.2 / §11.5 payload 白名单 + CI 凭据扫描 |
| 10 | **AT 15min 短时效不变 + RT 家族可被服务端按 `sid` 即时吊销** | 前端不延长 AT 有效期、不缓存旧 AT；`LogoutHandler` 触发按 `sid` 批量吊销 |
| 11 | **安全评审批准为准入门槛（gate）**，未批准不得启用 B2；**登记残余风险「XSS 可窃取内存态 RT」** | 发布门禁；§13.3 RK-F8 / 残余风险登记 |

**B2 下 AC 改写（冻结项 6）**：

| 原 AC（撤回） | 定稿 AC |
|---|---|
| 「脚本读取不到认证令牌」 | 「**认证令牌不得落持久化 / 可读存储** + **补偿控制齐备（11 项）** + **安全评审批准**」 |

**可选增强**：DPoP（RFC 9449）绑定 Token 与密钥【待确认】，**不进 AC 硬门槛**。架构侧**不推荐 B2，优先 B1 同站子域**。

---

## 10. API 对接约定（前端消费视图，**正式端点契约**）

> 一律用**基线 §13.3 正式路径**（覆盖 §8 简写索引）；端点契约由架构/后端在 M0 冻结，前端只描述**消费方式**，不定义端点实现。

### 10.1 正式端点消费清单

| 正式端点（基线 §13.3） | 方法 | 前端调用方 | 请求要点 | 响应要点 | 凭据模式 | 主要错误 |
|---|---|---|---|---|---|---|
| `GET /oauth2/authorize` | GET（**顶级导航**，非 XHR） | P-01 / P-09 / 首屏 / B2 恢复 | `response_type=code`、`client_id`、`redirect_uri`（精确常量）、`scope`、`code_challenge`、`code_challenge_method=S256`、`state`、`nonce`、`prompt=none`（跨站顶级导航可用） | 302 `code` + `state` 或 `error` | SSO Cookie（顶级导航携带） | `invalid_request` / `unauthorized_client` / `access_denied` / `login_required` / `interaction_required` |
| `POST /oauth2/token` | POST | OIDC 适配层 / 刷新器 | `authorization_code`（+`code_verifier`）/ `refresh_token`；public client **无 `client_secret`**；B2 请求体携 opaque RT | `{access_token, token_type, expires_in, scope, id_token}`；B2 另含新 `refresh_token` | B1 `credentials=include`；B2 `omit` | `invalid_grant` / `invalid_client` / `invalid_request` |
| `GET /connect/logout` | GET（导航） | P-07 | `id_token_hint`、`post_logout_redirect_uri`（精确白名单常量）、`state`、CSRF | 302 `/logged-out` | SSO Cookie | `invalid_request` |
| `POST /api/v1/auth/logout` | POST | P-07 **SPA 侧兜底入口** | CSRF | 触发全局登出（SSO Cookie + 异步广播） | SSO Cookie + CSRF | 401 |
| `GET /api/v1/auth/session` | GET | 静默认证辅助 / 免登探测 / 会话过期配合 | — | 会话有效 / 401 `login_required` | SSO Cookie | 401 |
| `/api/v1/accounts/password/forgot`、`/api/v1/accounts/password/reset` | POST | P-03 / P-04 结果态（表单归认证中心托管域） | 申请：账号标识；重置：一次性令牌 + 新密码（**由托管页提交**） | **统一响应防枚举** | 匿名 + 一次性令牌 | 429 / 422 |
| `POST /api/v1/tenants/{tid}/switch` | POST | P-10 租户切换器 | 目标 `tid`（**不发送覆盖头**） | **重新授权换发新 Token** → 覆盖内存 AT | Bearer AT | 403 / 404 |
| `GET /api/v1/tenants/{tid}/audit-events` | GET | P-18 / P-24 | 分页 + 过滤（时间 / 动作 / 结果） | 分页列表 | Bearer AT；R2 仅本租户 | 403 |
| `GET /api/v1/me` | GET | 守卫链 / D5 / 全局头 | — | 用户档案 + `tid` + **角色提示** + 所属租户 | Bearer AT | 401 / 403 |
| `GET/POST /api/v1/tenants` | GET/POST | P-20 / P-21 | 各业务 DTO | 分页列表 / 操作结果 | Bearer AT（R3） | 403 |
| `GET/POST/DELETE /api/v1/tenants/{tid}/members` | * | P-16 | 各业务 DTO | 操作结果 | Bearer AT（R2） | 403 / 404 |
| `GET/POST /api/v1/clients` | GET/POST | P-22 / P-17 | `redirect_uri`、`allowed_origins`、logout URI、scope（精确白名单禁通配） | 客户端 DTO；**凭据一次性展示** | Bearer AT（R3） | 403 |
| `* /api/v1/{resource}` | * | P-08 / P-12~P-25 | 各业务 DTO（含 US-20 会话列表 / 登录记录、US-36 密钥轮换管理入口） | 分页列表 / 操作结果 | Bearer AT + `tid` + 对象归属 + RBAC | 401 / 403 / 404 / 429 |
| `GET /userinfo` | GET | **SPA 不重复调用** | — | OIDC 标准 UserInfo | Bearer AT | 401 `invalid_token` |
| `/.well-known/openid-configuration`、`/.well-known/jwks.json`（或 `/oauth2/jwks`） | GET | **SPA 不直接拉取**；issuer / 端点由构建期配置注入；JWKS 验签归网关 / 资源服务器 | — | 发现元数据 / 公钥（含 `kid`） | 匿名 | — |
| `POST /oauth2/revoke`、`POST /oauth2/introspect` | POST | **SPA 不直接调用**（需客户端认证 / 服务间 mTLS）；吊销由 `GET /connect.logout` 链路按 `sid` 批量完成 | — | — | 服务端 | — |
| `POST /connect/backchannel-logout` | POST | **服务端到服务端**，前端不消费 `logout_token` | `logout_token` 验签 | 200 / 400 / 401 | 服务端 | — |
| `POST /api/v1/accounts/register` | POST | **本期 Won't（Q-04 未改判）**，不建页面不调用 | — | — | — | — |
| `POST /api/v1/ai/invoke`、`GET /api/v1/ai/quota` | — | **本期不调用**（§12 仅预留） | — | — | — | — |

**前端不消费的端点说明（关闭初稿疑问 1）**：认证中心托管登录页的**凭据提交端点不在 SPA 消费清单内**（基线 §13.2）；SPA 只发起授权跳转与处理回调，凭据提交归认证中心域。因此初稿所列「交互登录表单提交端点缺失」不构成前端契约缺口。US-36 密钥轮换管理入口、US-20 会话列表 / 登录记录归属 `* /api/v1/{resource}`，其具体路径与 DTO 作为 M0 契约细化【待确认】登记（§13.2），不新增需求。

### 10.2 请求 / 响应结构约定

- 公共请求头：`Authorization: Bearer <AT>`（**仅内存读取**）、`X-Request-Id`、`Content-Type: application/json`、`Accept`；CSRF 头【待确认】。
- **禁止**：任何自定义租户标识头覆盖；凭据字段进入 URL / 日志 / 埋点 / 错误上报。
- **统一错误体**：`{code, message, trace_id, details?}`；OIDC 端点错误 `{error, error_description, state}`（`state` 原样回传）。**前端不渲染 `message` / `error_description` 原文**（§8.1）。
- 分页约定 `{items, page, page_size, total}`【待确认】。
- HTTP 语义按 §8.2 三分：`400` / `401` / `403`（本租户内权限不足）/ `404`（跨租户越权或资源不存在）/ `409` / `422` / `429` / `5xx` / `504`。
- 写操作幂等键（架构卷 §6）：非幂等请求重放须携带幂等键【待确认】。
- 前端归一化层 `ApiError { code, httpStatus, traceId, retryable, userMessage }`，显式兼容未来 `419`（不硬编码）。

### 10.3 Mock 契约桩方案（支撑 ② ∥ ③ 并行；正式路径）

| 层 | 方案 |
|---|---|
| 单一事实源 | M0 冻结的**行为级契约**：端点（§13.3 正式路径）+ 错误码 + Token 声明 + 状态转换 + SLO 广播格式 + 时序（基线 §13.1 Q-01 最终口径）；OpenAPI 3.x + JSON Schema；`openapi-typescript`【待确认】生成 DTO |
| 拦截层 | MSW【待确认版本】拦截 `/api/v1/**`、`/oauth2/**`、`/connect/**`；`VITE_MOCK` 开关；业务代码零侵入 |
| 场景桩 | 正常 / 空 / 逐错误码 / 429 / 401 / 403 / **404 跨租户** / 504 / 5xx / 网络超时 / 慢响应 / RT 重放 / 会话过期 / 越权 / 二次确认 / 租户切换换发 Token |
| OIDC 链路桩 | 模拟 `GET /oauth2/authorize` 302 → `callback?code&state`、`POST /oauth2/token` 交换（**断言 `code_verifier` 存在且 `S256`**）、id_token 声明校验、RT 轮换、`GET /api/v1/auth/session` 401 `login_required`、`GET /connect/logout` + `POST /api/v1/auth/logout` 兜底、跨站顶级导航 `prompt=none` 成功 / `login_required` 分支 |
| **托管登录页** | **不在 SPA Mock 范围**：认证中心托管页的凭据提交与错误文案由认证中心侧契约桩覆盖；SPA 只 mock 授权跳转与回调的 `error` 分支，凭据错误明细由服务端 L1 `login_fail` 承载 |
| 双分支桩 | B1 / B2 各一套 `TokenTransport` mock；B2 桩额外断言 `withCredentials=false`、`Allow-Credentials: false`、RT 为 opaque 且不落盘 |
| 一致性校验 | CI 用 spec 对 mock 响应做 schema 校验；契约变更 → 类型 + mock 同步再生成；漂移即失败 |
| **Mock 不得** | 不得放宽真实安全约束（CSP / 凭据 / Token 存储 / 事务态一次性）；不得把 Token 写进 mock 持久化；不得替代端到端 Cookie/CORS/证书/隐私模式验证 |
| 契约冻结前（RK-07） | **只做静态框架与错误态**，不写真实请求实现 |

### 10.4 联调计划与顺序

1. **M0 契约冻结**（主理人裁决正式端点 + 错误码表 + DTO + 状态转换）→ 生成类型与 MSW handlers。
2. 前端基于 Mock 完成 25 页五态、认证/刷新/登出全链路、B1/B2 双分支自测（不依赖后端）。
3. 后端按同一契约实现；按端点灰度开关逐端点从 Mock 切到真实端点。
4. 端到端联调：登录入口 → 授权跳转 → **认证中心托管登录页** → 回调换 Token → `GET /api/v1/me` → 门户清单 → J-3 免登跳转 → J-4 静默刷新与 401 重放 → 找回 → 租户切换（重新授权换发 Token）→ 租户控制台 → 平台控制台（二次确认 / 密钥轮换）→ 全局登出 → 被动会话过期。
5. **真实环境专项**（Mock 无法覆盖）：Cookie `SameSite` / 网关 CORS 预检 / CSP 与 SRI / 证书 / CDN 缓存 / WAF；**基线 §13.7 要求的跨站顶级导航携带 SSO Cookie（无 iframe）真实浏览器验证 + 主流浏览器隐私模式复核**【待确认】——与 Q-18 结论一并验证。
6. 安全与合规验收：越权用例（伪造租户头 → 404）、Token 不落盘静态扫描 + 运行时断言、埋点 payload 凭据扫描、L1 审计覆盖率（**前端不参与采集**）。

---

## 11. 前端工程化

### 11.1 目录结构

```
src/
├─ app/                       # 装配：createApp / 路由 / Pinia / 全局 provider
│  ├─ main.ts  App.vue  bootstrap.ts
│  └─ router/
│     ├─ index.ts  routes.{auth,portal,tenant,platform,account}.ts
│     └─ guards/  bootstrap / sessionHydrate / publicRoute / auth /
│                 tenantContext / roleHint / returnToRestore / afterEach
├─ stores/                    # Pinia（§6.1）
│  └─ session / tenant / appList / profile / error / config / ui
├─ auth/                      # 自研 OIDC 适配层（无第三方 OIDC 库、无凭据表单）
│  ├─ pkce.ts                 # Web Crypto SHA-256 + BASE64URL
│  ├─ transaction.ts          # 唯一 sessionStorage 白名单①：一次性 PKCE 事务态
│  ├─ idToken.ts              # IdTokenValidator：nonce/iss/aud/exp 校验后丢弃
│  ├─ oidc.ts                 # authorize / callback / token / logout 编排
│  ├─ tokenTransport.ts       # B1/B2 策略接口（配置驱动，业务不写死分支）
│  ├─ rtHolder.ts             # B2 内存 opaque RT 闭包（B1 不使用）
│  ├─ refresh.ts              # single-flight + Web Locks / BroadcastChannel 选主
│  ├─ sessionChannel.ts       # 跨标签登出 / 过期同步
│  └─ draft.ts                # 脱敏草稿快照（sessionStorage 白名单②）
├─ api/
│  ├─ http.ts                 # Axios + 拦截器 + pendingQueue 重放
│  ├─ errors.ts               # 错误码 → 文案映射 + ApiError 归一化（403/404 三分）
│  ├─ endpoints/             # 正式路径分域：auth / me / tenants / clients / audit / password
│  └─ types/                 # 由 OpenAPI 生成的 DTO（禁手写）
├─ mocks/                     # MSW handlers + fixtures + 场景切换
├─ telemetry/                 # 自研 RUM 采集器 + 事件常量 + payload 白名单
├─ components/
│  ├─ ui/  business/  layout/  auth/  console/     # 五层（§4.1）
├─ views/                     # 25 个页面，按域分目录 + 路由懒加载
├─ composables/               # useReturnTo / useDraftGuard / useDangerConfirm / useRum
├─ styles/                    # tokens.css（CSS 变量）/ themes / mixins
├─ locales/                   # 仅框架位：单一语言包，不实现切换
├─ agent/                     # §12 智能体边界占位：仅类型与适配接口，零实现
└─ types/  utils/  env.d.ts
tests/ unit/  component/  e2e/  contract/
```

### 11.2 代码规范与安全 lint

- ESLint + Prettier + `vue-tsc --strict`；提交规范与 CI 门禁【待确认】。
- **自定义安全 lint（硬性）**：禁止业务代码直接调用 `localStorage.*` / `sessionStorage.*`（仅 `auth/transaction.ts`、`draft.ts` 白名单）；禁止 `v-html`、`eval`、`new Function`、内联事件、外链脚本域、`javascript:` 字面量；禁止 `console.*` 输出含 token / verifier / code / state 的变量；禁止 `response_type=token`、`grant_type=password`、`code_challenge_method=plain` 字面量；**禁止 `type="password"` 输入出现在 SPA 组件**（凭据表单归认证中心托管，§2.2）。
- lockfile 锁定 + SCA 扫描【待确认】；生产禁用 DevTools、不上公网 source map。

### 11.3 环境变量与多环境配置隔离（US-33 Should）

- `.env.development` / `.env.test` / `.env.staging` / `.env.production` + `VITE_` 前缀，构建期注入。
- 仅放**非敏感**配置：API baseURL、issuer、`client_id`（公开）、`redirect_uri` 常量、feature flags、RUM 开关与采样率【待确认】、`VITE_MOCK`。
- **绝不放**：`client_secret`（public client 无此物）、任何密钥 / Token / RT、凭据。
- 每环境独立 `client_id` 与 `redirect_uri` 精确白名单（对齐基线 §13.8「全部精确白名单禁通配」）；生产配置由 CDN/WAF 注入而不打进包【待确认】。
- **禁止**运行时从远端拉配置再拼接 `authorize` URL（防篡改 / 开放重定向）。

### 11.4 构建产物 / CDN / 缓存 / 性能与监控（全部【待确认】）

| 项 | 策略 |
|---|---|
| 产物 | Vite hash 化文件名；按路由 code-splitting；`vendor` 分包；组件库按需引入；`index.html` 与 Service Worker 设 `no-cache`，静态资源 `immutable` + `max-age`【待确认】 |
| 部署 | CDN/WAF 前置（基线 §7.1）；**全部依赖自托管 + SRI**；CSP / nonce / 安全响应头由网关注入【待确认】；source map 不外发 |
| 首屏 | 登录入口页零重依赖、预连接 `preconnect` / `dns-prefetch`【待确认】、骨架屏、大表虚拟滚动、埋点 `requestIdleCallback` / `sendBeacon` 批量上报【待确认】 |

**性能与监控表（全部【待确认】，非承诺）**

| 指标 | 目标 | 优化手段 |
|---|---|---|
| 端到端登录 P95（含公网 RTT 与前端渲染） | ≤ 1.5s【待确认】 | 登录入口页极简包、预连接、骨架、CDN、避免长任务 |
| **S-3 SSO 免登跳转 P95（含 RP 侧渲染）** | **≤ 2s【待确认，随 Q-18 冻结】** | 顶级导航 + `SameSite=Lax` SSO Cookie 减少往返；**B2 下仍按原值判定，不降级、不重定义** |
| 静默刷新成功率 | ≥ 99.9%【待确认】 | 提前刷新窗口 `expiresAt - skew`【待确认】、single-flight 去重、跨标签选主、有限退避 |
| 刷新期间业务请求失败率 | ≤ 0.1%【待确认】 | `pendingQueue` 重放、幂等键、非幂等请求不自动重放 |
| **S-2 登录 / 免登成功率** | ≥ 99.5% / **≥ 99.9%【待确认，随 Q-18 冻结】** | 五态可重试、防重复提交、统一文案；**B2 下仍按原值判定**；分母口径见 §11.5 |
| LCP / INP / CLS | 【待确认】 | 路由懒加载、虚拟滚动、骨架固定尺寸、`prefers-reduced-motion` |
| 首屏 JS 体积 / 单 chunk 上限 | 【待确认】 | code-splitting、按需组件、tree-shaking、体积预算 CI 门禁 |
| CSP 违规数 / Token 落盘事件 | 0（安全红线） | §9 lint + CI 静态扫描 + E2E 运行时断言 |

### 11.5 RUM 体验埋点清单（**与服务端 L1 安全审计分两层，不重复采集、不承载凭据原文**）

> **命名空间**：前端体验事件统一加 `rum.` 前缀（逻辑事件名保持清单原名），payload 固定带 `layer: 'rum'`；服务端 **L1 10 类**（`login_success` / `login_fail` / `logout` / `token_issue` / `token_refresh` / `token_revoke` / `password_change` / `tenant_switch` / `member_role_change` / `key_rotate`）由后端写入审计库，**前端不重复上报**，两层仅通过 `trace_id` 关联。

| 事件（清单原名 → 上报名） | 触发点 | 关键字段（白名单） | 用途 / 分母 |
|---|---|---|---|
| `login_start` → `rum.login_start` | 进入 P-01 登录入口 / 首屏发起授权跳转 | `ts`, `trace_id`, `entry` | 登录漏斗起点 |
| `login_success` → `rum.login_success` | P-02 回调交换成功 | `ts`, `duration_ms`, `trace_id` | 登录成功率 / P95 分子 |
| `login_fail` → `rum.login_fail` | **SPA 可观测**的失败：回调 `error=*` / `state` 不符 / token 交换失败 | `ts`, `error_class`, `trace_id` | 真实失败（与放弃区分） |
| `login_abandon` → `rum.login_abandon` | **SPA 可观测**的放弃：进入登录入口后未发起跳转即离开 / 超时【待确认阈值】 | `ts`, `dwell_ms` | **主动放弃**，从分母剔除 |
| `sso_start` → `rum.sso_start` | 点击应用（P-09） | `ts`, `app_id`, `trace_id` | 免登次数 |
| `sso_silent_ok` → `rum.sso_silent_ok` | 免登前 `GET /api/v1/auth/session` 探测有效 / 顶级导航 `prompt=none` 成功 | `ts`, `duration_ms`, `trace_id` | 免登成功率 / P95 分子 |
| `sso_denied` → `rum.sso_denied` | 会话无效 `login_required` / `access_denied` | `ts`, `reason_class`, `trace_id` | 免登拒绝率 |
| `token_refresh_start` → `rum.token_refresh_start` | 刷新触发（定时器 / 401 / 前台恢复） | `ts`, `trigger`, `trace_id` | 静默刷新成功率分母 |
| `token_refresh_ok` → `rum.token_refresh_ok` | 刷新成功 | `ts`, `duration_ms`, `coalesced_count`, `trace_id` | 分子 |
| `token_refresh_reject` → `rum.token_refresh_reject` | `invalid_grant` / RT 重放 / 终失败 | `ts`, `reason_class`, `trace_id` | 失败率 |
| `page_view` → `rum.page_view` | `afterEach` | `route_id`, `ts` | 页面级 P95 归因 |
| `api_error` → `rum.api_error` | 403 / 404 / 429 / 504 / 5xx / 网络 | `http_class`, `error_class`, `trace_id` | 刷新期间失败率归因 |
| `web_vitals` → `rum.web_vitals` | LCP / INP / CLS | `metric`, `value` | 体验基线 |
| `session_expired_shown` / `rum.draft_saved` / `rum.draft_restored` / `rum.draft_discarded` | P-06 / 草稿快照生命周期 | `ts`, `trace_id`（**不含草稿内容**） | US-24 验收 |
| `rum.csp_violation`【待确认登记】 | CSP 报告 | `directive`, `blocked_uri_host` | 安全观测 |
| `rum.agent_*` | **本期零采集** | — | 演进预留命名，不进 L1 分母（基线 §14.1 C-3） |

**托管登录页带来的可观测边界（冻结项 1，必须显式声明）**：

| 事件层 | 可观测内容 | 归属 |
|---|---|---|
| 前端 RUM | 入口发起、回调结果、端到端耗时、SPA 侧放弃（未发起跳转即离开） | 前端采集 |
| 服务端 L1 审计 | **认证中心托管页内的凭据校验失败明细、锁定、限流结果**（`login_fail` 的 `result` 字段）、托管页内放弃 | 后端采集，**前端不重复、不补采、不臆造** |
| 关联 | 两层通过 `trace_id` 关联；`ip` / `ua` 由服务端采集，前端不采 | 基线 §7.9 / §7.8 |

> 若后续「品牌化 / 自定义登录域」使托管页由本 SPA 以 branded 子应用形式承载【待确认】，则上述可观测边界与埋点口径须重新冻结，本期按「不在 SPA」处理。

**分母口径【待确认】**：登录成功率 = `rum.login_success` / (`rum.login_start` − `rum.login_abandon`)；静默刷新成功率 = `rum.token_refresh_ok` / `rum.token_refresh_start`；免登 P95 终点信号【待确认】。

**payload 白名单 / 禁止字段**：
- 允许：`ts`, `layer`, `trace_id`, `duration_ms`, `route_id`, `app_id`, `error_class`, `http_class`, `result`, `coalesced_count`, Web Vitals 数值。
- **禁止（基线 §13.7 B-1 第 9 项）**：Token、`code`、`code_verifier`、`state`、`nonce`、密码、`Authorization` 头、完整 URL query、完整 Token、用户明文标识【待确认隐私口径，倾向哈希或不采】。
- **采集前剥离**：回调页 URL、`error_description` 原文、后端 `message` 原文、Referer 中的 query（`Referrer-Policy: no-referrer` 配合）。
- 单测断言：任意事件 payload 序列化后不含凭据字段；CI 对上报体做凭据扫描。
- L2 清单「演进预留」栏（`ai_invoke` / `ai_context_inject` / `ai_tenant_deny` / `ai_output_guard_reject` / `ai_sensitive_action`）与本期实际产生的 L2 分列，避免混为一谈（基线 §14.2）。

---

## 12. 智能体接入边界（本期仅预留，零实现）

> 基线 §9 / §4 / §14.1 C-2~C-5：本期**仅文档化边界、不实现 / 零模型调用、零编排、零提示词、零 `/api/v1/ai/**` 请求**；不引入任何 LLM SDK；②③ 不新增任何 AI 入口。

| 扩展点 | 本期状态 | 未来契约（不实现） |
|---|---|---|
| 路由槽 `/agent/*` | **不注册任何视图**；`VITE_FEATURE_AGENT=false`【待确认】 | 懒加载 chunk + 导航菜单开关 |
| `src/api/agent/` 适配层 | 仅类型声明与客户端骨架，**不发请求** | `POST /api/v1/ai/invoke`、`GET /api/v1/ai/quota`（占位，标「仅占位，不实现、不联调」） |
| `StreamRenderer` 接口 | 仅定义接口 | 未来须覆盖智能体特有状态：**流式输出 / 工具调用中 / 中断与重试 / 引用溯源 / 长内容分段**；SSE 或 WebSocket【待确认】 |
| 认证上下文 | 复用同一内存 AT | 由**确定性代码**在服务端注入并校验签名 `tid` 与身份（`aud` 含 ai-gateway 或后续 Token Exchange）；前端**不得**自行拼装身份 / 租户声明；越权 fail-closed 并告警 |
| 故障隔离区分（C-2） | 本期不涉及 | **「存量业务请求 vs 新发起 AI 调用」**：业务侧存量 AT + 本地 JWKS 验签享有故障隔离豁免；新发起 AI 调用依赖在线内省 / 配额服务且涉及出网与计费，**不享受豁免**，认证中心故障即熔断、快速失败、不降级放行 |
| 敏感动作人工确认 | 复用 `SensitiveActionConfirm` | 模型输出不得直接触发权限 / 记账 / 审计写入，须人工确认 + 确定性校验 |
| 埋点命名空间 | 预留 `rum.agent_*` / L2 `ai_*` 五个演进预留命名，**本期零采集、不进 L1 分母**（C-3） | 配额、延迟、中断率 |
| 控制台配额 / 审计展示位 | 预留卡片位，不接数据 | 租户管理员可见配额与用量 |
| 演进触发条件 | **T1（基础工程验收通过，含依赖清单 9 项全具备）+ T2（明确首个智能体场景与可度量验收指标）为唯一硬触发条件，「与」关系**，沿用基线 §9 原样不变；Q-18 / 合规口径为「演进前置检查项」，措辞固定为「**启动演进设计前须完成确认，不另设独立阻塞门**」，不与 T1/T2 并列、不写入本期验收（C-4） | — |

**边界红线**：本卷不定义任何模型、提示词、编排或 AI 网关实现；`src/agent/` 仅含类型与注释占位，CI 可扫描确保本期无 `/api/v1/ai/` 实际调用；供应商密钥仅内部托管，**绝不下发前端**（基线 §13.8）。

---

## 13. 风险与【待确认】清单

### 13.1 Q-18 同站结论对前端的影响（阻塞第一位，已按基线 §13.7 更新）

| 影响面 | B1 同站（主选） | B2 跨站 | 前端应对 |
|---|---|---|---|
| RT 载体与脚本可读性 | HttpOnly Cookie，脚本不可读 | 内存 opaque RT，脚本可读 → **撤回「脚本读不到认证令牌」AC**，改按补偿控制验收 | `TokenTransport` 策略接口，配置驱动，**不写死** |
| **J-3 免登 / S-2 / S-3** | 按基线原值 | **依然成立，仍按原值判定**（≥99.9% / P95 ≤2s）【待 Q-18 冻结】；**不降级、不重定义、J-3 不删** | 跨站顶级导航 GET 携 `SameSite=Lax` SSO Cookie；真实浏览器 + 隐私模式复核【待确认】 |
| **J-4 静默刷新** | RT Cookie 自动刷新 | `/token` fetch 凭据受限 → 内存 RT + 请求体 + `Allow-Credentials: false` 降级解决；成功率 ≥99.9%【待确认】按原值判定 | 双分支 `TokenTransport` + single-flight |
| 页面刷新 | 静默恢复 AT | 重新授权或顶级导航 `prompt=none`（体验降级登记，**不降级 S-2/S-3 指标**） | 双分支 E2E 覆盖 |
| 静默认证机制 | `/api/v1/auth/session` / 顶级导航 `prompt=none` | 顶级导航 `prompt=none` 可用；**iframe `prompt=none` / `check_session_iframe` 明确排除** | 守卫链 + Mock 桩覆盖 |
| US-07 四要件 | 按基线 §6 原值 | 按 **B-3 抽检口径**（按 `sid` 批量吊销全部 RT 家族） | E2E 按 RP 逐条断言 |
| CSP / 补偿控制 | 严格基线（§9.1） | 额外严格化 + **11 项必选 + 安全评审批准 gate** | §9.5 门禁 |
| 冻结时点 | 免登成功率 / P95 等随 Q-18 冻结 | 同左 | 文档与代码均标注，不擅自改指标 |

### 13.2 【待确认】登记清单（初稿待裁决疑问已按基线 §14 全部关闭，此处仅登记假设前提）

| # | 项 | 影响 |
|---|---|---|
| 1 | **Q-18 SPA 与认证中心是否同站（同 eTLD+1 子域）** | 决定 §7.3 全部分支、免登指标冻结时点、安全评审门禁；M0 阻塞第一位 |
| 2 | **品牌化 / 自定义登录域**（是否与本 SPA 同 eTLD+1、是否允许自定义品牌模板、视觉与无障碍一致性规范） | 冻结项 1；若托管页改由本 SPA branded 子应用承载，§2.2 / §11.5 可观测边界须重新冻结 |
| 3 | UI / 视觉规范、品牌、明暗主题、多租户白标；**组件库最终自选** | §4.3 令牌为占位草案；§1 #6 推荐待冻结 |
| 4 | 浏览器兼容范围 / 信创或旧版浏览器 / Trusted Types 支持矩阵 | Web Crypto、Web Locks、BroadcastChannel、AbortController 可用性；PKCE SHA-256 **无法降级**，不兼容只能阻断 |
| 5 | 无障碍基线等级（WCAG 2.2 AA？国内标准？）与 axe 工具；托管页一致性 | §4.4 验收判定 |
| 6 | 会话时长 / AT 15min / id_token 5min / RT 7d·30d / SSO 30min·8h | 前端定时器 `skew`、草稿 TTL、倒计时【待确认】 |
| 7 | 会话列表 / 登录记录（US-20）、密钥轮换管理（US-36）的具体路径与 DTO；RUM 上报通道 | 归属 `* /api/v1/{resource}` / M0 契约细化与配置骨架，不新增需求 |
| 8 | PKCE 事务态与脱敏草稿一次性 `sessionStorage` 的安全评审口径 | 基线禁止的是「认证令牌」落盘；事务参数 / 非凭据草稿为白名单；若评审要求零 Web Storage，需认证中心配合一次性 `state` Cookie（属后端契约变更，经主理人中转） |
| 9 | 419 是否采用；CSRF Token 是否由后端下发；`X-Request-Id` 与 `trace_id` 关联口径 | §8.2 / §9.3 归一化层 |
| 10 | 设备绑定信号字段与隐私口径（B2）；DPoP 可选增强是否启用 | §9.5 #3 / §7.3 |
| 11 | 免登 P95 终点信号由谁上报；登录 / 刷新成功率分母口径；托管页内放弃是否计入分母 | §11.5 指标可验收性；不得重复采集 |
| 12 | 埋点采样率、上报批量、留存口径；`tid` / 用户标识是否哈希 | §11.5 隐私最小化 |
| 13 | 非幂等请求重放是否具备幂等键；重放次数 / 队列上限 / 退避次数 | §6.2 |
| 14 | 限流 `Retry-After` 倒计时展示；`login_abandon` 超时阈值 | §8.1 / §11.5 |
| 15 | 二次确认敏感操作清单（US-23）具体范围；是否需双人复核 | P-23 / `SensitiveActionConfirm` |
| 16 | 找回通道（本期假设邮箱）、链接有效期、密码策略强度基线 | P-03/P-04 结果态文案 |
| 17 | 接入应用清单与 `redirect_uri` / `allowed_origins` 精确白名单（免登矩阵） | P-08/P-09 联调工作量 |
| 18 | 多语言框架位 / MFA 扩展点启用时点（**本期不实现**） | 范围防蔓延（RK-08） |
| 19 | 所有性能 / 体积 / 断点 / 版本数值 | 全文【待确认】，冻结后才转基线 |

### 13.3 前端风险清单

| # | 风险 | 影响 | 缓解 |
|---|---|---|---|
| RK-F1 | Q-18 未定就与 B1 强耦合 | 结论翻转导致认证层返工 | `TokenTransport` 策略接口 + 配置驱动 + 双分支 E2E；J-3 指标不降级 |
| RK-F2 | B2 页面刷新丢 RT | 体验降级 | 重新授权 / 顶级导航静默认证（§7.3）；登记但不改指标 |
| RK-F3 | 前端守卫被误当鉴权 | 越权事故 | 显式文档 + `roleHintGuard` 命名 + E2E「绕过守卫直连他租户资源 → 404」 |
| RK-F4 | 契约未冻结即开工（RK-07） | 页面返工 | M0 冻结前只做静态框架与错误态；MSW 契约桩 + CI 漂移校验 |
| RK-F5 | 组件库运行时样式注入破坏严格 CSP | B2 补偿控制失效 | 选型阶段淘汰 CSS-in-JS（§1 #6） |
| RK-F6 | 上下文快照误存凭据 | 凭据落盘 | `DraftSnapshot` 类型排除 + lint（禁 `type=password`）+ 单测 + 白名单 |
| RK-F7 | 埋点重复采集 / 承载凭据 / 臆造托管页失败明细 | 口径混淆与泄漏 | `rum.` 命名空间 + 两层事件表 + §11.5 可观测边界 + CI 凭据扫描 |
| RK-F8 | B2 补偿控制未获安全评审 | 违规上线 | **安全评审批准为 gate**，未批准不得启用；登记残余风险「XSS 可窃取内存态 RT」 |
| RK-F9 | 智能体边界被误解为本期交付 | 范围蔓延 | §12 零实现 + feature flag 默认关 + CI 扫描 `/api/v1/ai/`；T1+T2 唯一硬触发 |
| RK-F10 | 第三方脚本 / 供应链投毒 | Token 被窃 | 禁三方 + 全部自托管 + SRI + lockfile + SCA + CSP `connect-src` 白名单 |
| RK-F11 | 多标签并发刷新触发 RT 家族误吊销 | 全站会话中断 | Web Locks / BroadcastChannel 跨标签选主（§6.2） |
| RK-F12 | 开放重定向 / `code` 泄漏 | 凭据外泄 | §5.3 白名单 + `replaceState` 清 URL + `Referrer-Policy: no-referrer` + `frame-ancestors` |
| RK-F13 | 托管登录页与本 SPA 品牌/无障碍不一致，用户误判钓鱼 | 体验与信任 | §2.2 品牌化【待确认】+ 视觉与无障碍一致性纳入验收【待确认】 |

---

> 本卷为**设计文档**，不含实现代码、不含后端实现、不含建表 DDL、不含部署脚本；不新增需求；所有数值均为假设前提【待确认】。
> **Phase 4 汇编以本文件为唯一前端侧输入**；`SSO-Frontend-v1.0.md`（初稿）作废，不得混用。
