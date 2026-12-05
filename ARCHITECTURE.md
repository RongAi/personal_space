# Personal Space · 工程架构说明

> 本文是 `personal_space` Monorepo 的完整工程架构说明，对应已冻结的设计定稿（基线 + 8 份分卷）。
> 范围：系统上下文、模块职责、技术选型、认证与多租户、数据模型、接口契约、部署、安全红线、里程碑路线图。
> 设计源文档见根 `README.md` 末尾的「设计文档源」清单；本文为工程化落地摘要，冲突以定稿为准。

---

## 1. 系统上下文

面向公网外部客户的 SaaS「智能体应用」。系统边界内：

```
                    ┌──────────────────────────────────────────────┐
   公网客户(Web/小程序) │              API 网关 (SCG 4, :8080)            │
                    │   鉴权/限流/CORS 精确白名单/trace 透传            │
                    └───────┬──────────────────────┬─────────────────┘
                            │/api/v1/** (AT 验签)    │/oauth2/** · /.well-known/**
                ┌───────────▼─────────┐   ┌────────▼──────────┐
                │ 后端核心 server-core │   │ 认证中心 sso (:9000)│
                │ 资源服务器 :8081      │◄──┤ OIDC Provider      │
                │ 多租户行级隔离         │   │ 5 大自研扩展点      │
                └──────┬────────┬──────┘   └─┬─────────┬────────┘
                       │        │             │         │
                ┌──────▼──┐ ┌───▼────┐  ┌─────▼────┐ ┌──▼───────┐
                │ MySQL 8 │ │ Redis7 │  │ MySQL 8  │ │ Redis 7  │
                │ sso_core│ │ (共享) │  │ sso_audit│ │ (共享)   │
                └─────────┘ └────────┘  └──────────┘ └──────────┘
```

- 前端（`web/`）经网关访问后端；登录页由认证中心托管，前端不自建密码表单。
- 小程序（`miniprogram/` 预留）经同一条网关 + OIDC 链路接入，tid 来源统一。

---

## 2. 模块职责

### ① sso/ — 统一登录认证中心
独立 Spring Boot 应用（端口 9000）。基于 **Spring Authorization Server 1.3** 自建 OIDC Provider，不直接使用 SAS 默认实现，在其上实现生产必需的 5 大自研扩展点（本期为接口桩，M1 起实现）：

1. **`SigningKeyRepository`** — KMS/Vault 托管签名密钥持久化（M1 重启演练硬门槛，禁内存 JWK）。
2. **`RefreshTokenRotationService`** — RT 轮换 + 重放检测 + `sid→家族集合` 吊销。
3. **`BackChannelLogoutService`** — SLO `logout_token` 广播与重试。
4. **`TokenCustomizer`** — 注入 `tid` 声明、scope 最小化收敛。
5. **`MultiTenantLoginResolver`** — 多租户登录识别、客户端按租户注册。

签发：AT = JWT（RS256/ES256，tid/sub/jti/sid/scope，不含角色）15min；RT = opaque 哈希（7 天滑动 / 30 天绝对）；统一 SSO 会话服务端状态（空闲 30min / 绝对 8h）。

### ② web/ — 前端页面工程
独立 Vue 3 + Vite 4 + TS 应用（端口 5173）。安全红线落地：认证中心托管登录页（`LoginEntryPanel` 仅「前往登录」按钮，不渲染密码表单）；OIDC 授权码 + PKCE S256；state/nonce/code_verifier 一次性存 `sessionStorage`，回调后立即清除；AT 仅存 Pinia 内存（刷新即丢，B1 下 RT 走 HttpOnly Cookie）；`/api` 经网关。

### ③ server/ — 后端核心应用（Maven 多模块）
- `server-common`：统一响应体 `ApiResponse` / 错误码 / 全局异常 / 租户上下文 `TenantContext`（空值 fail-closed）。
- `server-gateway`：Spring Cloud Gateway 4（reactive，端口 8080）；全局过滤器 `TraceIdFilter`（trace 透传）、`JwtAuthFilter`（占位：本地 JWKS 验签 + jti 黑名单 + tid 透传，TODO 实现）；路由 `/api/v1/**→core`、`/oauth2/**·/.well-known/**→sso`；CORS 精确 origin 白名单。
- `server-core`：资源服务器 + 模块化单体（端口 8081）；本地 JWKS 验签；`JwtAuthenticationConverter` 从 JWT 提取 `tid` 写入 `TenantContext`；MyBatis-Plus `TenantLineInnerInterceptor` 自动注入 `tenant_id`，7 张平台级表白名单排除；Flyway 管理 `core`/`audit` 双迁移；示例 `/api/v1/me`（无 token → 401）验证鉴权链路。

### ④ miniprogram/ — 小程序扩展预留
仅占位 + 接入契约（`INTEGRATION.md`）。后续走 `/api/v1/miniprogram/login`（须先冻结契约）接入，与 Web 共用统一认证、tid 来源、L1 审计与越权矩阵。

---

## 3. 技术选型（冻结）

见 [docs/adr/ADR-0001-tech-stack.md](./docs/adr/ADR-0001-tech-stack.md)。核心：Java 17 / Spring Boot 3.3 / Spring Security 6 / SAS 1.3 / SCG 4 / MyBatis-Plus 3.5 / MySQL 8 / Redis 7 / Flyway / Docker+K8s；前端 Vue 3 + Vite 4 + TS；契约 OpenAPI 3.1；测试 JUnit 5 + Testcontainers。被否决备选（Boot 2.7 / Keycloak / JPA / 每租户独立库 / Kafka 等）见 ADR。

---

## 4. 认证与授权（基线 §6）

- **协议**：OIDC（授权码 + PKCE S256 强制）；禁 implicit / ROPC。
- **登录页**：认证中心唯一托管，前端不实现账号密码（HC-1 红线）。
- **Token 安全**：AT 仅浏览器内存；RT 走 HttpOnly Cookie（B1）或小程序安全存储（B2），脚本不可读；RT 每次使用必轮换，旧 RT 复用 → 吊销整族 + 安全事件。
- **全局登出四要件**：SSO 会话销毁 / 按 `sid` 批量吊销 RT 家族 / AT 短期 jti 黑名单 / Back-Channel Logout 广播。
- **角色不进 AT**：按 `tid+sub` 实时查 `role_policy`，权限变更即时生效。
- **密钥轮换**：`/api/v1/admin/keys/rotate`，`reason_code` 区分 `ROUTINE`（不中断）/ `EMERGENCY`（立即下线 + 强制重认证）。

---

## 5. 多租户隔离（基线 §13.6，US-09）

MySQL 8 无内核层行级隔离，靠 **6 项等价强制控制** 达成「跨租户越权事件 = 0」：
1. MyBatis-Plus 拦截器自动注入 `AND tenant_id = :current`，`TenantContext` 空即抛异常 fail-closed。
2. 应用连接账号权限收敛：业务账号不授审计库任何权限。
3. SQL 内 tid 与上下文不一致即抛异常 + 告警。
4. CI 静态扫描检查漏加 tid（构建期硬阻断）。
5. 事务级 `TenantContext` + 连接借出钩子。
6. 越权自动化用例矩阵（5 类，每类断言他租户数据 0 条）。

配套：唯一键/主查询索引首列恒为 `tenant_id`；缓存 key 前缀 `tenant:{tid}:`；跨租户访问返回 **404**（防存在性探测）。验证脚本见 [sql/verify/isolation-matrix.sql](../sql/verify/isolation-matrix.sql)。

---

## 6. 数据模型（21 张物理表）

见 [docs/database/design-spec.md](./docs/database/design-spec.md)。7 张平台级表（无 `tenant_id`）+ 13 张租户作用域表（`tenant_id NOT NULL`）+ 1 张独立审计库表 `sso_audit.audit_event`（append-only，按月 RANGE 分区，CHECK 锁死 L1 10 类封闭清单）。命名：Token/审计/Redis 用 `tid`，业务库列用 `tenant_id`，`tid ≡ tenant_id`。脚本见 [sql/](../sql/)。

---

## 7. 接口契约（Apifox）

见 [docs/apifox/management-spec.md](./docs/apifox/management-spec.md)。契约源 [contracts/openapi.yaml](../contracts/openapi.yaml)（OpenAPI 3.1，M0 冻结）导入 Apifox；变更须先改契约 → 同步 Apifox → 改实现 → CI 契约漂移校验。端点分 OIDC / 账户与租户 / 管理运维 / 业务 / AI 预留五类；统一错误体；AI 端点本期仅占位零实现。

---

## 8. 部署与可观测

本地联调：[deploy/docker-compose.yml](../deploy/docker-compose.yml)。生产：Docker + K8s + 多可用区；密钥全走 KMS/Vault；网络面隔离（`/admin`、`/actuator`、`/internal` 仅内网）；OTel 统一 trace/metrics/logs；滚动发布先认证中心后业务，JWK 新旧并存。CI 7 阶段串行链见 [deploy/README.md](../deploy/README.md)。

---

## 9. 安全红线（不可裁剪）

- HC-1：前端/小程序不得自建账号密码登录表单，登录页由认证中心托管。
- RK-02/RK-05：私钥/数据库密码/客户端密钥禁硬编码、禁入代码库、禁入镜像，走 KMS/Vault。
- RK-07：接口/契约变更必须走契约冻结流程，未冻结一律拒绝合并。
- AT 仅内存；RT 脚本不可读；精确白名单（redirect_uri / allowed_origins / post_logout）字节级匹配。
- 审计 append-only；平台级事件 `tid='platform'`，独立平台审计账号跨租户聚合。
- 跨租户访问统一 404，不回显资源存在性。

---

## 10. 里程碑路线图（与交付方案对齐）

| 里程碑 | 内容 | 准出 |
|---|---|---|
| **M0** | 契约冻结 + 工程初始化（本期） | OpenAPI/库表/架构文档冻结；四模块骨架可独立编译；首次提交 |
| **M1** | SAS 之上实现 5 大扩展点之一：KMS 持久化密钥 + 重启演练硬门槛 | 重启 Token 不失效；JWK 私钥不入库 |
| **M2** | RT 轮换/重放检测、SLO 四要件、登录风控四级限流、审计分流与投递 | US-09 越权矩阵全绿；L1 审计 10 类全覆盖 |
| **M3** | 密钥轮换 ROUTINE/EMERGENCY、MFA 演进位、RUM + 安全运营可视化 | 密钥演练通过；安全事件 SLO 达标 |
| **M4** | 生产部署、灾备、等保合规审计、AI 端点最小可用联调（如启动） | 准生产验收 |

---

## 11. 本期交付边界（诚实声明）

已完成：工程目录结构、4 子模块可编译骨架（sso 启动 OIDC 生效 / server 三模块 BUILD SUCCESS / web vite build 成功）、Git 仓库与约定式提交配置、OpenAPI 契约、MySQL 21 表 DDL + 演示数据 + 越权验证矩阵、Apifox/数据库/Git 规范文档、架构说明、小程序预留接入契约、首次约定式提交。

**未完成（需后续里程碑或外部输入）**：
- 5 大自研扩展点为接口桩，未实现（M1+）。
- 网关 `JwtAuthFilter` 真实 JWKS 验签 / jti 黑名单消费为占位（M2）。
- MySQL / Redis 未实际连接执行建表（连接信息未提供；脚本已就绪，提供后可用 MySQL 插件执行或 `docker-compose` 自动初始化）。
- Apifox 项目未实际同步（项目 ID / Token 未提供；契约文件已就绪，提供后可用 Apifox 插件导入比对）。
- 前端 `type-check` 在本机 Node 14 下因 `vue-tsc` 依赖使用 `??=` 而无法运行（工具链限制，非源码缺陷；Node ≥18 可正常执行）。
- 生产 K8s 清单、CI 流水线、完整测试用例（M2/M4）。
