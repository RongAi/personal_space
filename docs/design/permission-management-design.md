# 权限管理模块 · 总体设计与实施规划

> 版本：v1.1（评审确认）
> 范围：应用管理、权限管理、模块管理三大子域
> 状态：设计已确认，开发暂缓（待排期启动 P0）
> 评审记录：2026-11-26 确认 D1（SSO 权威源）、D2（多角色 + 兼容单角色）、D3（复用 `oidc_client`）
> 适用系统：`sso`（认证中心）、`server-restart`（管理后台 BFF）、`web`（管理端 SPA）、`reboot_core` / `sso_core` 数据库

---

## 0. 结论摘要

推荐采用「**租户 → 应用 → 模块 → 权限点**」四级资源模型，把当前分散、硬编码的权限判断升级为可配置 RBAC：

1. **权限权威源放在 SSO**：`sso_core` 承载应用注册、角色、权限点、用户-角色关系；`server-restart` 通过只读数据源查询、通过 SSO 内部管理 API 写入，不跨库直写。
2. **应用即 OIDC 接入应用**：复用现有 `oidc_client` 表并扩展 `app_code`、`app_type`、`version`；不另建重复的应用表。
3. **模块通过 `app_code` 逻辑关联应用**：`rb_module` 增加 `app_code`，模块管理只负责业务模块元数据、归属规则与启停，不承担任务调度和权限定义。
4. **多角色 + 数据范围**：保留 `membership.role_code` 作为兼容/主角色展示，新增 `rbac_membership_role` 支持多角色；`rbac_role_scope` 支持按应用/模块委派管理员。
5. **统一权限点编码**：`{appCode}:{moduleCode}:{action}`，同一套编码同时服务 API、菜单、按钮，避免三份配置漂移。
6. **前后端双重校验**：后端 `@RequirePermission` + 拦截器为最终裁决；前端只做导航/按钮显隐，不承担安全职责。

---

## 1. 现状盘点

### 1.1 已有能力

| 能力 | 现状 | 位置 |
|---|---|---|
| 身份与租户 | `app_user` / `membership` / `tenant`，JWT 携带 `sub`、`tid` | `sql/core/V1__schema.sql` |
| 角色 | `membership.role_code`，实际只使用 `tenant_admin` / `member` | 同上 |
| 角色策略表 | `role_policy.permissions` JSON 存在，但**没有任何代码读取** | 同上 |
| 接入应用表 | `oidc_client` + `oidc_client_endpoint` + `oidc_client_scope` + `client_secret_rotation` | 同上 |
| OIDC 客户端 | Spring Authorization Server 使用**内存** `InMemoryRegisteredClientRepository`，仅注册 `rp-portal` | `sso/.../AuthorizationServerConfig.java` |
| 管理端鉴权 | `AdminAuthorizationFilter` 对所有 `/api/restart/admin/**` 强制 `tenant_admin`；控制器再调用 `ActorFactory.admin(jwt)` | `server-restart/.../config`、`service/ActorFactory.java` |
| 用户管理 | 管理端已支持用户增删改、重置密码；写操作经 SSO 内部管理 API 代理 | `AdminService`、`SsoAdminAccountClient` |
| 模块管理 | `rb_module` 完整 CRUD + 定时任务自动归属；模块有 `enabled`、`version` | `sql/restart/V4__task_module.sql`、`TaskService` |
| 管理端导航 | “权限管理”为无路由占位；“应用管理”不存在；“模块管理”位于“扩展”分组 | `web/src/views/admin/AdminView.vue` |

### 1.2 差距与问题诊断

| 编号 | 问题 | 影响 | 严重度 |
|---|---|---|---|
| I-01 | **应用管理缺失**：`oidc_client` 表存在但无 CRUD API；授权服务器仍用内存客户端，改库不生效 | 无法新增/停用接入应用，应用管理只是空壳 | 严重 |
| I-02 | **权限模型名存实亡**：`role_policy.permissions` 未被读取，实际只有 `role_code == tenant_admin` 二元判断 | 无法表达细粒度权限，所有管理权限只能全有或全无 | 严重 |
| I-03 | **单角色限制**：`membership.role_code` 单值 | 无法同时具备“应用管理员 + 审计只读”等组合角色 | 高 |
| I-04 | **模块与应用无关联**：`rb_module` 无 `app_code` | 无法按应用隔离模块，也无法按应用授予管理员 | 高 |
| I-05 | **跨库写入路径缺失**：`server-restart` 对 `sso_core` 只读 | 应用/角色/权限写操作没有合法通道，直连写库会破坏职责边界 | 高 |
| I-06 | **管理接口保护粒度过粗**：整个 `/admin/**` 只认 `tenant_admin`，且新增端点无强制权限声明 | 无法支持委派管理员；新增接口容易漏配权限 | 高 |
| I-07 | **权限变更无失效机制**：没有权限缓存与版本号设计 | 角色调整后需重启或等待不可控的时间才生效 | 中 |
| I-08 | **审计缺口**：只有任务执行日志，应用/角色/权限/模块变更无审计轨迹 | 无法追责与回溯 | 中 |
| I-09 | **菜单/按钮/API 权限未统一编码**：前端导航硬编码，后端无权限点字典 | 三处各配一份，必然漂移 | 中 |
| I-10 | **信息架构与新三域不一致**：权限管理占位、模块管理在“扩展” | 用户找不到入口，三域关系不清晰 | 中 |

---

## 2. 范围与边界

### 2.1 三大子域定义

| 子域 | 一句话定义 | 核心对象 | 权威数据源 |
|---|---|---|---|
| **应用管理** | 管理“哪些系统可以接入 SSO、以什么身份和回调地址接入” | 接入应用（OIDC Client）、回调白名单、scope、客户端密钥 | `sso_core.oidc_client*` |
| **权限管理** | 管理“谁在什么范围内能做什么” | 权限点、角色、角色-权限、成员-角色、数据范围 | `sso_core.rbac_*` |
| **模块管理** | 管理业务能力的元数据、归属规则与启停 | 业务模块、关键词/任务类型规则、模块状态 | `reboot_core.rb_module` |

### 2.2 边界矩阵（做什么 / 不做什么）

| 能力 | 应用管理 | 权限管理 | 模块管理 |
|---|---|---|---|
| 接入应用注册、回调地址、scope、密钥轮换 | ✅ | ❌ | ❌ |
| 应用启停、应用删除保护 | ✅ | ❌ | ❌ |
| 权限点字典维护、自动同步 | ❌ | ✅ | ❌ |
| 角色 CRUD、角色-权限配置 | ❌ | ✅ | ❌ |
| 用户-角色分配、最后管理员保护 | ❌ | ✅ | ❌ |
| 按应用/模块的数据范围委派 | ❌ | ✅ | ❌ |
| 业务模块 CRUD、归属规则、启停 | ❌ | ❌ | ✅ |
| 模块下任务统计、删除保护 | ❌ | ❌ | ✅（统计） |
| 定时任务的 cron、执行、日志 | ❌ | ❌ | ❌（归任务管理） |
| 用户账号生命周期（创建/禁用/重置密码） | ❌ | ❌（只做授权） | ❌（归用户管理） |

### 2.3 与现有功能的关系

- **用户管理 vs 权限管理**：用户管理负责账号生命周期；权限管理负责“给账号授什么角色”。用户详情页可以提供“分配角色”快捷入口，但接口归属权限域，避免两套授权逻辑。
- **模块管理 vs 任务管理**：模块只维护元数据、归属规则和启停；任务仍由任务管理维护 cron、执行器、日志。模块停用不影响已有任务配置，但会阻止新任务自动归属到该模块。
- **应用管理 vs SSO 登录**：应用管理修改的是 `oidc_client` 与端点白名单，下一次授权请求即生效；已签发 Token 不受影响，停用应用需同时撤销其 refresh token 家族（后续增强）。

### 2.4 优化调整建议（相对原始划定范围）

| 编号 | 调整 | 原因 |
|---|---|---|
| O-01 | 采用“租户 → 应用 → 模块 → 权限点”四级模型 | 解决 I-04，明确三层资源的从属关系 |
| O-02 | 应用复用 `oidc_client`，不新建 `app_registry` | 现有表已具备租户维度、端点、scope、密钥轮换，避免重复建模 |
| O-03 | 权限管理独立于用户管理，只负责角色与授权 | 解决职责重叠，避免用户模块膨胀 |
| O-04 | 模块管理与任务管理解耦 | 模块是资源容器，任务调度是执行域，混在一起会导致权限粒度混乱 |
| O-05 | 权限点由应用/模块注册表自动同步，支持少量自定义点 | 解决 I-09，避免菜单、按钮、API 三份配置漂移 |
| O-06 | 保留 `role_code` 兼容，新增多角色，用特性开关灰度 | 降低对现有登录/管理端的破坏 |
| O-07 | 管理端导航重组为“用户与权限 / 应用管理 / 业务模块” | 解决 I-10，让三域入口符合心智模型 |

---

## 3. 总体架构

### 3.1 分层与部署

```mermaid
flowchart LR
    subgraph Browser["浏览器"]
        SPA["web 管理端 SPA"]
    end

    subgraph RESTART["server-restart :8082"]
        BFF["Admin BFF\n权限拦截器 / 应用代理 / 模块服务"]
        READER["SSO 只读数据源\nreboot_sso_reader"]
        MODDB[("reboot_core\nrb_module / rb_task")]
    end

    subgraph SSO["sso :9000"]
        AUTH["OIDC 授权服务器\nJdbcRegisteredClientRepository"]
        ADMINAPI["内部管理 API\n/internal/admin/**"]
        SSODB[("sso_core\noidc_client* / rbac_*")]
    end

    SPA -->|"Bearer JWT\n/api/restart/admin/**"| BFF
    BFF -->|"只读查询"| READER
    READER --> SSODB
    BFF -->|"读写"| MODDB
    BFF -->|"X-Internal-Token 代理写"| ADMINAPI
    ADMINAPI --> SSODB
    AUTH --> SSODB
    SPA -->|"PKCE 登录"| AUTH
```

**关键约束**：

- `server-restart` 对 `sso_core` **只读**，不新增写权限；所有应用/角色/权限写操作走 SSO 内部管理 API。
- `sso` 是权限权威源；`server-restart` 只做解析、缓存、裁决和代理。
- `reboot_core` 只存业务模块与任务，不复制角色/权限数据。

### 3.2 权威数据源与读写路径

| 数据 | 读路径 | 写路径 |
|---|---|---|
| 应用 `oidc_client` | restart 只读库 / SSO 自身 | restart → SSO `/internal/admin/apps` |
| 权限点 `rbac_permission` | restart 只读库 | restart → SSO `/internal/admin/permissions` |
| 角色 `rbac_role` | restart 只读库 | restart → SSO `/internal/admin/roles` |
| 成员角色 `rbac_membership_role` | restart 只读库 | restart → SSO `/internal/admin/members/{id}/roles` |
| 模块 `rb_module` | restart 业务库 | restart 直写 |
| 登录凭据 | SSO | SSO |

### 3.3 核心数据流

**A. 登录与权限加载**

```mermaid
sequenceDiagram
    participant U as 用户
    participant W as web SPA
    participant S as sso
    participant R as server-restart
    participant DB as sso_core(只读)

    U->>W: 访问 /admin
    W->>S: PKCE 授权码登录
    S-->>W: JWT(sub, tid)
    W->>R: GET /api/restart/me
    R->>DB: membership + rbac_membership_role + rbac_role_permission
    R-->>W: 用户信息 + roles + permissions + apps
    W-->>U: 按 permissions 渲染导航与操作按钮
```

**B. 角色授权**

```mermaid
sequenceDiagram
    participant A as 管理员
    participant W as web SPA
    participant R as server-restart
    participant S as sso(内部管理 API)
    participant DB as sso_core

    A->>W: 给成员勾选角色
    W->>R: PUT /admin/members/{id}/roles
    R->>R: 校验 sso:role:assign + 最后管理员保护
    R->>S: PUT /internal/admin/members/{id}/roles
    S->>DB: 事务写 rbac_membership_role + audit_outbox + 版本号+1
    S-->>R: 200
    R-->>W: 200
    W->>R: 重新 GET /me 刷新权限
```

**C. 应用接入**

```mermaid
sequenceDiagram
    participant A as 管理员
    participant R as server-restart
    participant S as sso 内部管理 API
    participant DB as sso_core

    A->>R: POST /admin/apps
    R->>R: 校验 sso:app:create
    R->>S: POST /internal/admin/apps
    S->>DB: 写 oidc_client + endpoints + scopes（同一事务）
    S->>DB: audit_outbox(app_create) + rbac_version+1
    S-->>R: 应用详情（confidential 客户端返回一次性 secret）
    R-->>A: 201
```

**D. 模块维护**

```mermaid
sequenceDiagram
    participant A as 管理员
    participant R as server-restart
    participant M as reboot_core
    participant S as sso 内部管理 API

    A->>R: POST /admin/modules {appCode, code, ...}
    R->>S: GET /internal/admin/apps/{appCode}（校验应用存在）
    R->>M: INSERT rb_module(app_code=...)
    R->>S: POST /internal/admin/permissions/sync
    S-->>R: 权限点已按新模块补齐
    R-->>A: 201
```

---

## 4. 功能清单

### 4.1 应用管理

| 功能 | 说明 | 优先级 |
|---|---|---|
| 应用列表 | 按状态、类型、关键字筛选；显示 clientId、应用名、类型、状态、最近变更 | P1 |
| 新建应用 | 向导：基本信息 → 回调白名单 → scope → 密钥策略 | P1 |
| 应用详情 | 基本信息、端点白名单、scope、密钥轮换历史、状态 | P1 |
| 编辑应用 | 名称、类型、PKCE、回调地址、scope；乐观锁 | P1 |
| 启停应用 | 停用后拒绝新的授权请求；已签发会话按策略保留/撤销 | P1 |
| 密钥轮换 | confidential 客户端生成新 secret，返回一次性明文，保留重叠期 | P2 |
| 删除保护 | 有模块引用、活跃 refresh token 家族或未过期授权码时禁止删除，提示先停用 | P1 |
| 回调白名单校验 | 精确匹配、禁止通配符、禁止 fragment、必须 https（本地开发例外） | P1 |

### 4.2 权限管理

| 功能 | 说明 | 优先级 |
|---|---|---|
| 权限点目录 | 按“应用 → 模块 → 操作”树形展示；区分 API/MENU/BUTTON | P1 |
| 权限点同步 | 从应用注册表与模块注册表自动补齐/停用权限点 | P1 |
| 角色列表 | 内置角色与自定义角色分组；显示成员数、权限数 | P1 |
| 新建/编辑角色 | 名称、描述、状态、数据范围；内置角色不可删除 | P1 |
| 角色权限矩阵 | 勾选权限点；保存时整体替换；乐观锁 | P1 |
| 成员授权 | 给成员分配多个角色；展示权限并集预览 | P1 |
| 最后管理员保护 | 不得移除最后一个有效 `tenant_admin` | P1 |
| 数据范围 | 角色可限定到指定应用/模块 | P2 |
| 授权变更审计 | 记录操作者、目标、前后差异 | P2 |

### 4.3 模块管理

| 功能 | 说明 | 优先级 |
|---|---|---|
| 模块卡片/列表 | 显示图标、名称、所属应用、任务数、启停状态 | P0（已有，增强） |
| 新建/编辑模块 | 编码、名称、描述、所属应用、关键词、任务类型、排序、启停 | P0（已有，增强） |
| 应用归属 | 新增 `appCode` 字段并在表单中选择 | P1 |
| 删除保护 | 模块下有任务时 409；被角色权限引用时提示先清理 | P0（已有，增强） |
| 模块权限联动 | 模块编码变更时同步权限点前缀 | P2 |
| 任务统计与跳转 | 显示任务总数/启用数，跳转任务页并带模块筛选 | P0（已有） |

### 4.4 公共能力

| 功能 | 说明 |
|---|---|
| 权限拦截 | 后端统一注解 + 拦截器，默认拒绝 |
| 权限缓存 | 60s TTL + 写后本地失效；后续可接 Redis 广播 |
| 错误码规范 | 403 `PERMISSION_DENIED`，409 冲突，502 上游错误 |
| 审计 | 应用/角色/授权/模块变更写审计事件 |
| 启动自检 | 启动时校验所有 `/admin/**` 端点是否声明权限，缺失则快速失败（测试环境） |

---

## 5. 角色与权限模型

### 5.1 权限点编码规范

```
{appCode}:{moduleCode}:{action}
```

- `appCode`：应用编码，默认等于 `client_id`，例如 `rp-portal`。
- `moduleCode`：业务模块编码；应用级操作用 `app`，任务用 `task`，角色用 `role`。
- `action`：`read` / `create` / `update` / `delete` / `run` / `approve` / `publish` / `assign` / `rotate-secret` / `sync`。
- 通配：`*` 表示任意段，例如 `rp-portal:*:*`、`*:*:read`。

示例：

| 权限点 | 含义 |
|---|---|
| `rp-portal:task:create` | 创建定时任务 |
| `rp-portal:module:update` | 修改业务模块 |
| `rp-portal:content:approve` | 审批内容 |
| `sso:app:create` | 新建接入应用 |
| `sso:role:assign` | 给成员分配角色 |
| `sso:permission:sync` | 同步权限点 |

### 5.2 内置角色

| 角色编码 | 名称 | 默认权限 | 数据范围 |
|---|---|---|---|
| `tenant_admin` | 租户管理员 | `*:*:*` | 全租户 |
| `app_admin` | 应用管理员 | `{app}:*:*` + `sso:app:read` + `sso:role:read` | 指定应用 |
| `module_editor` | 模块运营 | `{app}:{module}:read/update` + `{app}:task:*` | 指定模块 |
| `auditor` | 审计只读 | `*:*:read` + `sso:audit:read` | 全租户或指定应用 |
| `member` | 普通成员 | `{app}:portal:read` | 仅本人相关 |

> 内置角色 `builtin=1`，不可删除；可复制为自定义角色后调整。

### 5.3 角色-权限映射矩阵

| 权限类别 | tenant_admin | app_admin | module_editor | auditor | member |
|---|---|---|---|---|---|
| 应用管理 `sso:app:*` | ✅ | 只读 | ❌ | 只读 | ❌ |
| 角色管理 `sso:role:*` | ✅ | 只读 | ❌ | 只读 | ❌ |
| 权限点维护 `sso:permission:*` | ✅ | ❌ | ❌ | 只读 | ❌ |
| 模块管理 `{app}:module:*` | ✅ | ✅ | 指定模块 | 只读 | ❌ |
| 任务管理 `{app}:task:*` | ✅ | ✅ | 指定模块 | 只读 | ❌ |
| 内容管理 `{app}:content:*` | ✅ | ✅ | 指定模块 | 只读 | 自助 |
| 用户管理 `{app}:user:*` | ✅ | ❌ | ❌ | 只读 | ❌ |
| 大模型 `{app}:llm:*` | ✅ | ✅ | ❌ | 只读 | ❌ |
| 门户 `{app}:portal:*` | ✅ | ✅ | ✅ | 只读 | ✅ |

### 5.4 数据范围

- `tenant_admin` 不写 `rbac_role_scope` 记录，表示全租户。
- `app_admin` / `module_editor` / 自定义角色通过 `rbac_role_scope(scope_type, scope_code)` 限定：
  - `APP` + `appCode`：该应用内全部模块。
  - `MODULE` + `moduleCode`：该模块。
- 权限裁决 = **功能权限命中** 且 **数据范围命中**。
- 查询层统一注入 `app_code IN (...)` / `module_code IN (...)`，避免只在 Controller 判断。

### 5.5 权限点清单（首期）

| 应用 | 模块 | 动作 |
|---|---|---|
| `sso` | `app` | read, create, update, delete, rotate-secret |
| `sso` | `role` | read, create, update, delete, assign |
| `sso` | `permission` | read, sync |
| `sso` | `audit` | read |
| `rp-portal` | `module` | read, create, update, delete |
| `rp-portal` | `task` | read, create, update, delete, run |
| `rp-portal` | `content` | read, create, update, delete, approve, publish |
| `rp-portal` | `user` | read, create, update, delete, reset-password |
| `rp-portal` | `llm` | read, update, test |
| `rp-portal` | `portal` | read |

> 后续新增应用/模块时，通过“权限点同步”自动补齐 `{app}:{module}:read/create/update/delete` 基础动作，业务专属动作可手工补充。

---

## 6. 数据模型

### 6.1 ER 关系

```mermaid
erDiagram
    TENANT ||--o{ APP : "拥有"
    APP ||--o{ APP_ENDPOINT : "回调白名单"
    APP ||--o{ APP_SCOPE : "scope"
    APP ||--o{ MODULE : "逻辑关联 app_code"
    TENANT ||--o{ ROLE : "租户角色"
    ROLE ||--o{ ROLE_PERMISSION : "包含"
    PERMISSION ||--o{ ROLE_PERMISSION : "被授予"
    MEMBERSHIP ||--o{ MEMBERSHIP_ROLE : "拥有"
    ROLE ||--o{ MEMBERSHIP_ROLE : "分配给"
    ROLE ||--o{ ROLE_SCOPE : "数据范围"
    MODULE ||--o{ TASK : "包含"
```

### 6.2 sso_core 新增/扩展（草案）

```sql
-- V3__rbac_app.sql
USE sso_core;

-- 1) 应用扩展：应用编码作为权限点前缀
ALTER TABLE oidc_client
  ADD COLUMN app_code    VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NULL
      COMMENT '应用编码，权限点前缀' AFTER client_id,
  ADD COLUMN app_type    VARCHAR(16) CHARACTER SET ascii COLLATE ascii_bin NOT NULL DEFAULT 'WEB'
      COMMENT 'WEB / MINIPROGRAM / SERVICE / MOBILE' AFTER app_code,
  ADD COLUMN description VARCHAR(200) NOT NULL DEFAULT '' COMMENT '应用说明' AFTER client_name,
  ADD COLUMN version     BIGINT UNSIGNED NOT NULL DEFAULT 1 COMMENT '乐观锁' AFTER status,
  ADD UNIQUE KEY uk_oidc_client_app (tenant_id, app_code);

UPDATE oidc_client SET app_code = client_id WHERE app_code IS NULL;
ALTER TABLE oidc_client MODIFY app_code VARCHAR(32)
  CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '应用编码，权限点前缀';

-- 2) 权限点字典
CREATE TABLE rbac_permission (
  perm_code   VARCHAR(96) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT 'app:module:action',
  app_code    VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  module_code VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL DEFAULT '*',
  action      VARCHAR(24) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  name        VARCHAR(64) NOT NULL,
  perm_type   VARCHAR(16) CHARACTER SET ascii COLLATE ascii_bin NOT NULL DEFAULT 'API'
      COMMENT 'API / MENU / BUTTON',
  builtin     TINYINT(1) NOT NULL DEFAULT 0,
  status      VARCHAR(16) CHARACTER SET ascii COLLATE ascii_bin NOT NULL DEFAULT 'active',
  sort_order  INT NOT NULL DEFAULT 100,
  created_at  DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at  DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (perm_code),
  UNIQUE KEY uk_perm_segment (app_code, module_code, action),
  KEY idx_perm_module (app_code, module_code, status),
  CONSTRAINT chk_perm_type CHECK (perm_type IN ('API','MENU','BUTTON')),
  CONSTRAINT chk_perm_status CHECK (status IN ('active','disabled'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='权限点字典；API/菜单/按钮共用一套编码';

-- 3) 角色定义（租户级）
CREATE TABLE rbac_role (
  id          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  tenant_id   VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  role_code   VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  name        VARCHAR(64) NOT NULL,
  description VARCHAR(200) NOT NULL DEFAULT '',
  builtin     TINYINT(1) NOT NULL DEFAULT 0,
  status      VARCHAR(16) CHARACTER SET ascii COLLATE ascii_bin NOT NULL DEFAULT 'active',
  version     BIGINT UNSIGNED NOT NULL DEFAULT 1 COMMENT '乐观锁',
  created_by  VARCHAR(64) NOT NULL DEFAULT 'system',
  created_at  DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at  DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  UNIQUE KEY uk_rbac_role (tenant_id, role_code),
  KEY idx_rbac_role_status (tenant_id, status),
  CONSTRAINT chk_rbac_role_status CHECK (status IN ('active','disabled'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='租户级角色定义；builtin=1 不可删除';

-- 4) 角色-权限
CREATE TABLE rbac_role_permission (
  tenant_id  VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  role_code  VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  perm_code  VARCHAR(96) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  created_by VARCHAR(64) NOT NULL DEFAULT 'system',
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (tenant_id, role_code, perm_code),
  KEY idx_rp_perm (perm_code),
  CONSTRAINT fk_rp_role FOREIGN KEY (tenant_id, role_code)
    REFERENCES rbac_role (tenant_id, role_code) ON DELETE CASCADE,
  CONSTRAINT fk_rp_perm FOREIGN KEY (perm_code)
    REFERENCES rbac_permission (perm_code) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='角色权限集合；保存时整体替换';

-- 5) 成员-角色（多角色）
CREATE TABLE rbac_membership_role (
  tenant_id     VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  membership_id BIGINT UNSIGNED NOT NULL,
  role_code     VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  assigned_by   VARCHAR(64) NOT NULL DEFAULT 'system',
  assigned_at   DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (tenant_id, membership_id, role_code),
  KEY idx_mr_role (tenant_id, role_code),
  CONSTRAINT fk_mr_member FOREIGN KEY (membership_id)
    REFERENCES membership (id) ON DELETE CASCADE,
  CONSTRAINT fk_mr_role FOREIGN KEY (tenant_id, role_code)
    REFERENCES rbac_role (tenant_id, role_code) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='成员多角色；membership.role_code 保留为主角色兼容字段';

-- 6) 角色数据范围
CREATE TABLE rbac_role_scope (
  tenant_id  VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  role_code  VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  scope_type VARCHAR(16) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT 'APP / MODULE',
  scope_code VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT 'appCode / moduleCode',
  PRIMARY KEY (tenant_id, role_code, scope_type, scope_code),
  CONSTRAINT fk_rs_role FOREIGN KEY (tenant_id, role_code)
    REFERENCES rbac_role (tenant_id, role_code) ON DELETE CASCADE,
  CONSTRAINT chk_scope_type CHECK (scope_type IN ('APP','MODULE'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='委派管理员的数据范围；无记录表示全租户';

-- 7) 权限版本（缓存失效）
CREATE TABLE rbac_version (
  tenant_id  VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  version    BIGINT UNSIGNED NOT NULL DEFAULT 1,
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (tenant_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='权限变更版本号；读取方按版本或 TTL 失效缓存';
```

### 6.3 reboot_core 扩展（草案）

```sql
-- V5__module_app.sql
USE reboot_core;

ALTER TABLE rb_module
  ADD COLUMN app_code    VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL
      DEFAULT 'rp-portal' COMMENT '所属应用编码（逻辑外键，不建跨库 FK）' AFTER code,
  ADD COLUMN module_type VARCHAR(16) CHARACTER SET ascii COLLATE ascii_bin NOT NULL
      DEFAULT 'BUSINESS' COMMENT 'BUSINESS / CONTENT / SYSTEM' AFTER description,
  ADD KEY idx_rb_module_app (app_code, enabled, sort_order);

-- 可选：模块变更审计
CREATE TABLE IF NOT EXISTS rb_admin_audit (
  id          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  actor_sub   VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  actor_name  VARCHAR(128) NOT NULL DEFAULT '',
  action      VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  target_type VARCHAR(24) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  target_id   VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  detail      JSON NULL,
  created_at  DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  KEY idx_rb_audit_actor (actor_sub, created_at),
  KEY idx_rb_audit_target (target_type, target_id, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci
  COMMENT='管理端模块/权限代理操作审计（可选，P2）';
```

### 6.4 迁移与回填

1. 执行 `sso_core` 迁移：建表、扩展 `oidc_client`、回填 `app_code = client_id`。
2. 回填内置角色与权限点：
   - 5 个内置角色写入 `rbac_role`（`t_personal`）。
   - 按第 5.5 节写入 `rbac_permission`。
   - `tenant_admin` 授予 `*:*:*`（实现上可用 `tenant_admin` 特判，不落 `*` 权限点）。
3. 回填成员角色：

```sql
INSERT INTO rbac_membership_role (tenant_id, membership_id, role_code, assigned_by)
SELECT tenant_id, id, role_code, 'migration-v3'
FROM membership
WHERE deleted_at IS NULL
ON DUPLICATE KEY UPDATE role_code = VALUES(role_code);
```

4. 初始化 `rbac_version`：`INSERT INTO rbac_version(tenant_id, version) VALUES ('t_personal', 1)`。
5. 授权：
   - `reboot_sso_reader` 增加 `rbac_permission`、`rbac_role`、`rbac_role_permission`、`rbac_membership_role`、`rbac_role_scope`、`rbac_version`、`oidc_client*` 的 `SELECT`。
   - `reboot_app` 保持只写 `reboot_core`，不授予 `sso_core` 写权限。
6. `role_policy` 与 `membership.role_code` 保留，作为兼容与主角色展示，**不删除**。

### 6.5 约束与保护规则

- 角色编码、应用编码、模块编码统一小写字母/数字/中划线，长度 ≤32。
- 所有更新带 `version` 乐观锁，冲突返回 `409 VERSION_CONFLICT`。
- `builtin=1` 的角色不可删除、不可改编码；可改权限（租户管理员角色除外）。
- 删除角色前检查 `rbac_membership_role`，有分配则 `409 ROLE_IN_USE`。
- 删除应用前检查：
  - `rb_module.app_code` 是否存在引用；
  - `rt_family`/`refresh_token` 是否有活跃记录；
  - `authorization_code` 是否有未消费记录。
- 删除模块沿用现有规则：有任务则 `409 MODULE_IN_USE`；被角色权限引用时提示先清理。
- 禁止移除最后一个有效 `tenant_admin`（复用并扩展 `ManagedAccountService.ensureAdminRemains`）。

---

## 7. 接口规范

### 7.1 通用约定

| 项 | 约定 |
|---|---|
| 基址 | 管理端 `/api/restart/admin`；SSO 内部 `/internal/admin` |
| 认证 | 管理端 `Authorization: Bearer <JWT>`；内部 `X-Internal-Token` |
| 分页 | `page`（从 1 开始）、`size`（默认 20，最大 100）；响应 `{items,total,page,size}` |
| 乐观锁 | 更新/删除通过 `version` 查询参数或请求体传入 |
| 错误体 | `{code, message, requestId, details?}` |
| 幂等 | 创建接口支持 `Idempotency-Key`（可选，P2） |
| 审计 | 所有写操作记录操作者 `sub` 与来源 IP |

### 7.2 应用管理 API（restart BFF）

| 方法 | 路径 | 权限点 | 说明 |
|---|---|---|---|
| GET | `/apps?q=&status=&appType=&page=&size=` | `sso:app:read` | 应用分页 |
| GET | `/apps/{appCode}` | `sso:app:read` | 应用详情（含端点/scope） |
| POST | `/apps` | `sso:app:create` | 新建应用 |
| PUT | `/apps/{appCode}?version=` | `sso:app:update` | 更新应用 |
| DELETE | `/apps/{appCode}?version=` | `sso:app:delete` | 删除（有引用则 409） |
| POST | `/apps/{appCode}/secret/rotate` | `sso:app:rotate-secret` | 轮换密钥，返回一次性 secret |
| PUT | `/apps/{appCode}/endpoints` | `sso:app:update` | 整体替换端点白名单 |
| PUT | `/apps/{appCode}/scopes` | `sso:app:update` | 整体替换 scope |

**创建请求示例**

```json
{
  "appCode": "rp-portal",
  "clientId": "rp-portal",
  "clientName": "重启计划门户",
  "description": "重启计划 Web 管理端",
  "appType": "WEB",
  "clientType": "public",
  "requirePkce": true,
  "redirectUris": ["https://ps.example.com/callback"],
  "postLogoutRedirectUris": ["https://ps.example.com"],
  "allowedOrigins": ["https://ps.example.com"],
  "scopes": ["openid", "profile"],
  "backchannelLogoutUri": "https://ps.example.com/backchannel-logout"
}
```

**响应要点**

- `public` 客户端不返回 secret。
- `confidential` 客户端仅在创建/轮换时返回一次性 `clientSecret`，服务端只存 hash。
- 端点白名单校验失败返回 `400 INVALID_REDIRECT_URI`，不落库。

### 7.3 权限管理 API（restart BFF）

| 方法 | 路径 | 权限点 | 说明 |
|---|---|---|---|
| GET | `/permissions?appCode=&moduleCode=&permType=` | `sso:permission:read` | 权限点列表/树 |
| POST | `/permissions` | `sso:permission:sync` | 新增自定义权限点 |
| PUT | `/permissions/{permCode}` | `sso:permission:sync` | 修改名称/类型/状态 |
| DELETE | `/permissions/{permCode}` | `sso:permission:sync` | 删除（被引用则 409） |
| POST | `/permissions/sync` | `sso:permission:sync` | 从应用/模块注册表同步 |
| GET | `/roles?status=&page=&size=` | `sso:role:read` | 角色分页 |
| POST | `/roles` | `sso:role:create` | 新建角色 |
| PUT | `/roles/{roleCode}?version=` | `sso:role:update` | 更新角色 |
| DELETE | `/roles/{roleCode}?version=` | `sso:role:delete` | 删除（内置/已分配则 409） |
| GET | `/roles/{roleCode}/permissions` | `sso:role:read` | 角色权限 |
| PUT | `/roles/{roleCode}/permissions` | `sso:role:update` | 整体替换权限 |
| GET | `/members/{membershipId}/roles` | `sso:role:read` | 成员角色 |
| PUT | `/members/{membershipId}/roles` | `sso:role:assign` | 整体替换成员角色 |

**角色请求示例**

```json
{
  "roleCode": "content_editor",
  "name": "内容编辑",
  "description": "内容创建与提交，不含审批",
  "permissions": [
    "rp-portal:content:read",
    "rp-portal:content:create",
    "rp-portal:content:update"
  ],
  "scopes": [
    { "type": "MODULE", "code": "content" }
  ]
}
```

**成员授权请求示例**

```json
{
  "roles": ["module_editor", "auditor"],
  "version": 3
}
```

规则：

- 保存成员角色时，`tenant_admin` 的移除触发最后管理员保护。
- 返回体的 `permissions` 为角色权限并集，供前端即时预览。
- 角色权限变更后 `rbac_version.version + 1`。

### 7.4 模块管理 API（增量）

在现有接口上增加：

| 方法 | 路径 | 变更 |
|---|---|---|
| GET | `/modules?q=&enabled=&appCode=` | 新增 `appCode` 过滤 |
| POST | `/modules` | 请求体新增 `appCode`（必填，默认 `rp-portal`）；校验应用存在 |
| PUT | `/modules/{id}?version=` | 允许修改 `appCode`；编码变更触发权限点同步 |
| DELETE | `/modules/{id}?version=` | 保持 409 保护；被角色权限引用时返回 `MODULE_IN_USE` |

**模块请求体增量**

```json
{
  "appCode": "rp-portal",
  "code": "learning",
  "name": "学习成长",
  "description": "阅读、学习与知识沉淀类任务",
  "icon": "▤",
  "color": "#4f8ba0",
  "keywords": "学习,阅读,书籍,知识",
  "taskTypes": "BOOK_REVIEW,READING_REMINDER",
  "sortOrder": 10,
  "enabled": true
}
```

### 7.5 SSO 内部管理 API

供 `server-restart` 代理调用，统一 `X-Internal-Token` 保护：

| 方法 | 路径 | 说明 |
|---|---|---|
| GET/POST | `/internal/admin/apps` | 应用列表/创建 |
| GET/PUT/DELETE | `/internal/admin/apps/{appCode}` | 详情/更新/删除 |
| PUT | `/internal/admin/apps/{appCode}/endpoints` | 替换端点 |
| PUT | `/internal/admin/apps/{appCode}/scopes` | 替换 scope |
| POST | `/internal/admin/apps/{appCode}/secret/rotate` | 轮换密钥 |
| GET/POST | `/internal/admin/permissions` | 权限点列表/创建 |
| PUT/DELETE | `/internal/admin/permissions/{permCode}` | 更新/删除 |
| POST | `/internal/admin/permissions/sync` | 从注册表同步 |
| GET/POST | `/internal/admin/roles` | 角色列表/创建 |
| GET/PUT/DELETE | `/internal/admin/roles/{roleCode}` | 详情/更新/删除 |
| PUT | `/internal/admin/roles/{roleCode}/permissions` | 替换角色权限 |
| GET/PUT | `/internal/admin/members/{membershipId}/roles` | 成员角色 |
| GET | `/internal/admin/rbac/version` | 权限版本号 |

> 现有 `/internal/admin/accounts/**` 保持不变；新增路由继续使用 `InternalAdminTokenFilter` 的独立安全链。

### 7.6 错误码

| HTTP | code | 场景 |
|---|---|---|
| 400 | `VALIDATION_FAILED` | 参数校验失败 |
| 400 | `INVALID_REDIRECT_URI` | 回调地址不合法 |
| 401 | `UNAUTHENTICATED` | 未登录/Token 无效 |
| 403 | `PERMISSION_DENIED` | 缺少权限点，响应带 `requiredPermission` |
| 403 | `ADMIN_REQUIRED` | 非管理成员 |
| 404 | `NOT_FOUND` | 资源不存在 |
| 409 | `VERSION_CONFLICT` | 乐观锁冲突 |
| 409 | `ROLE_IN_USE` | 角色仍被成员使用 |
| 409 | `APP_IN_USE` | 应用仍被模块/会话引用 |
| 409 | `MODULE_IN_USE` | 模块下仍有任务 |
| 409 | `LAST_ADMIN_REQUIRED` | 不能移除最后一个管理员 |
| 409 | `BUILTIN_PROTECTED` | 内置角色/权限不可删除 |
| 502 | `SSO_UPSTREAM_ERROR` | SSO 内部管理 API 调用失败 |

---

## 8. 权限校验机制

### 8.1 前端（显隐，不承担安全）

- `/api/restart/me` 返回：

```json
{
  "subject": "admin",
  "username": "admin",
  "displayName": "管理员",
  "admin": true,
  "roles": ["tenant_admin"],
  "permissions": ["*:*:*"],
  "apps": [{ "appCode": "rp-portal", "name": "重启计划门户" }]
}
```

- 路由 `meta.permission`：进入 `/admin/apps` 需要 `sso:app:read`，无权限跳 `/403`。
- 导航按 `permissions` 计算过滤；按钮使用 `v-perm="'sso:app:create'"`。
- 收到 `403 PERMISSION_DENIED` 时提示并刷新 `/me`，避免权限已变更但页面未刷新。

### 8.2 后端（最终裁决）

1. **管理入口门禁**：`AdminAuthorizationFilter` 从“必须是 `tenant_admin`”改为“必须是有效活跃成员”，只负责粗粒度身份门禁。
2. **端点权限**：新增 `@RequirePermission` 注解 + `PermissionInterceptor`：

```java
@RequirePermission("rp-portal:task:create")
@PostMapping
public ResponseEntity<ScheduledTask> create(@AuthenticationPrincipal Jwt jwt,
                                            @RequestBody TaskInput input) { ... }
```

3. **解析器**：`PermissionResolver` 按 `tenantId + subject` 查询：
   - `membership` 活跃；
   - `rbac_membership_role` → `rbac_role_permission`；
   - 若无新表记录，降级读取 `membership.role_code`（兼容期）；
   - `tenant_admin` 直接返回全权限。
4. **匹配规则**：按 `:` 分段，支持 `*`；`ANY` 语义默认，必要时 `@RequirePermission(value={...}, mode=ALL)`。
5. **默认拒绝**：`/api/restart/admin/**` 下未声明权限的端点：
   - 测试环境启动自检直接失败；
   - 生产环境返回 `403 ENDPOINT_NOT_GUARDED` 并告警。
6. **数据范围**：`DataScopeService` 计算允许的 `appCode`/`moduleCode` 集合，查询层注入条件；单应用场景可短路为常量。
7. **移除重复判断**：控制器中的 `actors.admin(jwt)` 逐步替换为 `actors.member(jwt)` + 注解权限；仅“最后管理员保护”等业务规则保留在服务层。

> 当前 `AdminAuthorizationFilter` + `ActorFactory.admin()` 的双重 `tenant_admin` 判断会阻断 `app_admin`，必须同步调整，否则新角色无法生效。

### 8.3 缓存与失效

| 项 | 方案 |
|---|---|
| 缓存键 | `tenantId + subject` |
| 缓存内容 | `roles`、`permissions`、`dataScope`、`version` |
| TTL | 60 秒 |
| 写后失效 | restart 代理写成功后，本地 `evict(subject)`；SSO 侧 `rbac_version + 1` |
| 多实例 | 首期单实例，TTL 兜底；后续接 Redis pub/sub 或短轮询版本号 |
| 降级 | SSO 只读库不可用时，使用最近一次缓存；无缓存则拒绝管理请求（安全优先） |

### 8.4 审计

- SSO 写操作在同一事务写 `audit_outbox`，动作包括：
  `app_create` / `app_update` / `app_disable` / `app_delete` / `app_secret_rotate` /
  `role_create` / `role_update` / `role_delete` / `role_permission_change` / `member_role_change`。
- `payload` 只记录变更差异与资源标识，不记录 secret 明文。
- 模块与代理操作写 `rb_admin_audit`（P2），记录 `actor_sub`、`action`、`target`、`detail`。
- 审计查询复用后续“审计日志”页面，不在本期 UI 范围内。

### 8.5 安全边界

- 禁止前端传入 `tenantId` 作为授权依据；租户一律取自 JWT 的 `tid`。
- 禁止通过请求体指定 `createdBy`/`actor`；由服务端从 JWT 注入。
- 应用 secret 只在创建/轮换响应中出现一次，日志与审计均脱敏。
- 回调地址精确匹配，禁止通配符、`javascript:`、`data:`、fragment。
- 所有管理写操作校验 `Origin`/`Referer` 与 CSRF 策略（沿用现有安全链）。
- 权限点删除前检查引用；角色删除前检查分配；应用删除前检查模块与会话。

---

## 9. 交互流程

### 9.1 页面信息架构（管理端）

```
管理后台
├─ 工作台
│  ├─ 总览
│  └─ 统计看板（后续）
├─ 用户与权限
│  ├─ 用户管理          /admin/users
│  ├─ 角色权限          /admin/roles        ← 新增
│  └─ 权限点目录        /admin/permissions  ← 新增（可并入角色页 Tab）
├─ 应用管理
│  └─ 接入应用          /admin/apps         ← 新增
├─ 内容管理
│  ├─ 审批中心
│  └─ 书籍 / 日志 / 摘录 / 计划模板
├─ 系统管理
│  ├─ 大模型
│  ├─ 我的现状
│  ├─ 定时任务
│  └─ 知识库管理（后续）
└─ 业务模块
   └─ 模块管理          /admin/modules      ← 从“扩展”移入
```

### 9.2 应用管理交互

1. 列表页：搜索、状态筛选、类型筛选；行内操作“详情 / 编辑 / 停用 / 删除”。
2. 新建向导弹窗：
   - 步骤 1 基本信息：应用编码、clientId、名称、类型、public/confidential。
   - 步骤 2 回调白名单：redirect URI、post logout、allowed origin，逐条校验。
   - 步骤 3 scope：从白名单选择，默认 `openid`、`profile`。
   - 步骤 4 确认：public 客户端提示“无需密钥”；confidential 客户端展示一次性 secret 与复制按钮。
3. 详情页：基础信息、端点列表、scope、密钥轮换历史、引用它的模块列表。
4. 删除：先检查引用；有引用时按钮禁用并提示原因。

### 9.3 权限管理交互

1. 角色页左侧角色列表（内置/自定义分组），右侧权限矩阵。
2. 权限矩阵按“应用 → 模块 → 动作”折叠；全选/反选；显示已选数量。
3. 保存前展示差异摘要（新增/移除），确认后提交。
4. 成员授权：用户管理列表行内“分配角色”，或角色详情“成员”Tab；展示权限并集。
5. 移除最后一个 `tenant_admin` 时，保存按钮拦截并提示“至少保留一名有效管理员”。

### 9.4 模块管理交互

1. 卡片网格：图标、名称、所属应用、任务数、启停开关。
2. 新建/编辑表单：应用选择、编码、名称、描述、图标/颜色、关键词、任务类型、排序、启停。
3. 删除：有任务时 409，提示“请先迁移或删除模块下任务”。
4. 模块停用：不删除任务，但阻止新任务自动归属；列表标注“已停用”。

---

## 10. 兼容、迁移与发布

### 10.1 兼容策略

| 项 | 策略 |
|---|---|
| `membership.role_code` | 保留，作为主角色展示与降级依据 |
| `role_policy` | 保留只读，不再作为权威源；后续版本可下线 |
| 现有 `AdminAuthorizationFilter` | 改为成员门禁；权限由拦截器裁决 |
| 现有控制器 `actors.admin(jwt)` | 逐替换为 `actors.member(jwt)` + 注解 |
| OIDC 内存客户端 | 切换为 JDBC 客户端仓库，保留配置开关与内存兜底 |
| 模块接口 | 新增 `appCode` 默认值，旧前端不传也能工作 |

### 10.2 发布顺序

1. **P0 基础**：SSO 迁移 + `JdbcRegisteredClientRepository` + 内部管理 API 扩展；restart 只读授权。
2. **P1 权限核心（影子模式）**：实现 `PermissionResolver`、拦截器、`/me/permissions`；只计算不拦截，记录差异日志。
3. **P2 强制模式**：开启 `restart.rbac.enforce=true`；`tenant_admin` 旁路；前端导航/按钮按权限渲染。
4. **P3 应用管理**：BFF + SSO 内部 API + 前端页面。
5. **P4 权限管理 UI**：角色、权限点、成员授权。
6. **P5 模块增强**：`app_code`、权限点同步、审计。
7. **P6 验收与灰度**：线上回归、回滚演练。

### 10.3 回滚

- 数据库迁移均为**新增表/新增列**，不删不改旧字段；回滚只需关闭特性开关。
- `restart.rbac.enforce=false` 即回到现有 `tenant_admin` 行为。
- `ps.sso.clients.jdbc-enabled=false` 即回到内存 `rp-portal`。
- 新增表保留不影响旧逻辑。

---

## 11. 测试与验收

### 11.1 测试范围

| 层级 | 用例 |
|---|---|
| 单元测试 | 权限通配匹配、角色并集、数据范围过滤、最后管理员保护、乐观锁、应用删除保护 |
| 集成测试 | SSO 内部管理 API 契约（MockMvc + Mock 服务）、restart 只读查询、模块 `app_code` 校验 |
| 功能测试 | 新建应用 → 用新 client 完成 PKCE 登录；新建角色 → 授权 → 导航/接口生效；移除角色 → 60s 内失效 |
| 安全测试 | 越权访问（app_admin 访问角色管理）、伪造 tenantId、非法回调地址、secret 泄漏检查 |
| 回归测试 | 现有用户管理、内容审批、任务调度、模块 CRUD 全部通过 |

### 11.2 验收标准

1. 应用可新增/编辑/停用/删除；停用后新授权请求被拒绝。
2. `oidc_client` 改动对登录生效（非内存配置）。
3. 新建角色并授权后，成员在 60 秒内获得对应菜单与 API 权限。
4. 无权限用户访问管理端返回 403，前端跳转 `/403`。
5. 最后一名 `tenant_admin` 无法被移除或降级。
6. 模块必须归属有效应用；模块下有任务时删除返回 409。
7. 所有管理写操作产生审计记录。
8. 现有 91 项后端测试与前端构建保持通过。

---

## 12. 实施计划

| 阶段 | 交付物 | 依赖 | 退出条件 |
|---|---|---|---|
| P0 | `sso_core` V3 迁移、JDBC 客户端仓库、内部管理 API 骨架、只读授权 | 无 | 能用 DB 配置完成 `rp-portal` 登录 |
| P1 | `PermissionResolver`、拦截器、`/me/permissions`、影子日志 | P0 | 影子模式无差异或差异可解释 |
| P2 | 强制校验、前端权限 store/指令/路由守卫、导航重组 | P1 | 越权用例全部 403 |
| P3 | 应用管理 BFF + 内部 API + 前端列表/表单/详情 | P0、P2 | 应用全生命周期可用 |
| P4 | 角色/权限点/成员授权 API + 前端页面 | P1、P2 | 角色授权端到端可用 |
| P5 | 模块 `app_code`、权限点同步、模块审计 | P3、P4 | 模块与应用/权限联动 |
| P6 | 测试补全、部署、验收、回滚演练 | P2–P5 | 第 11.2 节全部通过 |

> 依赖关系：P1 可在 P0 完成后与 P3 并行；P4 依赖 P1 的解析器；P5 依赖 P3 的应用编码。

---

## 13. 决策记录

| 编号 | 决策点 | 结论 | 状态 | 影响 |
|---|---|---|---|---|
| D1 | 权限权威源放在哪里 | SSO（`sso_core`），restart 只读 + 内部 API 写 | ✅ 已确认（2026-11-26） | 决定跨库与部署复杂度 |
| D2 | 单角色还是多角色 | 多角色，保留 `role_code` 兼容 | ✅ 已确认（2026-11-26） | 决定数据模型与授权 UI |
| D3 | 应用是否复用 `oidc_client` | 复用并扩展 `app_code/app_type/version` | ✅ 已确认（2026-11-26） | 决定表数量与登录集成 |
| D4 | 模块是否归属应用 | 建议增加 `app_code` | ⏳ 启动前复核 | 决定权限前缀与数据范围 |
| D5 | 权限粒度 | 建议 API + 菜单 + 按钮统一权限点 | ⏳ 启动前复核 | 决定前端改造成本 |
| D6 | 首期是否支持应用/模块级委派 | 建议支持（`rbac_role_scope`） | ⏳ 启动前复核 | 决定是否引入委派管理员 |

> D1–D3 已评审确认；D4–D6 暂按推荐方案保留在设计稿中，P0 启动前再次复核。

---

## 14. 风险清单

| 编号 | 风险 | 影响 | 应对 |
|---|---|---|---|
| R1 | OIDC 客户端从内存切 JDBC 导致现有登录失败 | 高 | 特性开关 + 双仓库兜底 + 预发回归 |
| R2 | `reboot_sso_reader` 缺少新表 SELECT 权限 | 高 | 迁移脚本附带授权清单，部署检查 |
| R3 | 权限缓存导致变更延迟 | 中 | 60s TTL + 写后本地失效；后续 Redis 广播 |
| R4 | 跨库 `app_code` 不一致 | 中 | 写模块前校验应用存在；定期一致性巡检 |
| R5 | 旧 `tenant_admin` 双门禁阻断新角色 | 高 | P2 同步调整过滤器与控制器 |
| R6 | 权限点与菜单/按钮漂移 | 中 | 统一编码 + 自动同步 + 启动自检 |
| R7 | 删除应用影响活跃会话 | 中 | 删除保护 + 先停用 + 撤销 RT 家族 |
| R8 | 最后管理员保护被绕过 | 高 | 服务层事务 + 数据库行锁 + 测试覆盖 |

---

## 15. 附：关键改造清单

### 后端

- `sso`：新增 `JdbcRegisteredClientRepository`、`/internal/admin/apps|permissions|roles` 控制器、RBAC 服务与仓储。
- `server-restart`：
  - `config/AdminAuthorizationFilter`：改为成员门禁。
  - 新增 `rbac/PermissionResolver`、`PermissionInterceptor`、`RequirePermission`、`DataScopeService`。
  - 新增 `AppAdminController`、`RoleAdminController`、`PermissionAdminController`。
  - `ActorFactory` 增加 `member(jwt)`，逐步替换 `admin(jwt)`。
  - `TaskService` 模块入参增加 `appCode` 校验。
- 数据库：`sql/core/V3__rbac_app.sql`、`sql/restart/V5__module_app.sql`。

### 前端

- `web/src/api/apps.ts`、`rbac.ts`。
- `web/src/stores/permission.ts`、`directives/perm.ts`。
- `web/src/views/admin/AppManagement.vue`、`RoleManagement.vue`、`PermissionCatalog.vue`。
- `AdminView.vue`：导航重组、按权限过滤。
- `router/index.ts`：新增 `/admin/apps`、`/admin/roles`、`/admin/permissions`，增加 `meta.permission`。
- `ModuleManagement.vue`：增加应用选择与展示。

---

> 评审已确认 D1–D3；D4–D6 按推荐方案预留，P0 启动前复核。当前开发暂缓，未产生任何代码或数据库变更。
