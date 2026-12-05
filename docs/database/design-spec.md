# MySQL 库表设计规范

> 依据：`phase2-data-model-v1.1-FINAL.md`（数据建模卷 v1.1 定稿，1334 行）、基线 §13.6。
> 本规范是业务库表设计、创建与管理的唯一口径；可执行 DDL 见仓库根 `sql/`，Flyway 迁移由 `server-core` 管理。

## 1. 选型（冻结）

- **MySQL 8.0**，建议 ≥ **8.0.16**（CHECK 约束强制生效）；云 RDS 主备 + 只读副本。
- 字符集：库默认 `utf8mb4 / utf8mb4_0900_ai_ci`；**标识符 / hash / 枚举列强制 `ascii_bin`**；**URI 原文列强制 `utf8mb4_bin`**（保证精确白名单字节级匹配，防大小写碰撞）。
- 引擎：InnoDB；`created_at / updated_at` 由 MySQL 原生 `DEFAULT / ON UPDATE CURRENT_TIMESTAMP(3)` 维护，无需触发器 / ORM 填充。
- 迁移工具：**Flyway**，`core`（业务库 `sso_core`）与 `audit`（独立审计库 `sso_audit`）双路径。

## 2. 表清单（21 张物理表）

| 层 | 表 | 说明 |
|---|---|---|
| 平台级（无 `tenant_id`，7 张） | `tenant` | 租户（`tenant_id` 自身 PK） |
| | `app_user` | 全局用户（PII 最小化，一人多租户主体） |
| | `user_credential` | 凭据 / 可插拔 identity（本期仅 password） |
| | `role_policy` | 角色字典（不进 AT，按 `tid+sub` 实时查） |
| | `signing_key` | JWKS 密钥（常规/紧急轮换；私钥仅 KMS 引用） |
| | `risk_policy` / `risk_lock` | 四级限流阈值定义 / 持久化锁定事实 |
| 租户作用域（`tenant_id` NOT NULL，13 张） | `membership` | 租户成员（唯一键首位恒为 `tenant_id`） |
| | `oidc_client` / `oidc_client_endpoint` / `oidc_client_scope` | 接入应用 + 精确白名单 + scope 白名单 |
| | `client_secret_rotation` | 应用凭据轮换（只存 hash） |
| | `authorization_code` | 授权码（PKCE S256、一次性、≤60s） |
| | `sso_session` | SSO 会话（空闲 30min / 绝对 8h【待确认】） |
| | `rt_family` | RT 家族（含 `sid`，`sid→家族集合` 二级索引） |
| | `refresh_token` | opaque RT（仅存哈希，非 JWT；10 字段齐备） |
| | `token_blacklist` | jti 黑名单持久化事实源（TTL=AT 剩余寿命） |
| | `recovery_token` | 找回凭证（一次性，统一响应防枚举） |
| | `rp_logout_registry` | Back-Channel Logout 广播登记与重试 |
| | `audit_outbox` | 审计待投事件（同事务落地，保证不静默丢弃） |
| 独立审计库（1 张） | `sso_audit.audit_event` | append-only；按月 RANGE 分区；CHECK 锁死 L1 分母 |

> 另有 Redis 逻辑实体（`sid→families` / 四级计数器 / `slo_set` 等），非物理表，见数据卷 §7。

## 3. 命名映射（`tid` / `tenant_id` 统一）

| 语境 | 名称 | 说明 |
|---|---|---|
| Token claim、审计字段、Redis key | `tid` | 取自已验签 JWT，唯一租户凭据 |
| 业务库物理列 | `tenant_id` | NOT NULL，行级隔离列 |
| 值域 | `tid ≡ tenant_id` | 同一字符串值 |
| Token `sub` | 租户内不透明唯一 ID | 落 `membership.sub`，不含 PII |
| Token `sid` | SSO 会话 ID | `sid → RT 家族集合` 键 |

## 4. 多租户隔离 · 六项等价强制控制（MySQL 8）

> 裁决：US-09 验收的是「跨租户越权事件 = 0」这一**结果**，MySQL 无内核层 RLS，以下 6 项纵深防御达成结果并由越权矩阵举证（PostgreSQL RLS 记为被否决备选）。

1. **ORM 拦截器自动注入** `AND tenant_id = :current`（MyBatis-Plus `TenantLineInnerInterceptor`），`TenantContext` 为空即抛异常 fail-closed；平台级 7 张表白名单排除。
2. **应用连接账号权限收敛**：业务账号仅 `sso_core` 基表 DML，不授 `sso_audit` 任何基表权限。
3. **SQL 内 tid 与上下文不一致即抛异常 + 告警**（第二层校验）。
4. **CI 静态扫描检查漏加 tid**（构建期硬阻断）。
5. **事务级 TenantContext + 连接借出钩子**。
6. **越权自动化用例矩阵**（5 类，每类断言他租户数据 0 条）。

> 唯一键 / 主查询索引第一列恒为 `tenant_id`；缓存 key 强制前缀 `tenant:{tid}:`；跨租户访问返回 **404**。

## 5. 关键设计纪律

- **平台级事件 tid 保留值 `'platform'`**（已裁决）；独立平台审计账号 + 二次确认 + L2 留痕。
- **审计 append-only**：`sso_audit` 账号仅 `INSERT / SELECT`，回收 `UPDATE / DELETE`；按月 `RANGE COLUMNS(ts)` 分区，主键 `(id, ts)`；`action` 用 `CHECK` 锁死 L1 10 类封闭清单（防分母漂移）。
- **审计写入分流**（基线 §16.6 B-6）：A 类登录链路 `recordAsync`（可用性优先，不因审计故障把登录变 5xx）；B 类高危管理操作 `recordMandatory`（合规优先，与业务同事务，落库失败阻断操作本身）。
- **软删**：业务实体用 `deleted_at / deleted_by`；`membership` 用 `deleted_token` 释放唯一键；凭证 / 事件类按 `expires_at` 硬删，避免行膨胀。
- **外键**：仅保留 3 个强一致物理外键（`membership.user_id→app_user`、`refresh_token.family_id→rt_family`、`oidc_client_endpoint→oidc_client`）；其余逻辑外键 + 应用层 / CI 校验（为分区表与分库分表留路）。
- **密钥**：私钥仅 KMS/Vault，`signing_key` 只存 `kms_key_ref`，禁硬编码 / 入库 / 入代码库（M1 重启演练硬门槛）。

## 6. SQL 脚本目录

```
sql/
├── 000_create_databases.sql   # 建 sso_core / sso_audit（DBA 或初始化执行）
├── core/
│   ├── V1__schema.sql          # 20 张业务表 DDL（7 平台级 + 13 租户作用域）
│   └── V2__seed_demo.sql       # 演示数据（生产禁用，仅本地联调）
└── audit/
    └── V1__schema.sql          # sso_audit.audit_event + 月分区
```

Flyway 迁移位置：`server/server-core/src/main/resources/db/migration/{core,audit}`（生产由 Flyway 版本化执行；根 `sql/` 为可直接复制运行的设计文档示例与初始化入口）。

## 7. 初始化执行

1. 确认 MySQL ≥ 8.0.16。
2. 用高权限账号执行 `sql/000_create_databases.sql`。
3. 启动 `server-core`，Flyway 自动按版本应用 `core` 与 `audit` 迁移；或手动执行 `sql/core/V1__schema.sql` → `sql/audit/V1__schema.sql` → `sql/core/V2__seed_demo.sql`（仅开发环境）。
4. 生产按 `docs/database/design-spec.md` §4 / §5 配置最小权限账号（`sso_app` / `sso_audit_writer` / `sso_platform_audit`）。
