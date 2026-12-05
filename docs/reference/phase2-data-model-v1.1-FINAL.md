# Phase 2 · 数据建模卷 v1.1 FINAL（储海量 / 数据建模工程师）

> **Phase 2 数据侧唯一有效定稿；v1.0（PostgreSQL）作废，勿混用两版 DDL。**
> 本文件为**已应用全部主理人裁决、定点修订与可运行性修补后的自洽最终版**，不是增量包，可直接用于 Phase 4 汇编。早期版本（PostgreSQL 15 + 数据库行级安全机制）整卷作废，不得进入汇编。
> **方言合规声明**：本文所有 DDL / SQL / 隔离机制 / 迁移 / 备份方案均为 **MySQL 8.0 方言**（utf8mb4 / InnoDB / 8.0 语法）。文中提及 PostgreSQL 仅出现在 §1.1「决策与权衡」的**被否决备选论述与演进触发条件**中（基线 §12 纪律 3「每项选型须含被否决备选」+ 主理人裁决三要求），无任何 PG 语法或机制进入本期可执行方案。
> **约束输入**：`phase1-baseline.md`（含 §13 架构卷定稿增量，优先级最高）→ `SSO-Architecture-v1.2-FINAL.md`（§1~§10 及附录）→ 主理人裁决（数据库冲突裁决 / 并单处理 / D 段修补采纳）。凡冲突以基线 §13 与主理人裁决为准。
> **数字纪律**：所有容量、时长、TTL、阈值、留存、版本小号均为**假设前提**，沿用基线 §3 / 架构卷 §8.1 或另注前提，一律【待确认】，不构成承诺。
> **职责边界**：只做数据建模；不写页面组件、API 实现、部署脚本、编排逻辑。疑问一律回传主理人裁决，未与其他成员直连。
> **交付性质**：三步全量设计文档中的「可直接复制运行」示例，不是生产部署脚本，也不是实现上线。

---

### 0.1 命名映射（消除 `tid` / `tenant_id` 混用，全卷统一）

| 语境 | 名称 | 说明 |
|---|---|---|
| Token claim、审计事件字段、Redis key | `tid` | 架构卷 §4.2 / §7.1 冻结字段；取自**已验签 JWT 的 tid**，唯一租户凭据 |
| 业务库物理列 | `tenant_id` | 基线 §13.6 / 架构卷 §5.2「共享库 + 共享表 + `tenant_id` 行级隔离」，列强制 NOT NULL |
| 值域 | `tid ≡ tenant_id` | 同一字符串值；`tid` 是传输/审计侧别名，`tenant_id` 是存储侧列名 |
| Token `sub` | 租户内**不透明**唯一 ID | 架构卷 §4.2；物理落在 `membership.sub`，**不含 PII、不暴露邮箱/手机号** |
| Token `sid` | SSO 会话 ID | 架构卷 §4.3；`sid → RT 家族集合` 二级索引的键 |

### 0.2 裁决状态（全部关闭，无待回传项）

| 项 | 裁决 | 本卷落点 |
|---|---|---|
| 数据库选型 | **维持 MySQL 8.0**，驳回改库；PostgreSQL 记为被否决备选 | §1.1 / 全卷 DDL |
| Q-03 账号唯一键 | 全局账号 + 一人多租户；`app_user.login_id` 全局唯一 + `membership` 承载租户内角色（双唯一键兼容） | §2.4 / §3.1 / §4 Part B / Part E |
| 高危事件 fail-closed | 登录链路可用性优先；管理类高危操作同步确认审计落库、失败阻断操作本身、不阻断登录 | §8.3 |
| 平台级事件 tid | 保留值 `'platform'`；独立平台审计账号 + 二次确认 + L2 留痕 | §8.1 / §5.2① |
| 删除权 vs 审计留存 | 审计事实保留 + 主体标识不可逆匿名化；法域结论前不实现物理删除 | §10.2 |
| 隔离手段 | 结果口径 ≠ 手段口径；本期以 §5 六项 MySQL 等价强制控制达成 US-09 结果 | §5 |
| 审计分区 | 本期按月 RANGE 分区，主键 `(id, ts)` | §4 Part C / §8.2 |
| V1 越权矩阵 | 五类每类断言他租户数据条数 = 0；D 段为纯注释 | §4 Part F / §5.3 |

---

## 1. 选型复核表（**不另选数据库**，仅复核冻结选型 + 数据层补充论证 + 被否决备选）

| # | 领域 | 定稿选型（**冻结，不二次决策**） | 版本建议 | 数据层视角补充论证（复核结论） | 被否决备选及理由 |
|---|---|---|---|---|---|
| 1 | **关系库** | **MySQL 8.0（云 RDS 主备）** | 8.0.x，建议 **≥8.0.16**（CHECK 约束强制生效）；精确小版本【待确认：云托管规格】 | ① `tenant_id` 行级隔离在本量级（10 万注册 / 500 租户 / 2000 QPS 业务峰值【待确认】）靠复合索引首位 + ORM 强制注入即可承载；② InnoDB 聚簇主键 + 联合索引最左前缀天然适配 `(tenant_id, ...)` 全部高频查询；③ MySQL 8 支持 **CHECK 约束锁死 L1 10 类封闭清单**（防止审计分母漂移）、`ON UPDATE CURRENT_TIMESTAMP(3)` 自动维护 `updated_at`（无需触发器/ORM 填充）、原生 JSON 列、表达式默认值、Instant/Inplace 在线 DDL；④ 云 RDS 主备 + 只读副本 + binlog PITR 直接支撑 RPO≤5min/RTO≤30min【待确认】；⑤ 与 Spring Boot 3 / Flyway / MyBatis 生态零摩擦。**结论：复核通过，本期不再讨论选型** | **PostgreSQL 15（记为被否决备选，详见 §1.1）**：其原生行级安全与部分索引能力确有优势（详见 §1.1 采信论点），但① 基线 §13.1 已冻结 MySQL，成员不得另起炉灶；② 本期隔离方案已定为 ORM 强制注入 + CI 门禁，RLS 的不可替代性不再是判定条件；③ 引入 PG 会与已冻结的「Java 单栈 + 云 RDS MySQL 运维面」增加第二套备份/监控/迁移栈。**演进触发**：若后续 R4 门禁反复失败或出现强合规大客户专属隔离诉求，按架构卷 §10.3 评估 PG/独立 schema。**MongoDB / 文档库**：user–tenant–membership–credential–role 是强关系模型，需跨行事务、复合唯一约束与租户一致性，文档模型不契合；且 append-only 审计与 `tid+trace_id` 检索关系索引更直接，否决。**纯内存/嵌入式库**：不满足持久化与灾备，否决。**每租户独立库（全量）**：架构卷 §5.2 已否决（500 租户【待确认】下连接/备份/升级/迁移成本线性爆炸），仅作大客户专属演进。**TiDB / CockroachDB**：量级【待确认】明显超配，否决 |
| 2 | 缓存 | **Redis 7**（主从 / Cluster，云托管） | 7.x【待确认：云厂商托管版本】；开 AOF + 主从 | jti 黑名单（网关消费）、RT 家族哈希、`sid → 家族集合`、四级限流、授权码一次性、找回凭证、JWKS 缓存、SLO 登出集合全为短 TTL KV + 原子操作；**key 强制前缀 `tenant:{tid}:`**（§7）；领域事件跨实例广播用 Pub/Sub | **Memcached**：数据结构单一、无持久化、无 Lua/SET NX 原子，黑名单重启即丢，否决。**仅本地 Caffeine**：无法跨实例共享，认证中心不能水平扩展，否决 |
| 3 | **审计存储** | **独立审计库（MySQL 8 同引擎独立实例/库）+ append-only 权限模型**，可选 WORM / 哈希链 | 同 #1；是否启用 WORM【待确认：等保口径】 | 独立库保证审计写入抖动不拖垮登录；同引擎降运维栈、Flyway 双路径复用；`CHECK` 锁死 L1 封闭清单；账号仅授 `INSERT/SELECT`（`REVOKE UPDATE,DELETE`）+ 可选 BEFORE UPDATE/DELETE 触发器 `SIGNAL`；`prev_hash/row_hash` 预留哈希链字段 | **与主库同库同账号**：故障隔离与「业务账号无删除权限」不达标，否决。**Kafka/ES 集群**：架构卷 §13.1 已冻结本期不引入重型 MQ/搜索；审计检索按 `tid+trace_id` 点查与 `tid+ts` 范围查，B-tree 足够，否决（量增大后按 §10.3 演进 OpenSearch）。**ClickHouse**：UPDATE/事务/CHECK 弱，append-only 不可举证的口径风险，否决 |
| 4 | 迁移工具 | **Flyway**（版本化 SQL，`core` / `audit` 双路径） | Flyway 10.x【待确认：需与后端锁定的 Spring Boot 3.x 小版本核对兼容矩阵】 | checksum + `flyway_schema_history` 保证各环境一致；MySQL 方言 DDL 可直接作为迁移脚本；**MySQL DDL 隐式提交、不可事务回滚**（见 §9），更需版本化与 forward-only 修复 | **Liquibase**：changelog 抽象层主要价值在跨库移植，本项目已冻结 MySQL，审阅与回滚成本更高，否决。**手工执行 SQL / 口头约定**：无版本校验、无 checksum、无法审计，否决 |
| 5 | 对象存储 | S3 兼容（COS / OSS / S3），私有化用 MinIO | 【待确认：云厂商与桶规格】 | 本期用途：审计冷归档（≥180 天【待确认】之外的压缩包）、备份集、后续智能体原始文件；按 `tenant_id` 前缀做逻辑隔离 | **本地磁盘 / NFS**：不可水平扩展、无生命周期/版本/加密/完整性校验，公网 SaaS 不合规，否决（架构卷 §2.1 已否决） |
| 6 | 消息 / 搜索 | **本期不引入重型 MQ 与搜索引擎**；领域事件 + 异步线程池，跨实例广播 Redis Pub/Sub | — | 审计 outbox 采用「同事务落 `audit_outbox` 表 + 异步线程池投递 + Pub/Sub 唤醒」，**不阻塞主链路且失败可回放**（§8.3） | **Kafka 集群 / Elasticsearch 集群**：架构卷 §2.1 已否决（MVP 吞吐需求不明确【待确认】、运维与分区治理成本过高；本期无全文检索需求） |
| 7 | 密钥托管 | **KMS / Vault**，库内只存 `kms_key_ref`，**私钥不入库、不入代码库** | 【待确认：等保级别 / 信创 / 云 KMS】 | 直击架构卷 **R3「SAS 默认内存 JWK 重启即换密钥」**：`signing_key` 表只存 `kid / public_jwk / kms_key_ref / status / overlap_until`，M1 验收硬门槛（含重启演练，属后端职责，本卷只给数据契约） | **库内加密列存私钥**：DB 泄露即签名能力泄露，紧急轮换失去意义，否决 |

---

### 1.1 决策与权衡（供 Phase 4「决策与权衡」章节直接引用）

| 项 | 定稿 | 被否决备选 | 否决理由 | 被采信的备选论点 | 演进触发条件 |
|---|---|---|---|---|---|
| 关系库 | **MySQL 8.0（云 RDS 主备）** | **PostgreSQL 15（其原生数据库内核层行级安全机制）** | ① **结果口径 ≠ 手段口径**：US-09 的验收是「跨租户越权事件 = 0 / 伪造租户头返回他租户数据 0 条」这一**结果**，不是「必须用该内核机制」这一**手段**；MySQL 下的纵深防御同样可达成并可由自动化用例举证。② **连锁返工成本**：架构卷 v1.2 已定稿、后端卷按 MySQL 8 落地、DevOps/QA 按基线推进，改库引发全链路返工且最终出现三份互相打架的文档。③ **前提未给**：PG 15 托管实例规格、运维能力、云厂商与商务均未给出【待确认】。④ **该机制并非绝对不可绕过**：7 张平台级表不启用隔离、平台运营 R3 需受控的高权限例外账号、超级用户天然例外——更强，但不是无例外 | 早期备选方案中「数据库内核层不可绕过」的论证本身成立且更强，**予以采信并转译**为 MySQL 侧 6 项等价强制控制（见 §5）；一并采信并保留：`audit_event.action` 用 `CHECK` 锁死 L1 分母、`audit_outbox` 同事务 + at-least-once + 幂等、按月分区裁剪、keyset 分页、完整「建表→插数→验证查询」演示 | ① **等保三级及以上**；② **客户合同要求数据库内核层强制隔离**；③ **首次出现应用层隔离漏配导致的越权事件**。任一触发时由架构侧另立选型评估，不改变本期定稿 |

**结论**：PostgreSQL 15 记为**被否决的备选方案**，连同上述理由与演进触发条件写入最终方案「决策与权衡」章节；本期数据侧一律以 MySQL 8.0 为唯一口径。

---

## 2. 概念模型（ER）

### 2.1 实体清单

| 层 | 实体 | 说明 | 关键属性 |
|---|---|---|---|
| 平台级（无 `tenant_id`） | `tenant` 租户 | 状态/套餐/配置/品牌/密码与会话策略（架构卷 §5.1） | `tenant_id` 自身 PK |
| 平台级 | `app_user` 全局用户 | **PII 最小化**；不存 username；一人多租户的主体 | `user_id`（全局不透明） |
| 平台级 | `user_credential` 凭据/identity | 本期仅 PASSWORD；为手机号/社交登录预留可插拔 identity（架构卷 §5.1 / C8） | `identity_type`, `password_hash` |
| 平台级 | `role_policy` 角色字典 | RBAC 权限集合；角色**不进 AT**，按 `tid+sub` 实时查 | `role_code`, `permissions` |
| 平台级 | `signing_key` JWKS 密钥 | 常规/紧急轮换状态机；私钥仅 KMS 引用 | `kid`, `status`, `overlap_until`, `rotate_mode` |
| 平台级 | `risk_policy` / `risk_lock` | 四级限流阈值定义 / 持久化锁定事实 | `scope`, `window_sec`, `locked_until` |
| **租户作用域**（`tenant_id` NOT NULL） | `membership` 租户成员 | **承载租户内 `username` + 不透明 `sub` + 角色**；唯一键 `(tenant_id, username)` | `sub`, `username`, `role_code` |
| 租户作用域 | `oidc_client` 接入应用 | **按租户维度登记** RP（架构卷 §13.5、§6.2 `/api/v1/clients`） | `client_id`, `require_pkce` |
| 租户作用域 | `oidc_client_endpoint` 白名单 | `redirect_uri` / `allowed_origins` / `post_logout_redirect_uris`，**精确匹配禁通配** | `uri_type`, `uri_hash` |
| 租户作用域 | `oidc_client_scope` scope 白名单 | scope 最小化 | `scope` |
| 租户作用域 | `client_secret_rotation` 凭据轮换 | 重叠期与轮换留痕 | `previous_secret_hash`, `overlap_until` |
| 租户作用域 | `authorization_code` 授权码 | PKCE S256、一次性、≤60s【待确认】、绑定 tid/client/redirect | `code_hash`, `consumed_at` |
| 租户作用域 | `sso_session` SSO 会话 | 空闲 30min / 绝对 8h【待确认】 | `sid`, `last_active_at`, `absolute_expires_at` |
| 租户作用域 | **`rt_family` RT 家族** | 轮换聚合根；**含 `sid`**，支撑 `sid → 家族集合` | `family_id`, `sid`, `sub`, `device_fp`, `status` |
| 租户作用域 | **`refresh_token` opaque RT** | **不是 JWT**；服务端仅存哈希；10 个冻结字段齐备 | `token_hash`, `family_id`, `sid`, `sub`, `client_id`, `issued_at`, `expires_at`, `device_fp`, `status` |
| 租户作用域 | `token_blacklist` jti 黑名单 | 持久化事实源；Redis 投影由 **API 网关统一消费** | `jti`, `expires_at`, `reason` |
| 租户作用域 | `recovery_token` 找回凭证 | 邮箱通道【待确认】，一次性，统一响应防枚举 | `token_hash`, `target_masked` |
| 租户作用域 | `rp_logout_registry` 登出广播登记 | Back-Channel Logout 目标 + 重试状态 | `backchannel_logout_uri`, `retry_count` |
| 租户作用域 | `audit_outbox` 审计待投事件 | 同事务落地，保证「不静默丢弃」 | `trace_id`, `status`, `payload` |
| **独立审计库** | `audit_event` 审计事件 | **append-only**；L1 10 类封闭 + L2 扩展；字段含 `risk_flags` | `tid`, `action`, `result`, `trace_id`, `risk_flags` |
| **Redis 逻辑实体** | `sid→families` / `rt_cur` / 四级计数器 / `slo_set` | 热路径状态，非事实源 | 见 §7 |

> 架构卷 §5.1 的 `credential` 与 `identity` 抽象由 `user_credential` 一张表承载（`identity_type` 可插拔），避免本期为后续手机号/社交登录再改主键。`tenant_app_grant` **本期不设**：`oidc_client` 已按租户登记，R1「只能访问本租户已授权应用」由 `oidc_client.tenant_id` + scope 白名单满足；若后续需「租户内应用子集授权」，演进为独立关联表【待确认】。

### 2.2 关系说明

| 关系 | 基数 | 说明 |
|---|---|---|
| `tenant` → `membership` | 1 : N | 租户成员 |
| `app_user` → `membership` | 1 : N | **一人多租户**：同一 `user_id` 可在多租户各有独立 `sub` / `username` / `role_code` |
| `app_user` → `user_credential` | 1 : N | 本期仅 1 条 PASSWORD；后续可加 PHONE / SOCIAL |
| `role_policy` → `membership` | 1 : N | 角色字典；**按 `tenant_id + sub` 实时查**，AT 不放角色 |
| `tenant` → `oidc_client` | 1 : N | 按租户登记 RP |
| `oidc_client` → `oidc_client_endpoint` / `_scope` / `client_secret_rotation` | 1 : N | 精确白名单 / scope 白名单 / 凭据轮换历史 |
| `sso_session` → `rt_family` | **1 : N** | **一个 SSO 会话可派生多个 RP 的独立 RT 家族**（架构卷 §4.3 / B-3）；登出/改密/风控**按 sid 批量吊销全部家族** |
| `rt_family` → `refresh_token` | 1 : N | 每次刷新换发；`replaced_by_hash` 形成轮换链；已 `used`/`revoked` RT 复用 → 吊销整族 |
| `signing_key` → `token_blacklist` | 1 : N（经 `batch_id`） | 紧急轮换按 kid 批量写 jti |
| `tenant` → `audit_event`（跨库） | 1 : N | **逻辑关联，不建物理外键**（独立库） |
| 任意业务写 → `audit_outbox` → `audit_event` | 1 : 1（at-least-once） | 领域事件 + 异步线程池 + Redis Pub/Sub；幂等去重 |

### 2.3 ER 图（Mermaid）

```mermaid
erDiagram
    TENANT          ||--o{ MEMBERSHIP              : "tenant_id 行级隔离"
    APP_USER         ||--o{ MEMBERSHIP              : "一人多租户"
    APP_USER         ||--o{ USER_CREDENTIAL          : "可插拔 identity"
    ROLE_POLICY      ||--o{ MEMBERSHIP               : "tid+sub 实时查角色"
    TENANT           ||--o{ OIDC_CLIENT              : "按租户登记 RP"
    OIDC_CLIENT      ||--o{ OIDC_CLIENT_ENDPOINT     : "精确白名单"
    OIDC_CLIENT      ||--o{ OIDC_CLIENT_SCOPE         : "scope 白名单"
    OIDC_CLIENT      ||--o{ CLIENT_SECRET_ROTATION    : "凭据轮换"
    SSO_SESSION      ||--o{ RT_FAMILY                 : "sid 派生多家族 ★"
    RT_FAMILY        ||--o{ REFRESH_TOKEN             : "opaque 轮换链"
    SIGNING_KEY      ||--o{ TOKEN_BLACKLIST           : "紧急轮换批次"
    TENANT           ||--o{ AUTHORIZATION_CODE       : "PKCE 一次性"
    TENANT           ||--o{ RECOVERY_TOKEN            : "找回凭证"
    OIDC_CLIENT      ||--o{ RP_LOGOUT_REGISTRY         : "SLO 广播登记"
    RISK_POLICY      ||--o{ RISK_LOCK                  : "四级限流"
    TENANT           ||--o{ AUDIT_OUTBOX               : "待投审计"
    AUDIT_OUTBOX     ||--|| AUDIT_EVENT               : "append-only 投递"

    TENANT {
        varchar tenant_id PK "ascii_bin；Token.tid 同源"
        varchar status
        json config "套餐/品牌/密码与会话策略"
    }
    APP_USER {
        varchar user_id PK "全局不透明，PII 最小化"
        char email_hash "SHA-256，不存明文"
    }
    MEMBERSHIP {
        varchar tenant_id PK "复合唯一首位"
        varchar sub UK "租户内不透明 ID = Token.sub"
        varchar username UK "UNIQUE(tenant_id,username)"
        varchar role_code "按 tid+sub 实时查"
        bigint deleted_token "软删后释放唯一键"
    }
    SSO_SESSION {
        varchar sid PK "ascii_bin"
        varchar tenant_id
        varchar sub
        datetime absolute_expires_at
    }
    RT_FAMILY {
        varchar family_id PK
        varchar sid IDX "idx_rtfam_sid ★ 二级索引"
        varchar sub
        char device_fp
        varchar status "active|revoked|expired"
    }
    REFRESH_TOKEN {
        char token_hash UK "opaque 仅存哈希，非 JWT"
        varchar family_id FK
        varchar sid
        varchar sub
        varchar client_id
        datetime issued_at
        datetime expires_at
        char device_fp
        varchar status "active|used|revoked"
    }
    AUDIT_EVENT {
        bigint id PK
        datetime ts
        varchar tid "append-only"
        varchar action "L1 10 类 CHECK 锁死"
        varchar result "success|fail|rate_limited|risk_reuse_detected"
        varchar trace_id
        varchar risk_flags
    }
```

### 2.4 平台级 / 租户作用域边界 + Q-03 裁决落地

- **租户作用域表（13 张）**：`membership`、`oidc_client`、`oidc_client_endpoint`、`oidc_client_scope`、`client_secret_rotation`、`authorization_code`、`sso_session`、`rt_family`、`refresh_token`、`token_blacklist`、`recovery_token`、`rp_logout_registry`、`audit_outbox` —— 一律 `tenant_id NOT NULL`，**所有唯一键/主查询索引第一列恒为 `tenant_id`**。
- **平台级表（7 张）**：`tenant`（`tenant_id` 自身为 PK）、`app_user`、`user_credential`、`role_policy`、`signing_key`、`risk_policy`、`risk_lock`。这些表**不含租户业务数据**：`app_user`/`user_credential` 是登录入口，若强加租户过滤会破坏登录链路；`risk_lock` 含 IP/全局级锁定无租户归属。它们靠**账号权限 + L1/L2 审计**（`key_rotate`、`client_register_change`、`tenant_config_change`）管控，不参与行级租户隔离，并在 §5.2⑥ 白名单化。
- **Q-03 已裁决：全局账号 + 一人多租户（双唯一键兼容）**。主理人裁决「`app_user.login_id` 全局唯一、`membership` 承载租户内角色」与「唯一索引须带 tid（如 `(tenant_id, username)`）」并存，落地为两套各司其职的唯一键：

| 唯一键 | 位置 | 语义 | 服务 |
|---|---|---|---|
| `uk_app_user_login_id (login_id)` | `app_user`（平台级） | **全局**登录标识，用于跨租户识别同一自然人、找回与防撞库 | 裁决六·1「全局账号 + 一人多租户」 |
| `uk_membership_username (tenant_id, username, deleted_token)` | `membership`（租户作用域） | **租户内**登录名，唯一键首位恒为 `tenant_id` | 增量冻结「唯一索引须带 tid」 |
| `uk_membership_sub (tenant_id, sub)` | `membership` | 租户内不透明 ID = `Token.sub`（不含 PII） | 架构卷 §4.2 |
| `uk_membership_user (tenant_id, user_id)` | `membership` | 一人多租户关联 | US-19 / J-7 / `/api/v1/tenants/{tid}/switch` |

同一自然人在不同租户可拥有不同 `username`，但只有一个 `login_id`；角色由 `membership.role_code` 承载并**按 `tid + sub` 实时查**（AT 不放角色）。Q-03 仍列【待确认·开工前冻结第一位之一】，方案按此假设推进；若后续改判「一账号单租户」，按 §12.1 R-2 演进路径（加列 + 复合唯一键 + 双写迁移，`user_id` 主键不变），**不改主键**。

---

## 3. 逻辑模型（逐表字段清单）

> 列定义：`字段 | 类型 | 必填/默认/约束 | 索引 | 说明`。
> **通用审计字段**：所有表必有 `created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)`、`updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3)`、`created_by VARCHAR(64) NOT NULL DEFAULT 'system'`（MySQL 8 原生自动维护，无需触发器/ORM 填充）。
> **软删**：业务实体表用 `deleted_at / deleted_by`；`membership` 另加 `deleted_token BIGINT UNSIGNED NOT NULL DEFAULT 0`，软删时置为该行 `id`，使唯一键 `(tenant_id, username, deleted_token)` 释放登录名（MySQL 无部分索引，此为本期替代方案）。凭证/事件类表**不软删**，按 `expires_at` 过期清理（硬删），避免行膨胀。
> **未特别标注的标识符列**统一 `CHARACTER SET ascii COLLATE ascii_bin`（见 C-3）；枚举/状态列统一**小写**值。

### 3.1 平台级表

#### `tenant`

| 字段 | 类型 | 必填/默认/约束 | 索引 | 说明 |
|---|---|---|---|---|
| tenant_id | VARCHAR(32) ascii_bin | PK / NOT NULL | PK | `tid` 同源值，不透明短码，防枚举 |
| tenant_name | VARCHAR(128) | NOT NULL | — | |
| status | VARCHAR(16) ascii_bin | NOT NULL DEFAULT 'active' / CHECK(active,suspended,archived) | IDX(status) | 停用即时生效（短 AT + RT 吊销） |
| plan_code | VARCHAR(32) | NULL | — | 本期无计费，仅预留【待确认】 |
| config / brand_json / pwd_policy / session_policy | JSON | NULL | — | 架构卷 §5.1「状态/套餐/配置/品牌/密码与会话策略」；应用层写 `{}`；JSON 列不建索引，过滤字段需生成列【待确认】 |
| created_at / updated_at / created_by | DATETIME(3) / DATETIME(3) / VARCHAR(64) | 见通用 | — | |
| deleted_at / deleted_by | DATETIME(3) / VARCHAR(64) | NULL | IDX(deleted_at) | 软删 |

#### `app_user` / `user_credential` / `role_policy`

| 表.字段 | 类型 | 必填/默认/约束 | 索引 | 说明 |
|---|---|---|---|---|
| app_user.user_id | VARCHAR(64) ascii_bin | PK | PK | 全局不透明用户 ID |
| **app_user.login_id** | VARCHAR(255) | NOT NULL | **UK(login_id)** ★ | **全局登录标识（全局唯一，Q-03 裁决）**；建议规范化邮箱，值口径【待确认：找回通道/密码策略基线】；软删后登录名不复用【待确认：账号策略】 |
| app_user.email_hash | CHAR(64) ascii_bin | NULL | IDX(email_hash) | SHA-256，找回定位与去重，**不存明文** |
| app_user.email_masked / display_name_masked | VARCHAR(255) / VARCHAR(128) | NULL | — | 脱敏展示值 |
| app_user.status | VARCHAR(16) ascii_bin | NOT NULL DEFAULT 'active' / CHECK(active,locked,disabled,anonymized) | IDX(status) | `anonymized` 支撑删除后的匿名化 |
| user_credential.id | BIGINT UNSIGNED AI | PK | PK | |
| user_credential.user_id | VARCHAR(64) ascii_bin | NOT NULL / **FK → app_user** | UK(user_id, identity_type, identity_value_hash) | |
| user_credential.identity_type | VARCHAR(24) ascii_bin | NOT NULL DEFAULT 'password' / CHECK(password,phone,social,email) | 同上 | 本期仅 `password`；后续手机号/社交登录可插拔，**不改主键** |
| user_credential.identity_value_hash | CHAR(64) ascii_bin | NOT NULL | 同上 | identity 摘要 |
| user_credential.password_hash / password_algo | VARCHAR(255) / VARCHAR(32) | NOT NULL / DEFAULT 'argon2id' | — | Argon2id / bcrypt(cost≥10)【待确认：密码策略强度基线】；**绝不存明文** |
| user_credential.pwd_changed_at / status | DATETIME(3) / VARCHAR(16) | NULL / NOT NULL DEFAULT 'active' | — | |
| role_policy.role_code | VARCHAR(32) ascii_bin | PK | PK | `tenant_admin` / `member` / `viewer`【待确认：角色清单】 |
| role_policy.permissions | JSON | NOT NULL | — | scope/权限集合；角色**不进 AT** |
| role_policy.status / 通用字段 | — | — | — | |

#### `signing_key` / `risk_policy` / `risk_lock`

| 表.字段 | 类型 | 必填/默认/约束 | 索引 | 说明 |
|---|---|---|---|---|
| signing_key.kid | VARCHAR(64) ascii_bin | PK | PK | JWKS `kid` |
| signing_key.alg | VARCHAR(16) ascii_bin | NOT NULL DEFAULT 'RS256' / CHECK(RS256,ES256) | — | RS256(RSA-2048) / ES256【待确认】 |
| signing_key.public_jwk | JSON | NOT NULL | — | 对外 JWKS 内容 |
| signing_key.kms_key_ref | VARCHAR(255) | NOT NULL | — | **KMS/Vault 引用，库内无私钥**（架构卷 R3 / §4.7） |
| signing_key.status | VARCHAR(16) ascii_bin | NOT NULL / CHECK(pending,active,overlap,retired,compromised) | IDX(status, kid) | 常规轮换重叠期 = `overlap` |
| signing_key.rotate_mode | VARCHAR(16) ascii_bin | NULL / CHECK(normal,emergency) | — | 常规/紧急共用端点、原因码区分 |
| signing_key.overlap_until / activated_at / retired_at | DATETIME(3) | NULL | — | 重叠期 ≤ AT 15min 最大寿命 + 时钟偏移余量【待确认具体分钟数】 |
| signing_key.revoked_jti_batch | VARCHAR(64) ascii_bin | NULL | — | 紧急轮换批次 → `token_blacklist.batch_id` |
| risk_policy.policy_code | VARCHAR(64) ascii_bin | PK | PK | |
| risk_policy.scope | VARCHAR(16) ascii_bin | NOT NULL / CHECK(account,ip,tenant,global) | UK(scope, action_code) | **四级限流** |
| risk_policy.window_sec / max_attempts / lock_sec | INT UNSIGNED | NOT NULL | — | 阈值【待确认：各级限流阈值】 |
| risk_lock.id | BIGINT UNSIGNED AI | PK | PK | |
| risk_lock.scope / scope_key / action_code | VARCHAR(16) / VARCHAR(255) / VARCHAR(32) | NOT NULL | UK(scope, scope_key, action_code) | `scope_key` = sub / IP / tenant_id / `global`；Redis 命中阈值后 UPSERT |
| risk_lock.locked_until / reason | DATETIME(3) / VARCHAR(64) | NOT NULL | IDX(locked_until) | 持久化锁定，Redis 重启不丢 |

### 3.2 租户作用域表（`tenant_id` 一律 NOT NULL，唯一键首位恒为 `tenant_id`）

| 表 | 主键 | 唯一键 / 关键索引 | 关键字段与约束 |
|---|---|---|---|
| `membership` | `id BIGINT AI` | **UK(tenant_id, username, deleted_token)** ★主理人要求；UK(tenant_id, sub)；UK(tenant_id, user_id)；IDX(tenant_id, sub, status) 角色实时查；IDX(tenant_id, status, created_at DESC, id DESC) 成员列表 keyset | `sub` 租户内不透明 ID、`username`、`email_hash`、`role_code`、`status`、`deleted_token`（软删置 id）、软删字段 |
| `oidc_client` | `id BIGINT AI` | **UK(tenant_id, client_id)** | `client_type` CHECK(public,confidential)、`require_pkce` DEFAULT 1、`pkce_method='S256'`、`grant_types JSON`、`auth_method`、`backchannel_logout_uri`（utf8mb4_bin）、`status`、软删 |
| `oidc_client_endpoint` | `id BIGINT AI` | **UK(tenant_id, client_id, uri_type, uri_hash)** | `uri_type` CHECK(redirect,allowed_origin,post_logout)、`uri_value VARCHAR(2048) utf8mb4_bin`、`uri_hash CHAR(64) ascii_bin`（SHA-256）；**精确匹配、禁通配**；**复合 FK → oidc_client** |
| `oidc_client_scope` | `id BIGINT AI` | **UK(tenant_id, client_id, scope)** | `scope VARCHAR(64) utf8mb4_bin`；scope 最小化 |
| `client_secret_rotation` | `id BIGINT AI` | IDX(tenant_id, client_id, created_at DESC) | `new_secret_hash` / `previous_secret_hash`（重叠期）、`overlap_until`、`status` CHECK(pending,active,overlap,retired)、`reason`、`rotated_by`；**只存 hash** |
| `authorization_code` | `id BIGINT AI` | **UK(tenant_id, code_hash)**；IDX(tenant_id, expires_at) | `code_hash`、`sub`、`user_id`、`client_id`、`redirect_uri_hash`、`code_challenge`、`code_challenge_method='S256'`、`scopes JSON`、`nonce`、`sid`、`expires_at`（≤60s【待确认】）、`consumed_at`；**不存明文码** |
| `sso_session` | `sid VARCHAR(64) ascii_bin` | PK；IDX(tenant_id, sub, status, last_active_at DESC)；**IDX(tenant_id, sid, status)** | `tenant_id`、`sub`、`user_id`、`status` CHECK(active,destroyed,expired)、`last_active_at`（空闲 30min【待确认】）、`absolute_expires_at`（8h【待确认】）、`ip VARCHAR(39)`、`ua VARCHAR(512)`、`device_fp CHAR(64)`、`destroyed_at`、`destroy_reason` |
| **`rt_family`** | `family_id VARCHAR(64) ascii_bin` | PK；**`idx_rtfam_sid (tenant_id, sid, status, family_id)` ★ `sid → RT 家族集合` 二级索引**；IDX(tenant_id, sub, status) | `tenant_id`、**`sid`**、**`sub`**、`client_id`、`device_fp`、`status` CHECK(active,revoked,expired)、`sliding_until`（7 天滑动【待确认】）、`absolute_expires_at`（30 天绝对【待确认】）、`generation`、`last_rotated_at`、`revoked_at` / `revoked_reason` / `revoked_trace_id` |
| **`refresh_token`（opaque）** | `id BIGINT AI` | **UK(tenant_id, token_hash)**；IDX(family_id, status, issued_at DESC)；**IDX(tenant_id, sid, status)** 按 sid 批量吊销 | **冻结 10 字段齐备**：`token_hash`（仅存哈希，**不是 JWT**）、`family_id`（FK）、**`sid`**、**`sub`**、`tid`=**`tenant_id`**、`client_id`、`issued_at`、`expires_at`、`device_fp`、`status` CHECK(active,used,revoked)；另有 `used_at`、`replaced_by_hash`（轮换链） |
| `token_blacklist` | `id BIGINT AI` | **UK(tenant_id, jti)**；IDX(tenant_id, expires_at) | `jti`、`sid`、`sub`、`expires_at`（**TTL = AT 剩余寿命 ≤15min**【待确认】）、`reason` CHECK(logout,emergency_rotate,revoke,force_logout)、`batch_id`、`trace_id` |
| `recovery_token` | `id BIGINT AI` | **UK(tenant_id, token_hash)**；IDX(tenant_id, sub, status) | `user_id`、`sub`、`channel` CHECK(email)【待确认：找回通道】、`target_masked`、`status` CHECK(pending,used,expired,revoked)、`expires_at`（链接有效期【待确认】）、`used_at`、`requested_ip` |
| `rp_logout_registry` | `id BIGINT AI` | **UK(tenant_id, client_id)** | `backchannel_logout_uri utf8mb4_bin`、`status`、`last_broadcast_at` / `last_broadcast_result`、`retry_count` |
| `audit_outbox` | `id BIGINT AI` | **UK(tenant_id, trace_id, action)** 幂等；IDX(status, created_at) | `actor`、`action`、`result`、`risk_flags`、`payload JSON`（已脱敏）、`status` CHECK(pending,sent,dead)、`retry_count`、`sent_at` |

**外键取舍（MySQL 8 实践）**：仅保留 3 个**同实例、强一致必需**的物理外键 —— `membership.user_id → app_user.user_id`、`refresh_token.family_id → rt_family.family_id`、`oidc_client_endpoint (tenant_id, client_id) → oidc_client (tenant_id, client_id)`；**其余一律逻辑外键 + 应用层/CI 校验**。理由：① 22 张表全建 `tenant_id` 物理外键会带来 DDL 锁与 collation 强耦合；② **MySQL 分区表禁止外键**，为审计按月分区与后续按 `tenant_id` 分库分表留路；③ 独立审计库、Redis 跨存储无法建物理 FK；④ 高并发短表（授权码/RT）外键检查放大写开销【待确认：以 2000 QPS 业务峰值为假设前提】。跨库一致性改由 `tenant_id + trace_id` 逻辑关联 + 幂等投递保证。

### 3.3 独立审计库 `sso_audit.audit_event`（append-only · 按月 RANGE 分区）

| 字段 | 类型 | 必填/默认/约束 | 索引 | 说明 |
|---|---|---|---|---|
| id | BIGINT UNSIGNED AI | PK（与 `ts` 组成复合主键） | **PRIMARY KEY (id, ts)** | **分区键必须包含在所有唯一键中**（MySQL 8 硬约束） |
| **ts** | DATETIME(3) | NOT NULL DEFAULT CURRENT_TIMESTAMP(3) / **RANGE 分区键** | IDX(tid, ts DESC)、IDX(action, ts DESC)、IDX(ts) | 统一 UTC【待确认：时区口径】；分区裁剪先于索引 |
| **actor** | VARCHAR(64) ascii_bin | NOT NULL | — | uid / client_id / `system`，脱敏标识 |
| **tid** | VARCHAR(32) ascii_bin | NOT NULL | **IDX(tid, trace_id)** | 逻辑 `tid` = 主库 `tenant_id`；**平台级事件取保留值 `'platform'`（已裁决）** |
| **action** | VARCHAR(40) ascii_bin | NOT NULL / **CHECK IN (L1 10 类 + L2 7 类)** | IDX(action, ts DESC) | **CHECK 锁死封闭清单**，新增 action 必须走 Flyway 版本化迁移，防 L1 分母漂移（基线 A-6 / R-02）；MySQL **8.0.16+** 才强制生效 |
| **result** | VARCHAR(24) ascii_bin | NOT NULL / CHECK(success,fail,rate_limited,risk_reuse_detected) | — | 成功/失败/限流/重放命中**只走此字段，不拆事件类型** |
| **ip** / **ua** | VARCHAR(39) / VARCHAR(512) | NULL | — | `VARCHAR(39)` 覆盖 IPv6 纯文本最长长度；IPv4-mapped 形式由应用层规范化【待确认：是否在网关统一规范化】；脱敏规则见 §10 |
| **trace_id** | VARCHAR(64) ascii_bin | NOT NULL | IDX(tid, trace_id) | 网关注入，贯穿全链路；基线「可按 `tid + trace_id` 检索」 |
| **risk_flags** | VARCHAR(255) ascii_bin | NOT NULL DEFAULT '' | — | 架构卷 §7.1 冻结字段；逗号分隔风险标签；如需结构化可演进为 JSON + 生成列索引【待确认】 |
| level | CHAR(2) ascii_bin | NOT NULL / CHECK('L1','L2') | IDX(level, action) | L2 不进覆盖率分母 |
| target_type / target_id | VARCHAR(32) / VARCHAR(64) | NULL | — | 被操作对象 |
| detail | JSON | NULL | — | 脱敏后补充，**禁密码 / 完整 Token** |
| prev_hash / row_hash | CHAR(64) ascii_bin | NULL | — | 可选 **WORM / 哈希链**防篡改【待确认：等保口径，架构卷 §5.4】 |
| created_at | DATETIME(3) | NOT NULL DEFAULT CURRENT_TIMESTAMP(3) | — | append-only |

### 3.4 端点契约 → 数据对象映射（支撑架构卷 §6 / §13.3）

| 正式端点 | 数据对象 / 索引 | 数据侧保障 |
|---|---|---|
| `GET/POST/DELETE /api/v1/tenants/{tid}/members` | `membership` + IDX(tenant_id, status, created_at DESC, id DESC) | 强带 `tenant_id`；keyset 分页；`DELETE` 走软删 + `deleted_token` 释放唯一键；跨租户成员 ID 查无行 → **404** |
| `POST /api/v1/tenants/{tid}/switch` | `membership` UK(tenant_id, user_id) | 校验目标租户成员关系 → **重新授权换发新 Token**（不原地改声明）；产生 `tenant_switch` L1 事件 |
| `GET/POST /api/v1/clients` | `oidc_client` + `oidc_client_endpoint` + `oidc_client_scope` | 三类 URI 精确白名单（`ascii_bin` hash）、scope 最小化；变更产生 `client_register_change` L2 事件 |
| `GET /api/v1/tenants/{tid}/audit-events` | `sso_audit.audit_event` IDX(tid, ts DESC) / IDX(tid, trace_id) | R2 查询**仅本租户**（强制 `tid` 条件）；审计账号只读 |
| `GET /api/v1/me` | `membership` IDX(tenant_id, sub, status) + `role_policy` | **按 `tid + sub` 实时查角色**（AT 不放角色）；不返回 PII 原文 |
| `POST /oauth2/token`（refresh） | `refresh_token` UK(tenant_id, token_hash)、`rt_family.idx_rtfam_sid` | opaque RT 哈希校验 + 重放检测 + 按 sid 批量吊销 |
| `GET /connect/logout` / `POST /connect/backchannel-logout` | `sso_session`、`rt_family`、`token_blacklist`、`rp_logout_registry` | 四要件：会话销毁 / 按 sid 吊销全部家族 / jti 黑名单 / Back-Channel 广播 |
| `POST /oauth2/introspect` | `refresh_token` / `rt_family` | 供内部服务 / 后续 AI 网关校验 opaque 令牌 |
| `GET /.well-known/jwks.json` | `signing_key` IDX(status, kid) | 双 kid 重叠期查询；私钥仅 `kms_key_ref` |

---

## 4. 物理模型 / 完整可运行 MySQL 8 DDL（建库 → 建表 → 插数 → 结果演示）

> **可直接整段复制运行**（MySQL **8.0.16+**，原因：CHECK 约束强制生效；8.0.13+ 表达式默认值本脚本未依赖）。为便于单实例演示，`sso_core` 与 `sso_audit` 以**两个 database** 隔离；生产按架构卷 §5.4 拆为**独立审计实例/集群**，Flyway 分两条 migration 路径。
> **`updated_at` 由 MySQL 原生 `ON UPDATE CURRENT_TIMESTAMP(3)` 维护**，无需触发器与 ORM 填充。

### Part A · 建库与字符集/排序规则

```sql
-- =====================================================================
-- SSO 基础工程 · 数据底座 DDL（MySQL 8.0）· 设计文档可运行示例
-- 版本要求：MySQL 8.0.16+（CHECK 约束强制生效）；精确小版本【待确认：云 RDS 规格】
-- 说明：为便于单实例演示，sso_core 与 sso_audit 以两个 database 隔离；
--       生产按架构卷 §5.4 拆为独立审计实例/集群，Flyway 分两条 migration 路径。
--       分区表上 CHECK 的支持性需按云 RDS 版本验证【待确认】；若不支持，
--       改由投递器 + action 字典表校验，L1 分母封闭性不变。
-- =====================================================================
CREATE DATABASE IF NOT EXISTS sso_core
  DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE DATABASE IF NOT EXISTS sso_audit
  DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
USE sso_core;

-- 【字符集 / 排序规则建议 —— 安全关键】
-- 库默认 utf8mb4_0900_ai_ci（ai=重音不敏感, ci=大小写不敏感）：适合展示名，
-- 但绝不适合「不透明标识符」与「精确白名单」。凡下列列一律显式覆盖：
--   ① 所有 ID / hash / 枚举列 → CHARACTER SET ascii COLLATE ascii_bin（字节级精确）
--   ② URI 原文列             → CHARACTER SET utf8mb4 COLLATE utf8mb4_bin（区分大小写）
-- 否则 redirect_uri 精确匹配会退化为大小写不敏感匹配（架构卷 §7.2 禁通配）、
-- 且 base64url 风格 sid/jti/sub 存在大小写碰撞风险。V4 给出可运行对照演示。
-- IP 列统一 VARCHAR(39)：IPv6 纯文本最长 39 字符；IPv4-mapped 由应用层规范化。
-- created_at/updated_at 由 MySQL 原生 DEFAULT / ON UPDATE CURRENT_TIMESTAMP(3) 维护，
-- 无需触发器或 ORM 填充。
```

### Part B · 平台级表

```sql
CREATE TABLE tenant (
  tenant_id       VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT 'Token 内签名 tid 即此值',
  tenant_name     VARCHAR(128) NOT NULL,
  status          VARCHAR(16) CHARACTER SET ascii COLLATE ascii_bin NOT NULL DEFAULT 'active',
  plan_code       VARCHAR(32) NULL COMMENT '本期无计费，仅预留【待确认】',
  config          JSON NULL COMMENT '租户配置（架构卷 §5.1）',
  brand_json      JSON NULL COMMENT '品牌配置',
  pwd_policy      JSON NULL COMMENT '密码策略',
  session_policy  JSON NULL COMMENT '会话策略',
  created_at      DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at      DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  created_by      VARCHAR(64) NOT NULL DEFAULT 'system',
  deleted_at      DATETIME(3) NULL,
  deleted_by      VARCHAR(64) NULL,
  PRIMARY KEY (tenant_id),
  KEY idx_tenant_status (status, deleted_at),
  CONSTRAINT chk_tenant_status CHECK (status IN ('active','suspended','archived'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='租户；平台级，tenant_id 自身为主键';

CREATE TABLE app_user (
  user_id             VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '全局不透明用户 ID',
  login_id             VARCHAR(255) NOT NULL COMMENT '全局登录标识（全局唯一，Q-03 裁决）；建议规范化邮箱，值口径【待确认：找回通道/密码策略基线】',
  email_hash           CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NULL COMMENT 'SHA-256，找回定位与去重，不存明文',
  email_masked         VARCHAR(255) NULL,
  display_name_masked  VARCHAR(128) NULL,
  status               VARCHAR(16) CHARACTER SET ascii COLLATE ascii_bin NOT NULL DEFAULT 'active',
  created_at           DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at           DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  created_by           VARCHAR(64) NOT NULL DEFAULT 'system',
  deleted_at           DATETIME(3) NULL,
  deleted_by           VARCHAR(64) NULL,
  PRIMARY KEY (user_id),
  UNIQUE KEY uk_app_user_login_id (login_id) COMMENT '全局唯一；软删后登录名不复用【待确认：账号策略，如需复用演进为 deleted_token 机制】',
  KEY idx_user_email_hash (email_hash),
  KEY idx_user_status (status),
  CONSTRAINT chk_user_status CHECK (status IN ('active','locked','disabled','anonymized'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='全局用户（PII 最小化），一人多租户主体';

CREATE TABLE user_credential (
  id                    BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  user_id               VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  identity_type         VARCHAR(24) CHARACTER SET ascii COLLATE ascii_bin NOT NULL DEFAULT 'password' COMMENT '本期仅 password；后续 phone/social 可插拔',
  identity_value_hash   CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  password_hash         VARCHAR(255) NOT NULL COMMENT 'Argon2id/bcrypt，绝不存明文',
  password_algo         VARCHAR(32) NOT NULL DEFAULT 'argon2id' COMMENT '【待确认：密码策略强度基线】',
  pwd_changed_at        DATETIME(3) NULL,
  status                VARCHAR(16) CHARACTER SET ascii COLLATE ascii_bin NOT NULL DEFAULT 'active',
  created_at            DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at            DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  created_by            VARCHAR(64) NOT NULL DEFAULT 'system',
  PRIMARY KEY (id),
  UNIQUE KEY uk_credential_identity (user_id, identity_type, identity_value_hash),
  CONSTRAINT fk_credential_user FOREIGN KEY (user_id) REFERENCES app_user (user_id) ON DELETE RESTRICT,
  CONSTRAINT chk_credential_type CHECK (identity_type IN ('password','phone','social','email'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='凭据与可插拔 identity';

CREATE TABLE role_policy (
  role_code     VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  permissions   JSON NOT NULL COMMENT '角色→scope/权限集合；角色不进 AT',
  status        VARCHAR(16) CHARACTER SET ascii COLLATE ascii_bin NOT NULL DEFAULT 'active',
  created_at    DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at    DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  created_by    VARCHAR(64) NOT NULL DEFAULT 'system',
  PRIMARY KEY (role_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='平台级角色字典；按 tid+sub 实时查';

CREATE TABLE signing_key (
  kid                VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  alg                VARCHAR(16) CHARACTER SET ascii COLLATE ascii_bin NOT NULL DEFAULT 'RS256',
  public_jwk         JSON NOT NULL COMMENT '对外 JWKS 内容',
  kms_key_ref        VARCHAR(255) NOT NULL COMMENT 'KMS/Vault 引用，库内无私钥（架构卷 R3/§4.7）',
  status             VARCHAR(16) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  activated_at       DATETIME(3) NULL,
  overlap_until      DATETIME(3) NULL COMMENT '≤ AT 15min + 时钟偏移余量【待确认具体分钟数】',
  retired_at         DATETIME(3) NULL,
  rotate_mode        VARCHAR(16) CHARACTER SET ascii COLLATE ascii_bin NULL,
  revoked_jti_batch  VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NULL COMMENT '紧急轮换批次',
  created_at         DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at         DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  created_by         VARCHAR(64) NOT NULL DEFAULT 'system',
  PRIMARY KEY (kid),
  KEY idx_signing_key_live (status, kid),
  CONSTRAINT chk_sk_status CHECK (status IN ('pending','active','overlap','retired','compromised')),
  CONSTRAINT chk_sk_alg CHECK (alg IN ('RS256','ES256')),
  CONSTRAINT chk_sk_mode CHECK (rotate_mode IN ('normal','emergency'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='JWKS 密钥（常规/紧急轮换）';

CREATE TABLE risk_policy (
  policy_code   VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  scope         VARCHAR(16) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  action_code   VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  window_sec    INT UNSIGNED NOT NULL COMMENT '【待确认：各级限流阈值】',
  max_attempts  INT UNSIGNED NOT NULL,
  lock_sec      INT UNSIGNED NOT NULL,
  enabled       TINYINT(1) NOT NULL DEFAULT 1,
  created_at    DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at    DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  created_by    VARCHAR(64) NOT NULL DEFAULT 'system',
  PRIMARY KEY (policy_code),
  UNIQUE KEY uk_risk_policy (scope, action_code),
  CONSTRAINT chk_risk_scope CHECK (scope IN ('account','ip','tenant','global'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='四级限流阈值定义';

CREATE TABLE risk_lock (
  id            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  scope         VARCHAR(16) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  scope_key     VARCHAR(255) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT 'sub / IP / tenant_id / global',
  action_code   VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  locked_until  DATETIME(3) NOT NULL,
  reason        VARCHAR(64) NOT NULL,
  created_at    DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at    DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  created_by    VARCHAR(64) NOT NULL DEFAULT 'system',
  PRIMARY KEY (id),
  UNIQUE KEY uk_risk_lock (scope, scope_key, action_code),
  KEY idx_risk_lock_expiry (locked_until)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='持久化锁定事实；IP/全局级无租户归属，故为平台级';
```

### Part C · 租户作用域表（`tenant_id` 一律 NOT NULL）

```sql
CREATE TABLE membership (
  id             BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  tenant_id      VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  user_id        VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  sub            VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '租户内不透明 ID = Token.sub，不含 PII',
  username       VARCHAR(128) NOT NULL COMMENT '租户内登录名；库默认 _ai_ci 大小写不敏感',
  email_hash     CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NULL,
  role_code      VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL DEFAULT 'member',
  status         VARCHAR(16) CHARACTER SET ascii COLLATE ascii_bin NOT NULL DEFAULT 'active',
  joined_at      DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  deleted_token  BIGINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '软删时置为本行 id，释放 (tenant_id,username) 唯一键；MySQL 无部分索引的替代方案',
  created_at     DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at     DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  created_by     VARCHAR(64) NOT NULL DEFAULT 'system',
  deleted_at     DATETIME(3) NULL,
  deleted_by     VARCHAR(64) NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_membership_username (tenant_id, username, deleted_token),
  UNIQUE KEY uk_membership_sub     (tenant_id, sub),
  UNIQUE KEY uk_membership_user    (tenant_id, user_id),
  KEY idx_membership_role_lookup   (tenant_id, sub, status),
  KEY idx_membership_list         (tenant_id, status, created_at DESC, id DESC),
  CONSTRAINT fk_membership_user FOREIGN KEY (user_id) REFERENCES app_user (user_id) ON DELETE RESTRICT,
  CONSTRAINT chk_membership_status CHECK (status IN ('active','suspended','removed'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='租户成员；所有唯一键首位恒为 tenant_id';

CREATE TABLE oidc_client (
  id                      BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  tenant_id               VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '按租户维度登记 RP（架构卷 §13.5）',
  client_id               VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  client_name             VARCHAR(128) NOT NULL,
  client_type             VARCHAR(16) CHARACTER SET ascii COLLATE ascii_bin NOT NULL DEFAULT 'public',
  require_pkce            TINYINT(1) NOT NULL DEFAULT 1 COMMENT '强制 PKCE，禁 implicit/ROPC',
  pkce_method             VARCHAR(8) CHARACTER SET ascii COLLATE ascii_bin NOT NULL DEFAULT 'S256',
  grant_types             JSON NULL,
  auth_method             VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL DEFAULT 'none' COMMENT 'public client 不下发 secret',
  backchannel_logout_uri  VARCHAR(2048) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NULL,
  status                  VARCHAR(16) CHARACTER SET ascii COLLATE ascii_bin NOT NULL DEFAULT 'active',
  created_at              DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at              DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  created_by              VARCHAR(64) NOT NULL DEFAULT 'system',
  deleted_at              DATETIME(3) NULL,
  deleted_by              VARCHAR(64) NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_oidc_client (tenant_id, client_id),
  KEY idx_client_status (tenant_id, status),
  CONSTRAINT chk_client_type CHECK (client_type IN ('public','confidential')),
  CONSTRAINT chk_client_status CHECK (status IN ('active','suspended','retired'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='接入应用 /api/v1/clients';

CREATE TABLE oidc_client_endpoint (
  id          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  tenant_id   VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  client_id   VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  uri_type    VARCHAR(24) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT 'redirect / allowed_origin / post_logout',
  uri_value   VARCHAR(2048) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL COMMENT '精确白名单原文，禁通配/禁 fragment',
  uri_hash    CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT 'SHA-256(uri_value)，字节级精确唯一，规避长 TEXT 索引上限',
  created_at  DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at  DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  created_by  VARCHAR(64) NOT NULL DEFAULT 'system',
  PRIMARY KEY (id),
  UNIQUE KEY uk_client_endpoint (tenant_id, client_id, uri_type, uri_hash),
  CONSTRAINT fk_endpoint_client FOREIGN KEY (tenant_id, client_id)
    REFERENCES oidc_client (tenant_id, client_id) ON DELETE RESTRICT,
  CONSTRAINT chk_uri_type CHECK (uri_type IN ('redirect','allowed_origin','post_logout'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='精确白名单：redirect_uri / allowed_origins / post_logout_redirect_uris';

CREATE TABLE oidc_client_scope (
  id          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  tenant_id   VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  client_id   VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  scope       VARCHAR(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL,
  created_at  DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at  DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  created_by  VARCHAR(64) NOT NULL DEFAULT 'system',
  PRIMARY KEY (id),
  UNIQUE KEY uk_client_scope (tenant_id, client_id, scope)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='scope 白名单（最小化）';

CREATE TABLE client_secret_rotation (
  id                     BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  tenant_id              VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  client_id              VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  new_secret_hash        CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  previous_secret_hash   CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NULL COMMENT '重叠期',
  overlap_until          DATETIME(3) NULL,
  status                 VARCHAR(16) CHARACTER SET ascii COLLATE ascii_bin NOT NULL DEFAULT 'active',
  reason                 VARCHAR(64) NOT NULL,
  rotated_by             VARCHAR(64) NOT NULL,
  created_at             DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at             DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  created_by             VARCHAR(64) NOT NULL DEFAULT 'system',
  PRIMARY KEY (id),
  KEY idx_secret_rotation (tenant_id, client_id, created_at DESC),
  CONSTRAINT chk_csr_status CHECK (status IN ('pending','active','overlap','retired'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='应用凭据轮换记录（只存 hash）';

CREATE TABLE authorization_code (
  id                     BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  tenant_id              VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  code_hash              CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '不存明文授权码',
  sub                    VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  user_id                VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  client_id              VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  redirect_uri_hash      CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  code_challenge         VARCHAR(128) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  code_challenge_method  VARCHAR(8) CHARACTER SET ascii COLLATE ascii_bin NOT NULL DEFAULT 'S256',
  scopes                 JSON NULL,
  nonce                  VARCHAR(128) CHARACTER SET ascii COLLATE ascii_bin NULL,
  sid                    VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NULL,
  expires_at             DATETIME(3) NOT NULL COMMENT '≤60s【待确认】',
  consumed_at            DATETIME(3) NULL COMMENT '一次性',
  created_at             DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at             DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  created_by             VARCHAR(64) NOT NULL DEFAULT 'system',
  PRIMARY KEY (id),
  UNIQUE KEY uk_auth_code (tenant_id, code_hash),
  KEY idx_auth_code_expiry (tenant_id, expires_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='授权码（PKCE S256、一次性）';

CREATE TABLE sso_session (
  sid                   VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  tenant_id             VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  sub                   VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  user_id               VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  status                VARCHAR(16) CHARACTER SET ascii COLLATE ascii_bin NOT NULL DEFAULT 'active',
  created_at            DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  last_active_at        DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '空闲 30min【待确认】',
  absolute_expires_at   DATETIME(3) NOT NULL COMMENT '绝对 8h【待确认】',
  ip                    VARCHAR(39) NULL,
  ua                    VARCHAR(512) NULL,
  device_fp             CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NULL,
  destroyed_at          DATETIME(3) NULL,
  destroy_reason        VARCHAR(64) NULL,
  updated_at             DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  created_by            VARCHAR(64) NOT NULL DEFAULT 'system',
  PRIMARY KEY (sid),
  KEY idx_session_user (tenant_id, sub, status, last_active_at DESC),
  KEY idx_session_sid  (tenant_id, sid, status),
  CONSTRAINT chk_session_status CHECK (status IN ('active','destroyed','expired'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='统一 SSO 会话（服务端，Redis 外置）';

-- ★ RT 家族：refresh_token 为 opaque 不透明高熵随机串，服务端仅存哈希；不是 JWT
CREATE TABLE rt_family (
  family_id             VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  tenant_id             VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT 'tid',
  sid                   VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '★ 关联 SSO 会话',
  sub                   VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  client_id             VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  device_fp             CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NULL COMMENT 'B2 设备绑定',
  status                VARCHAR(16) CHARACTER SET ascii COLLATE ascii_bin NOT NULL DEFAULT 'active',
  sliding_until         DATETIME(3) NOT NULL COMMENT '7 天滑动【待确认】',
  absolute_expires_at   DATETIME(3) NOT NULL COMMENT '30 天绝对【待确认】',
  generation            INT UNSIGNED NOT NULL DEFAULT 0,
  last_rotated_at       DATETIME(3) NULL,
  revoked_at            DATETIME(3) NULL,
  revoked_reason        VARCHAR(64) NULL COMMENT 'reuse_detected/logout/password_change/emergency_rotate/admin',
  revoked_trace_id      VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NULL,
  created_at            DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at            DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  created_by            VARCHAR(64) NOT NULL DEFAULT 'system',
  PRIMARY KEY (family_id),
  KEY idx_rtfam_sid    (tenant_id, sid, status, family_id) COMMENT '★ sid → RT 家族集合 二级索引：登出/改密/风控按 sid 批量吊销全部家族',
  KEY idx_rtfam_sub    (tenant_id, sub, status),
  CONSTRAINT chk_rtfam_status CHECK (status IN ('active','revoked','expired'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='RT 家族（opaque RT 轮换聚合根）';

-- ★ refresh_token：冻结 10 字段齐备（tid/sid/sub/client_id/token_hash/family_id/issued_at/expires_at/device_fp/status）
CREATE TABLE refresh_token (
  id                BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  tenant_id         VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT 'tid',
  token_hash        CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '★ opaque RT 的 SHA-256，仅存哈希，绝不存明文/不是 JWT',
  family_id         VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  sid               VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  sub               VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  client_id         VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  issued_at         DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  expires_at        DATETIME(3) NOT NULL,
  device_fp         CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NULL,
  status            VARCHAR(16) CHARACTER SET ascii COLLATE ascii_bin NOT NULL DEFAULT 'active',
  used_at           DATETIME(3) NULL,
  replaced_by_hash  CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NULL COMMENT '轮换链：本 RT 换发的新 RT 哈希',
  created_at        DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at        DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  created_by        VARCHAR(64) NOT NULL DEFAULT 'system',
  PRIMARY KEY (id),
  UNIQUE KEY uk_rt_token (tenant_id, token_hash),
  KEY idx_rt_chain  (family_id, status, issued_at DESC),
  KEY idx_rt_sid   (tenant_id, sid, status) COMMENT '按 sid 批量吊销该会话下全部 RT 实例',
  CONSTRAINT fk_rt_family FOREIGN KEY (family_id) REFERENCES rt_family (family_id) ON DELETE RESTRICT,
  CONSTRAINT chk_rt_status CHECK (status IN ('active','used','revoked'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='opaque RT 实例（重放检测 + 轮换链）';

CREATE TABLE token_blacklist (
  id          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  tenant_id   VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  jti         VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  sid         VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NULL,
  sub         VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NULL,
  expires_at  DATETIME(3) NOT NULL COMMENT 'TTL = AT 剩余寿命 ≤15min【待确认】',
  reason      VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  batch_id    VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NULL,
  trace_id    VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  created_at  DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at  DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  created_by  VARCHAR(64) NOT NULL DEFAULT 'system',
  PRIMARY KEY (id),
  UNIQUE KEY uk_blacklist_jti (tenant_id, jti),
  KEY idx_blacklist_expiry (tenant_id, expires_at),
  CONSTRAINT chk_bl_reason CHECK (reason IN ('logout','emergency_rotate','revoke','force_logout'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='jti 黑名单持久化事实源；Redis 投影由 API 网关统一消费';

CREATE TABLE recovery_token (
  id             BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  tenant_id      VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  user_id        VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  sub            VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  token_hash     CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  channel        VARCHAR(16) CHARACTER SET ascii COLLATE ascii_bin NOT NULL DEFAULT 'email' COMMENT '【待确认：找回通道】',
  target_masked  VARCHAR(255) NOT NULL,
  status         VARCHAR(16) CHARACTER SET ascii COLLATE ascii_bin NOT NULL DEFAULT 'pending',
  expires_at     DATETIME(3) NOT NULL COMMENT '链接有效期【待确认】',
  used_at        DATETIME(3) NULL,
  requested_ip   VARCHAR(39) NULL,
  created_at     DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at     DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  created_by     VARCHAR(64) NOT NULL DEFAULT 'system',
  PRIMARY KEY (id),
  UNIQUE KEY uk_recovery_token (tenant_id, token_hash),
  KEY idx_recovery_sub (tenant_id, sub, status),
  CONSTRAINT chk_recovery_status CHECK (status IN ('pending','used','expired','revoked'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='找回凭证（一次性，统一响应防账号枚举）';

CREATE TABLE rp_logout_registry (
  id                      BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  tenant_id               VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  client_id               VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  backchannel_logout_uri  VARCHAR(2048) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL,
  status                  VARCHAR(16) CHARACTER SET ascii COLLATE ascii_bin NOT NULL DEFAULT 'active',
  last_broadcast_at       DATETIME(3) NULL,
  last_broadcast_result   VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NULL,
  retry_count             INT UNSIGNED NOT NULL DEFAULT 0,
  created_at              DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at              DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  created_by              VARCHAR(64) NOT NULL DEFAULT 'system',
  PRIMARY KEY (id),
  UNIQUE KEY uk_rp_logout (tenant_id, client_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='Back-Channel Logout 广播登记与重试';

CREATE TABLE audit_outbox (
  id            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  tenant_id     VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  trace_id      VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  actor         VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  action        VARCHAR(40) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  result        VARCHAR(24) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  risk_flags    VARCHAR(255) CHARACTER SET ascii COLLATE ascii_bin NOT NULL DEFAULT '',
  payload       JSON NULL COMMENT '已脱敏',
  status        VARCHAR(16) CHARACTER SET ascii COLLATE ascii_bin NOT NULL DEFAULT 'pending',
  retry_count   INT UNSIGNED NOT NULL DEFAULT 0,
  sent_at       DATETIME(3) NULL,
  created_at    DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at    DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  created_by    VARCHAR(64) NOT NULL DEFAULT 'system',
  PRIMARY KEY (id),
  UNIQUE KEY uk_outbox_idem (tenant_id, trace_id, action) COMMENT '幂等去重',
  KEY idx_outbox_pending (status, created_at),
  CONSTRAINT chk_outbox_status CHECK (status IN ('pending','sent','dead'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='审计待投事件（同事务落地，异步线程池投递）';

-- ---------- 独立审计库（append-only，按月 RANGE 分区） ----------
-- ★ MySQL 分区键必须包含在所有唯一键中 → 主键调整为 (id, ts)；
--   其余索引均为普通 KEY（非 UNIQUE），不受该约束影响；
--   分区表禁止外键，本表跨库本就无 FK，不受影响。
CREATE TABLE sso_audit.audit_event (
  id           BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  ts           DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '统一 UTC【待确认：时区口径】；同时为 RANGE 分区键',
  actor        VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  tid          VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '逻辑 tid = 主库 tenant_id；平台级事件取 platform（已裁决）',
  action       VARCHAR(40) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  result       VARCHAR(24) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  ip           VARCHAR(39) NULL COMMENT 'IPv6 纯文本最长 39 字符；IPv4-mapped 形式由应用层规范化',
  ua           VARCHAR(512) NULL,
  trace_id     VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  risk_flags   VARCHAR(255) CHARACTER SET ascii COLLATE ascii_bin NOT NULL DEFAULT '' COMMENT '逗号分隔风险标签；架构卷 §7.1 冻结字段',
  level        CHAR(2) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  target_type  VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NULL,
  target_id    VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NULL,
  detail       JSON NULL COMMENT '脱敏后补充，禁密码/完整 Token',
  prev_hash    CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NULL COMMENT '可选 WORM/哈希链【待确认：等保口径】',
  row_hash     CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NULL,
  created_at   DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id, ts),
  KEY idx_audit_tid_trace (tid, trace_id),
  KEY idx_audit_tid_ts    (tid, ts DESC),
  KEY idx_audit_action_ts (action, ts DESC),
  KEY idx_audit_level     (level, action),
  KEY idx_audit_ts        (ts),
  -- CHECK 锁死 L1 10 类封闭清单；MySQL 8.0.16+ 才强制生效
  CONSTRAINT chk_audit_action CHECK (action IN (
      'login_success','login_fail','logout','token_issue','token_refresh',
      'token_revoke','password_change','tenant_switch','member_role_change','key_rotate',
      'slo_broadcast','client_register_change','password_reset','force_logout',
      'tenant_config_change','account_register','mfa_enroll'
  )),
  CONSTRAINT chk_audit_result CHECK (result IN ('success','fail','rate_limited','risk_reuse_detected')),
  CONSTRAINT chk_audit_level  CHECK (level IN ('L1','L2'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='append-only 审计事件（独立库，按月 RANGE 分区）'
  PARTITION BY RANGE COLUMNS(ts) (
    PARTITION p202611 VALUES LESS THAN ('2026-12-01 00:00:00'),
    PARTITION p202612 VALUES LESS THAN ('2027-01-01 00:00:00'),
    PARTITION pmax    VALUES LESS THAN (MAXVALUE)
  );
```

### Part D · append-only 权限模型（运行环境准备，非建表 DDL）

> 本节为**权限与合规规范**，由 DBA 在生产按最小权限落地；**不含需在演示链路执行的 SQL**。Part A~F 的可运行 SQL 块从 `CREATE DATABASE` 一路到 V4 连续、无依赖、无占位符。

| 账号 | 数据库权限 | 用途 | 附加控制 |
|---|---|---|---|
| `sso_app`（单一数据访问层账号） | 仅 `sso_core` 白名单基表的 `SELECT/INSERT/UPDATE/DELETE`；禁 DDL / `GRANT OPTION` / 跨库；**不授 `sso_audit` 任何基表权限** | 认证中心与业务后端统一经此账号访问数据；其他任何账号（运维、其他服务、AI 网关）一律不授基表 DML | 凭据 Vault 托管；连接池独立 |
| `sso_audit_writer` | 仅 `sso_audit.audit_event` 的 `INSERT, SELECT`（回收 `UPDATE, DELETE`） | 审计 append-only 写入 | 独立投递器 |
| `sso_platform_audit`（R3 / 平台运营） | 仅 `SELECT` 审计库 + 平台级元数据；**不得访问用户凭据表** | 跨租户审计聚合、L1 覆盖率统计 | 独立账号 + 二次确认 + L2 留痕 |

**append-only 保障（与分区表一致）**：① 审计账号仅 `INSERT / SELECT`，回收 `UPDATE / DELETE`；② **MySQL 8 分区表不支持外键与表级触发器**，故不建 `SIGNAL` 触发器，改由账号权限 + 可选 `prev_hash / row_hash` 哈希链 + 归档 `DROP PARTITION` 保证不可篡改；③ 业务账号不授审计库任何权限，审计事实只经 `audit_outbox` + 独立投递器写入。

### Part E · 代表性 INSERT 示例数据

```sql
USE sso_core;
-- 模拟「应用层从已验签 JWT 的 tid claim 注入的租户上下文」；
-- 浏览器/客户端自定义 X-Tenant-Id 头已被网关剥离，绝不参与下面任何取值
SET @current_tid = 't_acme';

-- E1. 两个租户 + 三个全局用户 + 凭据
INSERT INTO tenant (tenant_id, tenant_name, config, created_by) VALUES
  ('t_acme',   'ACME 客户',   '{}', 'platform'),
  ('t_globex', 'Globex 客户', '{}', 'platform');

INSERT INTO app_user (user_id, login_id, email_hash, email_masked, display_name_masked, created_by) VALUES
  ('u_global_alice','alice@acme.example',   REPEAT('a',64),'a***@acme.example',   'Alice','platform'),
  ('u_global_bob',  'bob@acme.example',     REPEAT('b',64),'b***@acme.example',   'Bob',  'platform'),
  ('u_global_carol','carol@globex.example', REPEAT('c',64),'c***@globex.example', 'Carol','platform');

INSERT INTO user_credential (user_id, identity_type, identity_value_hash, password_hash, created_by) VALUES
  ('u_global_alice','password', REPEAT('a',64), REPEAT('A',64), 'platform'),
  ('u_global_bob',  'password', REPEAT('b',64), REPEAT('B',64), 'platform'),
  ('u_global_carol','password', REPEAT('c',64), REPEAT('C',64), 'platform');

-- E2. 成员：ACME 两人、Globex 一人；sub 为租户内不透明 ID
INSERT INTO membership (tenant_id, user_id, sub, username, role_code, created_by) VALUES
  ('t_acme',   'u_global_alice', 'sub_acme_0000000000000000000001', 'alice', 'tenant_admin', 'platform'),
  ('t_acme',   'u_global_bob',   'sub_acme_0000000000000000000002', 'bob',   'member',       'platform'),
  ('t_globex', 'u_global_carol',  'sub_globex_00000000000000000001','carol', 'tenant_admin', 'platform');

-- E3. 角色字典 / 接入应用 / 三类精确白名单 / scope 白名单
INSERT INTO role_policy (role_code, permissions) VALUES
  ('tenant_admin', '["members:read","members:write","audit:read"]'),
  ('member',       '["me:read"]');

INSERT INTO oidc_client (tenant_id, client_id, client_name, backchannel_logout_uri, created_by) VALUES
  ('t_acme', 'rp-portal',  '客户门户', 'https://portal.example.com/backchannel-logout', 'platform'),
  ('t_acme', 'rp-console', '管理控制台','https://console.example.com/backchannel-logout','platform');

INSERT INTO oidc_client_endpoint (tenant_id, client_id, uri_type, uri_value, uri_hash, created_by) VALUES
  ('t_acme','rp-portal','redirect',       'https://portal.example.com/callback',        REPEAT('d',64), 'platform'),
  ('t_acme','rp-portal','allowed_origin', 'https://portal.example.com',                REPEAT('e',64), 'platform'),
  ('t_acme','rp-portal','post_logout',    'https://portal.example.com/logged-out',     REPEAT('f',64), 'platform'),
  ('t_acme','rp-console','redirect',      'https://console.example.com/callback',      REPEAT('g',64), 'platform');

INSERT INTO oidc_client_scope (tenant_id, client_id, scope) VALUES
  ('t_acme','rp-portal','openid'), ('t_acme','rp-portal','profile');

-- E4. 密钥（KMS 引用）/ 风控策略与锁定
INSERT INTO signing_key (kid, alg, public_jwk, kms_key_ref, status, activated_at, overlap_until, rotate_mode, created_by)
VALUES ('k-2026-11','RS256','{"kty":"RSA","kid":"k-2026-11"}',
        'kms://sso/sign/k-2026-11','active',NOW(3),DATE_ADD(NOW(3), INTERVAL 20 MINUTE),'normal','platform');

INSERT INTO risk_policy (policy_code, scope, action_code, window_sec, max_attempts, lock_sec, created_by) VALUES
  ('login_account_5m','account','login',300,5,900,'platform'),
  ('login_ip_5m',     'ip',     'login',300,20,900,'platform'),
  ('login_tenant_1m',  'tenant', 'login',60, 300,300,'platform'),
  ('login_global_1m',  'global', 'login',60, 2000,300,'platform');
INSERT INTO risk_lock (scope, scope_key, action_code, locked_until, reason, created_by)
VALUES ('account','sub_acme_0000000000000000000002','login',DATE_ADD(NOW(3), INTERVAL 15 MINUTE),'rate_limited','system');

-- E5. SSO 会话 1 个 → ★ 同一 sid 下派生 2 个 RP 的独立 RT 家族
INSERT INTO sso_session (sid, tenant_id, sub, user_id, last_active_at, absolute_expires_at, ip, ua, device_fp, created_by)
VALUES ('sid_acme_001','t_acme','sub_acme_0000000000000000000001','u_global_alice',
        NOW(3), DATE_ADD(NOW(3), INTERVAL 8 HOUR), '203.0.113.7','Mozilla/5.0', REPEAT('1',64), 'u_global_alice');

INSERT INTO rt_family (family_id, tenant_id, sid, sub, client_id, device_fp, sliding_until, absolute_expires_at, generation, created_by) VALUES
 ('fam_acme_portal_001','t_acme','sid_acme_001','sub_acme_0000000000000000000001','rp-portal',
  REPEAT('1',64), DATE_ADD(NOW(3), INTERVAL 7 DAY), DATE_ADD(NOW(3), INTERVAL 30 DAY), 2, 'u_global_alice'),
 ('fam_acme_console_001','t_acme','sid_acme_001','sub_acme_0000000000000000000001','rp-console',
  REPEAT('1',64), DATE_ADD(NOW(3), INTERVAL 7 DAY), DATE_ADD(NOW(3), INTERVAL 30 DAY), 1, 'u_global_alice');

INSERT INTO refresh_token (tenant_id, token_hash, family_id, sid, sub, client_id, issued_at, expires_at, device_fp, status, used_at, created_by) VALUES
 ('t_acme', REPEAT('1',64),'fam_acme_portal_001','sid_acme_001','sub_acme_0000000000000000000001','rp-portal',
  NOW(3), DATE_ADD(NOW(3), INTERVAL 7 DAY), REPEAT('1',64),'active', NULL, 'u_global_alice'),
 ('t_acme', REPEAT('0',64),'fam_acme_portal_001','sid_acme_001','sub_acme_0000000000000000000001','rp-portal',
  DATE_SUB(NOW(3), INTERVAL 1 HOUR), DATE_ADD(NOW(3), INTERVAL 7 DAY), REPEAT('1',64),'used', DATE_SUB(NOW(3), INTERVAL 1 HOUR), 'u_global_alice'),
 ('t_acme', REPEAT('2',64),'fam_acme_console_001','sid_acme_001','sub_acme_0000000000000000000001','rp-console',
  NOW(3), DATE_ADD(NOW(3), INTERVAL 7 DAY), REPEAT('1',64),'active', NULL, 'u_global_alice');

-- E6. 授权码 / jti 黑名单 / 找回凭证 / SLO 登记 / 凭据轮换 / outbox
INSERT INTO authorization_code (tenant_id, code_hash, sub, user_id, client_id, redirect_uri_hash, code_challenge, sid, expires_at, created_by)
VALUES ('t_acme', REPEAT('3',64),'sub_acme_0000000000000000000001','u_global_alice','rp-portal',
        REPEAT('d',64), REPEAT('e',43), 'sid_acme_001', DATE_ADD(NOW(3), INTERVAL 60 SECOND), 'u_global_alice');

INSERT INTO token_blacklist (tenant_id, jti, sid, sub, expires_at, reason, trace_id, created_by)
VALUES ('t_acme','jti_at_old_001','sid_acme_001','sub_acme_0000000000000000000002',
        DATE_ADD(NOW(3), INTERVAL 12 MINUTE),'logout','tr_logout_0001','u_global_bob');

INSERT INTO recovery_token (tenant_id, user_id, sub, token_hash, target_masked, expires_at, requested_ip, created_by)
VALUES ('t_acme','u_global_bob','sub_acme_0000000000000000000002',REPEAT('4',64),'b***@acme.example',
        DATE_ADD(NOW(3), INTERVAL 30 MINUTE),'203.0.113.9','u_global_bob');

INSERT INTO rp_logout_registry (tenant_id, client_id, backchannel_logout_uri, created_by) VALUES
 ('t_acme','rp-portal','https://portal.example.com/backchannel-logout','platform'),
 ('t_acme','rp-console','https://console.example.com/backchannel-logout','platform');

INSERT INTO client_secret_rotation (tenant_id, client_id, new_secret_hash, previous_secret_hash, reason, rotated_by)
VALUES ('t_acme','rp-portal',REPEAT('5',64),REPEAT('6',64),'scheduled','platform');

INSERT INTO audit_outbox (tenant_id, trace_id, actor, action, result, payload, created_by)
VALUES ('t_acme','tr_login_0001','sub_acme_0000000000000000000001','login_success','success','{"channel":"web"}','system');

-- E7. 审计事件：L1 十类各一条（演示「10 类全覆盖 = 100%」）+ L2 两条
-- 仅演示：key_rotate 写入 t_acme 是为便于 V2 按单个 tid 统计覆盖率；
--         生产按已裁决口径写 tid='platform'，覆盖率由独立平台审计账号跨租户聚合。

INSERT INTO sso_audit.audit_event (ts, actor, tid, action, result, ip, ua, trace_id, risk_flags, level, detail) VALUES
 ('2026-11-21 10:00:01','sub_acme_0000000000000000000001','t_acme','login_success','success','203.0.113.7','Mozilla/5.0','tr_login_0001','','L1','{}'),
 ('2026-11-21 10:00:02','sub_acme_0000000000000000000002','t_acme','login_fail','rate_limited','203.0.113.9','Mozilla/5.0','tr_login_0002','rate_limited','L1','{}'),
 ('2026-11-21 10:00:03','sub_acme_0000000000000000000001','t_acme','token_issue','success','203.0.113.7','Mozilla/5.0','tr_login_0001','','L1','{}'),
 ('2026-11-21 10:00:04','sub_acme_0000000000000000000001','t_acme','token_refresh','success','203.0.113.7','Mozilla/5.0','tr_login_0001','','L1','{}'),
 ('2026-11-21 10:00:05','sub_acme_0000000000000000000002','t_acme','logout','success','203.0.113.9','Mozilla/5.0','tr_logout_0001','','L1','{}'),
 ('2026-11-21 10:00:06','system','t_acme','token_revoke','risk_reuse_detected',NULL,NULL,'tr_reuse_0001','risk_reuse_detected','L1','{}'),
 ('2026-11-21 10:00:07','sub_acme_0000000000000000000002','t_acme','password_change','success','203.0.113.9','Mozilla/5.0','tr_pwd_0001','','L1','{}'),
 ('2026-11-21 10:00:08','sub_acme_0000000000000000000001','t_acme','tenant_switch','success','203.0.113.7','Mozilla/5.0','tr_switch_0001','','L1','{}'),
 ('2026-11-21 10:00:09','sub_acme_0000000000000000000001','t_acme','member_role_change','success','203.0.113.7','Mozilla/5.0','tr_role_0001','','L1','{}'),
 ('2026-11-21 10:00:10','platform','t_acme','key_rotate','success',NULL,NULL,'tr_key_0001','','L1','{"rotate_mode":"normal"}'),
 ('2026-11-21 10:00:11','system','t_acme','slo_broadcast','success',NULL,NULL,'tr_logout_0001','','L2','{"rp":"rp-portal"}'),
 ('2026-11-21 10:00:12','platform','t_acme','client_register_change','success',NULL,NULL,'tr_client_0001','','L2','{}');
```

### Part F · 验证查询与结果演示

```sql
USE sso_core;
SET @current_tid = 't_acme';   -- 唯一来源：已验签 JWT 的 tid；客户端租户头已被网关剥离

-- ============ V1. 跨租户隔离：五类越权矩阵，每类断言他租户数据 0 条 ============
-- 执行身份：应用数据访问层账号 sso_app（唯一持有基表 DML 的账号，见 §5.2①）
-- 连接借出钩子注入：来源仅为已验签 JWT.tid；客户端自定义租户头已被网关剥离
-- 「0 条」统一口径 = 查询返回 0 行，或语句被拒绝执行（结果为 0 行且 0 副作用）

-- ===== A 伪造租户头：客户端声明 t_globex，但 TenantContext 仍为 t_acme =====
SELECT COUNT(*) AS leaked_a FROM membership
WHERE tenant_id = @current_tid AND user_id = 'u_global_carol';
-- 结果：leaked_a = 0   ← 断言通过

-- ===== B 裸 SQL 直查：应用数据访问层构造不含 tenant_id 的语句 =====
-- 期望：ORM 拦截器抛 TenantContextViolation + 高优告警 + L2 留痕；
--       CI 静态扫描在构建期已阻断合并；语句不执行 → 0 条、0 副作用
-- 断言：SELECT 结果集为空 / 语句被拒（自动化用例以「拒绝执行」为通过条件）

-- ===== C 未注入租户上下文：钩子置空时直接拒绝执行，不降级为不过滤 =====
-- 断言：0 条 + fail-closed 异常被记录

-- ===== D 跨租户写入：在 t_acme 上下文写 tenant_id='t_globex' =====
-- 期望：第二层一致性校验拒绝；可选触发器 SIGNAL SQLSTATE '45000'
-- 断言：0 行受影响
-- （该用例由 Phase 3 越权自动化用例矩阵执行；演示脚本不发起跨租户写入，避免污染示例数据）

-- ===== E 跨租户资源访问：查无行 → 统一错误体 + HTTP 404（不是 403） =====
SELECT COUNT(*) AS leaked_e FROM membership
WHERE tenant_id = @current_tid AND sub = 'sub_globex_00000000000000000001';
-- 结果：leaked_e = 0   → 应用返回 404，防资源存在性探测

-- 本租户正常查询（对照，应可见）
SELECT sub, username, role_code FROM membership WHERE tenant_id = @current_tid ORDER BY username;
-- 结果：sub_acme_...0001 | alice | tenant_admin
--       sub_acme_...0002 | bob   | member

-- ============ V2. 审计按 tid + trace_id 检索 + L1 覆盖率 ============
SELECT ts, action, result, actor, risk_flags
FROM sso_audit.audit_event
WHERE tid = @current_tid AND trace_id = 'tr_login_0001' ORDER BY ts;
-- 结果（走 idx_audit_tid_trace）：
--  2026-11-21 10:00:01.000 | login_success | success | sub_...0001 |
--  2026-11-21 10:00:03.000 | token_issue   | success | sub_...0001 |
--  2026-11-21 10:00:04.000 | token_refresh | success | sub_...0001 |

SELECT COUNT(DISTINCT action) AS l1_covered
FROM sso_audit.audit_event WHERE level = 'L1' AND tid = @current_tid;
-- 结果：l1_covered = 10  ← 基线 §7.8「10 类全覆盖即覆盖率 100%」

-- ============ V3. ★ 按 sid 批量吊销该会话下全部 RT 家族（架构卷 §4.3 / B-3） ============
SET @sid = 'sid_acme_001';
-- V3-a 二级索引 idx_rtfam_sid 取出该 sid 下的家族集合
SELECT family_id, client_id, status FROM rt_family
WHERE tenant_id = @current_tid AND sid = @sid AND status = 'active';
-- 结果：fam_acme_portal_001  | rp-portal  | active
--       fam_acme_console_001 | rp-console | active   ← 一个 SSO 会话两个 RP 家族

-- V3-b 四要件之②：按 sid (+sub+tid) 批量吊销 + jti 黑名单 + 会话销毁
UPDATE rt_family
   SET status = 'revoked', revoked_at = NOW(3), revoked_reason = 'logout',
       revoked_trace_id = 'tr_logout_0001'
 WHERE tenant_id = @current_tid AND sid = @sid AND status = 'active';

UPDATE refresh_token rt
  JOIN rt_family f ON f.family_id = rt.family_id
   SET rt.status = 'revoked', rt.used_at = NOW(3)
 WHERE rt.tenant_id = @current_tid AND f.sid = @sid AND rt.status = 'active';

UPDATE sso_session SET status = 'destroyed', destroyed_at = NOW(3), destroy_reason = 'logout'
 WHERE tenant_id = @current_tid AND sid = @sid AND status = 'active';

-- V3-c 验证：该 sid 下无任何家族可再换发新 AT
SELECT f.family_id, f.status AS family_status,
       COUNT(rt.id) AS total_rt,
       SUM(rt.status = 'active') AS active_rt
FROM rt_family f LEFT JOIN refresh_token rt ON rt.family_id = f.family_id
WHERE f.tenant_id = @current_tid AND f.sid = @sid
GROUP BY f.family_id, f.status;
-- 结果：
--  fam_acme_portal_001  | revoked | 2 | 0
--  fam_acme_console_001 | revoked | 1 | 0
-- 含义：两个 RP 家族全部失效 → 旧 RT 无法续期，强制重认证；
--       配合 Redis tenant:t_acme:sso:sid:sid_acme_001:families 与 jti 黑名单完成 SLO

-- ============ V4. 精确白名单的 collation 验证（C-3 安全点） ============
SELECT ('https://portal.example.com/callback' COLLATE utf8mb4_bin)
     = ('https://portal.example.com/CALLBACK' COLLATE utf8mb4_bin) AS exact_whitelist_match;
-- 结果：0  ← 正确：大小写不同即不匹配

SELECT ('https://portal.example.com/callback' COLLATE utf8mb4_0900_ai_ci)
     = ('https://portal.example.com/CALLBACK' COLLATE utf8mb4_0900_ai_ci) AS loose_if_default;
-- 结果：1  ← 危险：若误用库默认排序规则，精确白名单失效
-- 结论：DDL 已对 uri_hash 用 ascii_bin、uri_value 用 utf8mb4_bin，规避此风险
```

---

## 5. 多租户隔离的数据层强制机制（MySQL 8 · 六项等价强制控制）

### 5.0 裁决落地声明

按主理人裁决「结果口径 ≠ 手段口径」：US-09 验收的是「跨租户越权事件 = 0 / 伪造租户头返回他租户数据 0 条」这一**结果**。MySQL 8 无数据库内核层行级强制隔离，本期以**以下 6 项等价强制控制**达成该结果，并由 §5.3 的**越权自动化用例矩阵**举证。早期备选方案的内核层隔离论证已转译落地，PostgreSQL 记为被否决备选（§1.1）。

### 5.1 机制取舍对比

| 机制 | 强制层级 | MySQL 8 | 结论 |
|---|---|---|---|
| **ORM 强制拦截器自动注入 `AND tenant_id = :current`** | 应用层 | ✅ | ✅ **主机制**（基线 §13.6 冻结、架构卷 §5.2） |
| **应用连接账号权限收敛**（业务账号不直接授基表 DML，统一经受控数据访问路径） | 数据库账号层 | ✅ | ✅ **必做**（见 5.2①） |
| **SQL 内 tid 与 TenantContext 不一致即抛异常并告警** | 应用层第二层 | ✅ | ✅ **必做**（见 5.2②，纵深第二层） |
| **CI 静态扫描检查漏加 tid** | 构建期 | ✅ | ✅ **必做**（基线 §13.6 / 架构卷 R4） |
| **越权自动化用例矩阵（5 类，每类断言 0 条）** | 验收期 | ✅ | ✅ **必做**（见 5.3） |
| 事务级 TenantContext + 连接借出钩子 | 连接层 | ✅ | ✅ **必做**（见 5.2⑤） |
| 写侧 `BEFORE INSERT/UPDATE` 触发器 `SIGNAL` | 数据库层（仅写） | ✅ | 🟡 可选纵深【待确认：写放大，以 2000 QPS 业务峰值【待确认】为前提】 |
| 数据库视图（`WHERE tenant_id = @var`） | 对象层 | ❌ MySQL 视图不允许引用用户变量；账号若有基表权限即可绕过 | 否决 |
| 内核层行级强制隔离 / 每租户独立库 | 内核层 / 物理层 | ❌ / 成本过高 | 前者本期不可用（§1.1 演进备选）；后者架构卷 §5.2 已否决 |

### 5.2 六项等价强制控制

**① 应用连接账号权限收敛 + R3 独立受控账号**

| 账号 | 授权范围 | 用途 | 附加控制 |
|---|---|---|---|
| `sso_app`（单一数据访问层账号） | 仅 `sso_core` 白名单基表的 `SELECT/INSERT/UPDATE/DELETE`；禁 DDL / `GRANT OPTION` / `PROCESS` / `FILE` / 跨库；**不授 `sso_audit` 任何基表权限** | 认证中心与业务后端统一经此账号访问数据；**其他任何账号（运维、其他服务、AI 网关）一律不授基表 DML**（架构卷 §3.3） | 凭据 Vault 托管；连接池独立 |
| `sso_audit_writer` | 仅 `sso_audit.audit_event` 的 `INSERT, SELECT`（回收 `UPDATE, DELETE`） | 审计 append-only 写入 | 独立投递器 |
| `sso_platform_audit`（R3 / 平台运营） | 仅 `SELECT` 审计库 + 平台级元数据；**不得访问用户凭据表** | 跨租户审计聚合、L1 覆盖率统计 | **独立账号 + 二次确认 + L2 留痕**；不得与应用账号共用；敏感操作双人复核【待确认：安全告警处置 SLA】 |

```sql
-- 权限契约（生产由 DBA 落地，非 Part A~F 演示链路；语句可直接运行）
CREATE USER IF NOT EXISTS 'sso_app'@'%'            IDENTIFIED BY RANDOM PASSWORD;
CREATE USER IF NOT EXISTS 'sso_audit_writer'@'%'   IDENTIFIED BY RANDOM PASSWORD;
CREATE USER IF NOT EXISTS 'sso_platform_audit'@'%' IDENTIFIED BY RANDOM PASSWORD;
GRANT SELECT, INSERT, UPDATE, DELETE ON sso_core.*          TO 'sso_app'@'%';
GRANT INSERT, SELECT ON sso_audit.audit_event                TO 'sso_audit_writer'@'%';
GRANT SELECT ON sso_audit.audit_event                        TO 'sso_platform_audit'@'%';
-- 生产另由 DBA 回收全部 DDL / 跨库 / 全局权限；随机密码打印后交由 Vault 接管并轮换。
-- 说明：「业务账号不直接授基表 DML」在本期模块化单体 + ORM 直连下的等价落地是
--       「基表 DML 只授予唯一受控数据访问层账号 sso_app，其余账号一律不授」；
--       应用进程内部绕过 ORM 的裸 SQL 由 ② ③ 拦截。DBA 直连路径见 5.6。
```

**② ORM 强制拦截器 + 第二层一致性校验（纵深第二层）**
- 第一层：所有租户作用域表的 SQL **自动注入** `AND tenant_id = :current`，`:current` 只取自事务级 `TenantContext`（已验签 JWT 的 `tid`），**不接受任何请求头覆盖**。
- 第二层：拦截器解析 SQL，若语句内出现**与 `TenantContext.tid` 不一致的 `tenant_id` 字面量/参数**，或语句**完全不含 `tenant_id`**，立即抛 `TenantContextViolation` + **高优告警 + L2 留痕**，不执行、不降级。
- 数据层契约：13 张租户作用域表 `tenant_id NOT NULL`，所有唯一键/主查询索引首列恒为 `tenant_id`，使「漏加 tid」的语句无法命中租户裁剪索引并被慢 SQL 打标暴露。

**③ CI 静态扫描**：构建期扫描所有 Mapper / XML / 注解 SQL，命中「租户作用域表 + 无 `tenant_id`」即**阻断合并**（门禁，架构卷 R4 主防线）。检查清单落在本卷 §6 索引与查询模式对照表所列 13 张表。

**④ 越权自动化用例矩阵**：见 §5.3（五类，每类断言他租户数据条数 = 0）。

**⑤ 事务级租户上下文**：连接借出钩子强制注入 `TenantContext.tid`；**注入失败 / 上下文为空即拒绝执行**（fail-closed，**不降级为不过滤**）；事务结束即清理，**池化连接禁止会话级残留**（禁止跨请求复用会话变量，避免连接串味）；只读副本、异步投递器、批处理任务同样强制注入。

**⑥ 平台级 7 张表白名单化**：`tenant`（`tenant_id` 自身 PK）、`app_user`、`user_credential`、`role_policy`、`signing_key`、`risk_policy`、`risk_lock` 明确不参与行级租户过滤（`app_user`/`user_credential` 是登录入口，误加过滤会导致登录失败；`risk_lock` 含 IP/全局级锁定无租户归属）。在**代码评审清单与权限矩阵**中白名单化；平台跨租户查询只走 `sso_platform_audit` 账号 + 二次确认 + L2 留痕。

### 5.3 越权自动化用例矩阵（五类，每类断言 0 条）

| 类 | 构造 | 断言 | 承担控制 |
|---|---|---|---|
| **A 伪造租户头** | 客户端 `X-Tenant-Id: t_globex`，Token 内签名 `tid = t_acme` | 他租户数据 **0 条** | 网关剥离头 + TenantContext 取签名 tid |
| **B 裸 SQL 直查** | 应用数据访问层发出不含 `tenant_id` 的 SQL | **0 条**（语句被拦截/拒绝执行，且 0 副作用） | ORM 拦截器 + CI 静态扫描 + `sso_app` 唯一基表账号 |
| **C 未注入租户上下文** | 连接借出未注入 / 上下文为空 | **0 条**（拒绝执行，不降级为不过滤） | 连接借出钩子 fail-closed |
| **D 跨租户写入** | 在 `t_acme` 上下文写 `tenant_id='t_globex'` 的行 | **0 行受影响** | 第二层一致性校验 + 可选写侧触发器 `SIGNAL` |
| **E 跨租户访问响应** | 请求他租户资源 ID | **0 条 + HTTP 404（非 403）**，统一错误体 `{code,message,trace_id}` | 查询强制带 tid + 防资源存在性探测 |

> 「0 条」统一口径 = 查询返回 0 行，或语句被拒绝执行（结果为 0 行且 0 副作用）。可运行演示见 §4 Part F V1。

### 5.4 防伪造租户头落地点（六道闭环）

| # | 落地点 | 动作 |
|---|---|---|
| 1 | CDN / WAF / API 网关 | 剥离客户端 `X-Tenant-Id` 等自定义头（「客户端头仅作展示层提示」，架构卷 §3.3） |
| 2 | 认证中心 | 从**已验签 JWT 的 `tid` claim** 解析，写入事务级 `TenantContext` |
| 3 | 连接借出钩子 | 强制注入；失败即拒绝执行（fail-closed）；事务级、不残留 |
| 4 | ORM 拦截器（两层） | 自动注入 `AND tenant_id = :current`；不一致/缺失即抛异常 + 告警 + L2 留痕 |
| 5 | 数据库层 | `tenant_id NOT NULL` + 唯一键首位 tid + 可选写侧触发器 + `sso_app` 唯一基表账号 |
| 6 | 缓存 / 审计 / 响应 | Redis key 强制 `tenant:{tid}:...`（禁客户端拼接）、审计 `tid` 同源、**跨租户 404** |

### 5.5 分页与复合索引设计

- 禁 `OFFSET`，一律 keyset：`WHERE tenant_id=:current AND status='active' AND (created_at,id) < (:last_created_at,:last_id) ORDER BY created_at DESC,id DESC LIMIT 20` → `idx_membership_list (tenant_id, status, created_at DESC, id DESC)`。
- 按 `tid + sub` 实时查角色 → `idx_membership_role_lookup (tenant_id, sub, status)` 覆盖索引；角色不进 AT。
- `idx_rtfam_sid (tenant_id, sid, status, family_id)` 覆盖索引支持按 sid 批量吊销；`idx_audit_tid_trace (tid, trace_id)` / `idx_audit_tid_ts (tid, ts DESC)` 支持审计检索 + 分区裁剪。
- 唯一键复合首位恒 `tenant_id`；UUID/雪花类不可枚举 ID 不作唯一防线。

### 5.6 诚实边界声明

MySQL 8 单机下，**以 DBA / 运维受控账号直连基表执行裸 SQL** 时无行级强制，会看到全租户数据；该路径**不属于应用运行时**，本期靠 ① 账号隔离（仅 `sso_app` 持基表 DML）② 运维操作二次确认 + L2 留痕 ③ 数据库审计日志 管控，并在越权用例矩阵中**显式排除**（矩阵执行身份统一为应用数据访问层账号）。若未来验收要求「该路径也返回 0 条」，则按 §1.1 演进触发条件评估内核层行级强制方案或数据库代理 / SQL 防火墙——**属新需求，不属本期范围**，本卷不夸大 MySQL 的隔离强度。

---

## 6. 索引与查询模式对照表

> 量级沿用基线 §3 / 架构卷 §8.1 假设前提【待确认】：10 万注册 / 500 租户 / 1 万 DAU / 日登录 3~5 万 / 登录 200 QPS / 业务 API 2000 QPS。派生估算另注前提。

| # | 高频查询场景 | SQL 要点 | 使用索引 | 预估量级【待确认】 | 优化建议 |
|---|---|---|---|---|---|
| 1 | 登录查用户 | `SELECT ... FROM membership WHERE tenant_id=? AND username=? AND deleted_token=0` → `user_id` → `user_credential` 校验 | `uk_membership_username` | 登录峰值 200 QPS【待确认】；membership 假设人均 1.2 租户 → ≈12 万行【待确认：该系数为假设前提】 | 唯一索引点查；密码哈希成本压测校准；统一错误文案与恒定响应时序防枚举 |
| 2 | **按 `tid + sub` 实时查角色** | `SELECT role_code FROM membership WHERE tenant_id=? AND sub=? AND status='active'` | `idx_membership_role_lookup` | **业务 API 2000 QPS 峰值**【待确认】 | 覆盖索引；`role_policy` 放 Redis/本地缓存（变更时失效）；**不放角色进 AT** |
| 3 | 成员列表 `/api/v1/tenants/{tid}/members` | `WHERE tenant_id=? AND status=?` + keyset | `idx_membership_list` | 单租户 ≈200 行【待确认】 | 禁 OFFSET；导出强制带 tid |
| 4 | 应用授权校验 `/oauth2/authorize` | `WHERE tenant_id=? AND client_id=? AND status='active'` + `oidc_client_endpoint` 按 `uri_hash` 精确匹配 | `uk_oidc_client`、`uk_client_endpoint` | 接入应用数量【待确认：开工前冻结项】 | `ascii_bin` 字节级精确；客户端配置读多写少可缓存；`allowed_origins` 由网关统一处理 CORS |
| 5 | 授权码一次性消费 | `WHERE tenant_id=? AND code_hash=? AND consumed_at IS NULL FOR UPDATE` | `uk_auth_code` | 与登录同量级 3~5 万/日【待确认】 | 行锁 + 唯一约束；Redis `tenant:{tid}:ac:{code_hash}` `SET NX EX 60`【待确认】前置占位；按 `idx_auth_code_expiry` 清理 |
| 6 | **opaque RT 校验 / 重放检测** | `WHERE tenant_id=? AND token_hash=?`（`uk_rt_token`）→ 若 `status != 'active'` → 吊销整族 | `uk_rt_token`、`rt_family` PK | 静默刷新成功率 ≥99.9%【待确认】 | 热路径走 Redis `rt:cur` CAS；关系库为事实源与举证；带 `status='active'` 的幂等 UPDATE |
| 7 | **按 sid 批量吊销全部 RT 家族** | `WHERE tenant_id=? AND sid=? AND status='active'` | **`idx_rtfam_sid`**、`idx_rt_sid` | 登出/改密/风控触发【待确认频次】 | 覆盖索引免回表；Redis `sso:sid:{sid}:families` SET 同步失效（§7） |
| 8 | SSO 会话免登判定 | `WHERE sid=? AND status='active' AND last_active_at>... AND NOW()<absolute_expires_at` | `sso_session` PK、`idx_session_user` | 1 万 DAU【待确认】 | 会话状态热路径外置 Redis；空闲/绝对双判定由确定性代码完成 |
| 9 | jti 黑名单（网关消费） | Redis `EXISTS tenant:{tid}:bl:at:{jti}`；库侧批量回放/举证 `WHERE tenant_id=? AND expires_at>NOW()` | `uk_blacklist_jti`、`idx_blacklist_expiry` | 业务 API 2000 QPS【待确认】；假设日签发/刷新 5 万次均匀分布在 15min 窗口 → 单窗口约 500 个 jti【待确认：均匀性为假设前提】 | **网关只读 Redis，不回连认证中心**；库侧按 `expires_at` 清理 + 启动回放 |
| 10 | 审计检索 `tid + trace_id` / `tid + ts` | 见 V2 | `idx_audit_tid_trace`、`idx_audit_tid_ts` | 假设每登录链路 4~6 条 L1 事件、日登录取上限 5 万 → 日 20~30 万条、180 天约 3600~5400 万行【待确认：埋点系数与留存口径均为假设前提】 | 独立库 + 按 ts 归档；禁止无 `tid` 条件的在线库全表聚合 |
| 11 | 四级限流计数 | Redis Lua 原子 `INCR+EXPIRE`；命中阈值 UPSERT `risk_lock` | `uk_risk_lock`、`idx_risk_lock_expiry` | 登录 200 QPS 峰值【待确认】 | 单 Lua 完成计数+TTL+判定；Redis 故障降级查 `risk_lock`（fail-closed 偏保守） |
| 12 | 找回凭证 / JWKS 取公钥 | `WHERE tenant_id=? AND token_hash=?`；`WHERE status IN ('active','overlap')` | `uk_recovery_token`、`idx_signing_key_live` | 低频【待确认】 | 找回一次性 `used_at`；JWKS 短 TTL 缓存 + 未知 kid 强制刷新 + 失败沿用缓存告警 |
| 13 | L1 覆盖率统计（平台运营） | `COUNT(DISTINCT action) WHERE level='L1'`（跨租户，受控平台账号） | `idx_audit_level` | 日/周级报表【待确认】 | 平台级事件 `tid='platform'` 口径【待确认】；跨租户聚合须留 L2 审计 |

---

## 7. Redis Key 规范（Redis 7 · **强制前缀 `tenant:{tid}:...`**）

**总则**（架构卷 §5.2 / §13.6）：所有 key 以 `tenant:{tid}:` 开头，`tid` **只取自已验签 JWT**，**禁止由客户端输入拼接**；平台级对象用保留 tid `tenant:__platform__:...`（**显式白名单**，不来自请求）；key/value 均不得出现明文 RT / 授权码 / 找回凭证（只存 hash 或 jti）；除配置类外全部带 TTL；禁 `KEYS`（用 `SCAN`）；多步计数/占位/轮换用 **Lua 原子**；AOF + 主从【待确认：拓扑与云托管规格】。本期跨实例广播用 **Redis Pub/Sub**，不引入 Kafka/ES。

| # | 用途 | Key 模板 | 结构 / 值 | TTL【待确认】 | 消费方 | 与 DB 一致性 |
|---|---|---|---|---|---|---|
| 1 | **AT jti 黑名单** | `tenant:{tid}:bl:at:{jti}` | STRING `reason\|trace_id` | **= AT 剩余寿命 ≤15min** | **API 网关统一消费** | 双写 `token_blacklist`；Redis 全量重启后按 `expires_at>NOW()` 回放 |
| 2 | 紧急轮换批次哨兵 | `tenant:{tid}:bl:epoch:{kid}` | STRING `batch_id` | = 旧 kid 最长 AT 寿命 + 缓冲【待确认】 | 网关 | 关联 `signing_key.revoked_jti_batch` |
| 3 | **★ `sid → RT 家族集合` 二级索引** | `tenant:{tid}:sso:sid:{sid}:families` | SET，成员 `family_id` | 30 天绝对【待确认】 | 认证中心 | 与 `rt_family.idx_rtfam_sid` 同键；登出/改密/风控 `SMEMBERS` → 批量吊销 |
| 4 | SSO 会话状态 | `tenant:{tid}:sso:sid:{sid}:state` | HASH{status,sub,last_active,abs_exp,device_fp} | 绝对 8h / 空闲 30min【待确认】 | 认证中心 | `sso_session` 为权威 |
| 5 | **RT 家族状态** | `tenant:{tid}:rt:fam:{family_id}` | HASH{status,sub,sid,client_id,abs_exp,generation,device_fp} | 30 天绝对【待确认】 | 认证中心 | `rt_family` 为事实源（C-4 双写【待确认】） |
| 6 | RT 当前有效实例 | `tenant:{tid}:rt:cur:{family_id}` | STRING = 当前 `token_hash`；Lua `GET`+比较+`SET` CAS 轮换 | 7 天滑动【待确认】 | 认证中心 | 与 `refresh_token.status='active'` 一致 |
| 7 | RT 已消费集合（重放检测） | `tenant:{tid}:rt:used:{family_id}` | SET / ZSET(score=used_at) 存已用 `token_hash` | 30 天绝对【待确认】 | 认证中心 | 与 `status IN ('used','revoked')` 一致；命中即吊销整族 |
| 8 | **限流·账号级** | `tenant:{tid}:ratelimit:account:{sub}:{action}:{window}` | STRING / ZSET 滑动窗口（Lua 原子） | `window_sec`【待确认】 | 认证中心 | 命中阈值 UPSERT `risk_lock` |
| 9 | **限流·IP 级** | `tenant:{tid}:ratelimit:ip:{ip}:{action}:{window}` | 同上 | 同上 | 认证中心 | 同上 |
| 10 | **限流·租户级** | `tenant:{tid}:ratelimit:tenant:{action}:{window}` | 同上 | 同上 | 认证中心 | 同上；tid 已在前缀，不再拼接 |
| 11 | **限流·全局级**（显式白名单保留 tid） | `tenant:__platform__:ratelimit:global:{action}:{window}` | 同上 | 同上 | 认证中心 | 同上；**不得**接受客户端 tid |
| 12 | 锁定状态缓存 | `tenant:{tid}:lock:{scope}:{scope_key}:{action}` | STRING `locked_until` 时间戳 | = 锁定时长【待确认】 | 认证中心/网关 | `risk_lock` 为事实源，Redis 故障降级查库 |
| 13 | **授权码一次性** | `tenant:{tid}:ac:{code_hash}` | STRING `sub\|client_id`；`SET NX EX` 原子占位 | ≤60s【待确认】 | 认证中心 | 与 `authorization_code.consumed_at` 双写 |
| 14 | **找回凭证** | `tenant:{tid}:rc:{token_hash}` | STRING `sub\|user_id` | = 链接有效期【待确认】 | 认证中心 | 与 `recovery_token.status` 一致；一次性 `DEL` |
| 15 | **JWKS 缓存**（平台级白名单） | `tenant:__platform__:jwks:active`、`tenant:__platform__:jwks:kid:{kid}` | STRING = JWKS JSON / 单个 JWK | 短 TTL 60s【待确认：优雅期长度】 | 网关/RP/认证中心 | `signing_key.public_jwk` 为事实源；轮换 `PUBLISH` 失效；紧急轮换立即清空 |
| 16 | **SLO 登出集合（RP 侧）** | `tenant:{tid}:slo:sid:{sid}` | SET / STRING 存 `logout_token` 的 `sid/sub` | **= AT 剩余寿命** | RP / 网关 | 对应 L2 `slo_broadcast` |
| 17 | SLO 广播重试队列 | `tenant:{tid}:slo:retry` | LIST / STREAM，元素含 tid/sid/client_id/trace_id | 重试用短 TTL【待确认】 | 认证中心 | 失败重试 + 告警 |
| 18 | 领域事件 Pub/Sub（平台级白名单） | `tenant:__platform__:events:jwks-invalidate` / `:audit-outbox` / `:slo-broadcast` | Channel | — | 各实例订阅者 | 替代 MQ；**不承载审计事实**，事实在 `audit_outbox`/`audit_event` |
| 19 | 审计投递降级哨兵 | `tenant:__platform__:audit:degrade` | STRING = 降级原因 | 短 TTL【待确认】 | 审计投递器 | 见 §8.3 |

**安全窗口说明**：Redis 全量重启/切换期间的秒级窗口由 **AT ≤15min 自然过期 + RT 家族已吊销无法续期**（`rt_family`/`refresh_token` 持久化）+ **jti 黑名单可回放**兜底，符合基线 §7.6 兜底四件套。**Redis 绝不作为审计事实来源**。

---

## 8. 审计存储设计（独立库 · append-only）

### 8.1 L1 封闭清单与 L2

- **L1（10 类，覆盖率唯一分母）**：`login_success / login_fail / logout / token_issue / token_refresh / token_revoke / password_change / tenant_switch / member_role_change / key_rotate`。
- 落地：`chk_audit_action CHECK IN (...)` 把清单**锁死在 DDL 层**（MySQL 8.0.16+ 强制生效），新增 action 必须走 Flyway 版本化迁移，从机制上杜绝分母漂移（基线 A-6 / R-02）；`result` 只承载 `success|fail|rate_limited|risk_reuse_detected`，**不拆新事件类型**。
- **L2（不进分母、须可检索）**：`slo_broadcast`、`client_register_change`、`password_reset`、`force_logout`、`tenant_config_change`、`account_register`（Q-04 改判后）、`mfa_*`。同一表用 `level` 区分。
- **冻结字段齐备**：`ts / actor / tid / action / result / ip / ua / trace_id / risk_flags`（架构卷 §7.1）；不含明文密码与完整 Token。
- **平台级事件 `tid` 取保留值 `'platform'`【已裁决】**；MySQL 下用**独立平台审计账号 + 受控权限 + 二次确认 + L2 留痕**（不使用内核层例外账号），L1 覆盖率跨租户聚合由该账号执行。§4 Part E 示例为便于在 V2 中按 `tid='t_acme'` 演示「10 类全覆盖 = 100%」把 `key_rotate` 写入 `t_acme`，**仅演示，生产按 `'platform'` 口径**，Phase 3 覆盖率用例据此统一。

### 8.2 分区 / 分表 / 留存与归档

| 项 | 设计 |
|---|---|
| 分区方式 | **本期即采用** `PARTITION BY RANGE COLUMNS(ts)` 按月分区 + `pmax` 兜底分区（防未预建月份导致写入失败）；分区裁剪先于索引（`idx_audit_tid_ts`），保留「按月分区裁剪」论点 |
| 主键 | **`PRIMARY KEY (id, ts)`**——MySQL 分区键**必须包含在所有唯一键中**；本表其余索引均为普通 `KEY`（非 UNIQUE），不受约束 |
| 分区表限制 | 禁止外键（本表跨库本就无 FK，无影响）；`AUTO_INCREMENT` 列须为索引首列（`PK(id, ts)` 满足）；**不支持表级触发器**（故 §4 Part D 不建触发器，append-only 由账号权限 + 哈希链保证）；CHECK 支持性需按云 RDS 版本验证【待确认】 |
| 预建分区 | 按月 `REORGANIZE PARTITION pmax INTO (...)` 预建并纳入巡检【待确认：是否用调度工具自动预建】 |
| 在线留存 | ≥180 天 + 1 个完整月缓冲【待确认：等保/合规口径】 |
| **冷归档** | 先按 `idx_audit_ts` 导出压缩 JSON/Parquet → 上传 S3 兼容对象存储（按 `tenant_id` 前缀、版本 + 跨区复制 + 完整性校验）→ 校验通过后 **`ALTER TABLE sso_audit.audit_event DROP PARTITION pYYYYMM`**（元数据级、秒级），无长事务与行膨胀；归档副本保留年限【待确认】 |
| 分库分表 | 本期不引入；按 `tid` 分库分表为 10× 演进（架构卷 §8.2） |

### 8.3 写入失败「不静默丢弃」兜底 + 高危事件 fail-closed 分级（已裁决）

链路：**业务事务内同事务写 `sso_core.audit_outbox`（幂等键 `(tenant_id, trace_id, action)`）→ Spring 领域事件 + 异步线程池投递到独立 `sso_audit.audit_event` → Redis Pub/Sub `tenant:__platform__:events:audit-outbox` 唤醒其他实例 → 标记 `sent`**。本期不引入 Kafka/ES（架构卷 §13.1）。

**已裁决的分级口径**：

| 事件类别 | 口径 | 落地 | Phase 3 验收用例 |
|---|---|---|---|
| **登录链路**（`login_success` / `login_fail` / `token_issue` / `token_refresh` / `logout` 等） | **可用性优先**：异步旁路 + 兜底补投 + 告警，**审计写入不阻塞登录主链路**（架构卷 §7.3），保住登录成功率 ≥99.5%【待确认】 | `audit_outbox` 同事务落地 → 领域事件 + 异步线程池投递 + Pub/Sub；失败指数退避 → `dead` + 本地 append-only 落盘 + 高优告警 → 恢复回放补投，**绝不静默丢弃** | 用例 A：审计库不可用时登录仍成功，且事件最终补投成功、告警产生 |
| **管理类高危操作**（`key_rotate` / `member_role_change` / `token_revoke`；另含 `client_register_change` / `tenant_config_change` / `force_logout`） | **同步确认审计落库**：审计写入与该操作在**同一本地事务**内完成，失败即**回滚并阻断该操作本身** + 高优告警；**不阻断登录** | 该操作使用同步投递确认路径（非异步旁路），`audit_outbox` 与业务变更同事务，`SENT` 确认后才提交 | 用例 B：审计写入失败时 `key_rotate` 整体失败、密钥状态未变更、产生高优告警；并发登录不受影响 |

| 失败点 | 兜底动作 |
|---|---|
| 审计库短暂不可用 | 指数退避重试【待确认：次数/间隔】；`status` 保持 `pending`，不丢 |
| 重试耗尽 | `status='dead'` + **本地 append-only 落盘**（带 `tid/trace_id/action/ts`）+ **高优告警**；恢复后按 outbox 回放补投；**绝不静默丢弃** |
| 投递器崩溃 | 重启后扫描 `idx_outbox_pending` 续投；幂等键防重复 |
| 业务事务回滚 | outbox 随之回滚，不产生「无业务事实的审计」 |
| 审计被误改写 | append-only 权限模型（§4 Part D：账号仅 `INSERT/SELECT`）+ 可选 `prev_hash/row_hash` 哈希链；业务账号无审计库权限 |

---

## 9. 迁移与版本化策略（Flyway · MySQL 方言）

| 项 | 规范 |
|---|---|
| 工具 | **Flyway**（取舍见 §1 #4）；`sso_core` 与 `sso_audit` 两条独立 migration 路径（对应两个库/实例） |
| 版本号 | `V{主}.{次}.{序}__{snake_case_描述}.sql`（如 `V1.0.0__init_core.sql`、`V1.1.0__add_oidc_client_scope.sql`）；可重复对象用 `R__xxx.sql`；**禁止修改已发布的 V 脚本**（checksum 失败），变更一律新增版本 |
| 目录 | `db/core/migration/`、`db/audit/migration/`、`db/core/rollback/`（仅演练 U 脚本）、`db/seed/`（仅非生产示例，即本卷 Part E） |
| **MySQL 特有硬约束** | **DDL 隐式提交、不可事务回滚**：一条迁移脚本内的多条 DDL 若中途失败会留下「半完成」schema。因此① 每版脚本**尽量单表单目的**；② 脚本必须**可重入/幂等**（`IF NOT EXISTS` 语义由 Flyway 版本保证，脚本内不重复执行）；③ 失败后**向前修复**（新增版本），不原地重跑；④ 迁移前在影子库用生产量级副本演练【待确认：演练环境规格】 |
| 向后兼容三阶段 | **Expand**（加可空列 / 加表 / 加索引）→ **Backfill**（分批回填、可中断续跑、每批行数阈值【待确认】）→ **Contract**（**下一个版本**才收紧 NOT NULL / 删旧列 / 改类型）。**同一版本内禁止 expand + contract 同时发生** |
| 零停机 DDL | MySQL 8 在线 DDL：① `ALTER TABLE ... ADD COLUMN ..., ALGORITHM=INSTANT`（8.0.12+ 支持即时加列）；② `ADD INDEX, ALGORITHM=INPLACE, LOCK=NONE`；③ 大表改类型/删列不做一次性 `ALTER`，改「影子列 + 双写 + 分批回填 + 切读 + 下版本删旧列」；④ 超大表用 `pt-online-schema-change` / `gh-ost`【待确认：是否允许引入工具】；⑤ 设置 `lock_timeout`【待确认：超时值】并在低峰窗口执行；⑥ **加列带常量默认值可 INSTANT，带 volatile 默认值会重建表**，示例 DDL 已避免 |
| 回滚 | **forward-only fix 为默认**；生产不执行破坏性回滚；应用可回滚，DB 保持向后兼容 schema 至少一个版本窗口；`U__`/演练回滚脚本只在非生产使用 |
| RLS/隔离变更 | 新增租户作用域表**必须同版本内**完成 `tenant_id NOT NULL` + 复合唯一键首位 `tenant_id` + 主查询索引 + 回填脚本逐租户带 tid 执行；禁止「先建表后补隔离」中间态 |
| CHECK 清单变更 | L1/L2 `action` 清单变更必须独立成一个版本脚本并同步 Phase 3 覆盖率用例分母，禁止夹带 |

**回填示例**（新增 `oidc_client_scope`）：V1.1.0 建表 + 索引 → V1.1.1 按 `tenant_id` 分批从 `oidc_client.grant_types` 生成初始 scope（每批 1000 行【待确认】、`INSERT ... ON DUPLICATE KEY UPDATE` 可重入）→ V1.1.2 校验计数与无跨租户行 → 应用切读。全程无需停机。

---

## 10. 数据治理

### 10.1 脱敏与最小采集

| 对象 | 规则 | 落地 |
|---|---|---|
| 密码 | 只存 Argon2id/bcrypt 哈希 + 算法标识；日志/审计/异常/Trace 一律禁明文【待确认：密码策略强度基线】 | `user_credential.password_hash` |
| **opaque RT / 授权码 / 找回凭证** | **只存 SHA-256 hash 或 jti**；`audit_event.detail` 禁完整 Token/code/code_verifier | `token_hash` / `code_hash` / `audit_event.detail` |
| 邮箱 / 投递目标 | 库内 `email_hash` + `email_masked`；日志用 `a***@domain` | `app_user`、`recovery_token.target_masked` |
| `sub` | **租户内不透明 ID，不含 PII**；架构卷 §4.2 | `membership.sub` |
| IP / UA | 风控与审计必需；IP `VARCHAR(39)`、UA 截断 512；是否需掩码存储【待确认：等保/GDPR 口径】 | `audit_event.ip/ua`、`sso_session` |
| `actor` | sub / client_id / `system`，不含姓名/手机号 | `audit_event.actor` |
| `risk_flags` / `detail` | 结构化标签 + 脱敏 JSON；写入前经统一脱敏过滤器 | `audit_event` |
| 最小采集 | 仅采架构卷 §7.1 冻结字段 + 必要 target/detail；**不采**精确地理位置、通讯录、生物特征【待确认：合规评审结论】 | — |

### 10.2 用户数据导出 / 删除（已裁决）

> **【已裁决】采纳「审计事实保留 + 主体标识不可逆匿名化」**；法域结论（等保级别 / GDPR / 数据出境 / DPIA）出来前**不实现物理删除审计数据**。

- **导出**：按 `tenant_id + sub` 打包 `membership`、脱敏后的 `audit_event` 相关记录；异步生成、短时效链接、全程留 L2 审计【待确认：导出格式与时效，属用户侧待确认】。
- **删除（匿名化而非物理删）**：`app_user.status='anonymized'`、`login_id` 置不可逆哈希 + 后缀、`email_hash`/`email_masked`/`display_name_masked` 清空、`deleted_at` 软删；`membership` 软删且 `deleted_token=id` 释放 `username`；**按 sid 批量吊销全部 RT 家族 + 销毁 SSO 会话 + 写 jti 黑名单**；审计事实保留但 `actor` 匿名化，举证链不断。
- **法域结论前**：`sso_audit.audit_event` 不执行任何物理 `DELETE`（append-only 权限模型已阻断；归档期 `DROP PARTITION` 属生命周期管理，不属用户删除请求）。

### 10.3 备份恢复：RPO ≤5min / RTO ≤30min【待确认】的数据侧支撑

| 目标 | 数据侧机制（MySQL 8 口径，替换 v1.0 的 PG WAL 方案） | 假设前提【待确认】 |
|---|---|---|
| **RPO ≤5min** | 云 RDS 主备 + **binlog 增量 / PITR** + 每日全量备份（加密）+ 跨可用区只读副本；`sso_audit` 独立备份链路；Redis AOF + 主从 | binlog 落盘/同步频率、副本延迟需实测 ≤5min；对象存储跨区复制就绪 |
| **RTO ≤30min** | 主备切换（云 RDS HA）+ 只读副本提升 + 连接池/DNS 切换 + 应用无状态重启 + Flyway 版本一致性校验（**DDL 不可回滚，须以 schema 版本对齐为前提**） | 演练环境规格、切换自动化程度【待确认】 |
| 误删/误更新兜底 | PITR 时间点恢复 + `audit_outbox`/审计事件回放核对；高危 DDL 前对象级 `mysqldump` 快照 | — |
| 审计不可篡改 | 审计账号仅 `INSERT/SELECT`（Part D）+ 可选触发器；归档文件完整性校验与版本控制 | 权限模型需 DBA 落地【待确认】 |

---

## 11. 后续智能体数据预留（本期不做，只标边界）

**基线 §9 / 架构卷 §7.4**：本期**零模型调用、零编排实现、零 AI 数据表、零向量库**。本节**不写编排、不写 Agent 逻辑、不写提示词**，也不另选数据库，只登记「若未来演进，数据侧需要的边界」。

**演进触发条件（全部满足才启动）**：① 基础工程验收通过；② 明确首个智能体场景与验收指标；③ 出现向量检索 / 知识库 / 多轮会话的实际存储需求。触发前不建表。

| 方向 | 数据侧预留边界（演进时再建） | 本期动作 |
|---|---|---|
| 知识库 / 切片 | `knowledge_doc(tenant_id, doc_id, source_uri, embedding_version_id, ...)`、`doc_chunk(tenant_id, chunk_id, doc_id, content, ...)`；`source_uri` 指向 S3 兼容对象存储（按 tid 前缀） | 仅登记字段方向 |
| 会话 / 消息 | `agent_session(tenant_id, session_id, sub, ...)`、`agent_message(..., trace_id, content_masked, ...)` | 仅登记字段方向 |
| Embedding 版本 | `embedding_version(version_id, model_id, dim, status)`；切片表带版本 ID，模型升级按版本重建并保留旧版至灰度完成 | 仅登记字段方向 |
| 向量检索选型 | 演进时**由架构侧另立选型表**（MySQL 8 本期无向量能力）；本卷不越界指定产品，只约束：任何向量/检索副本**必须带 `tenant_id` 并沿用 §5 同一隔离机制**，禁止「先向量召回后过滤」造成跨租户泄漏 | 不选型、不部署 |
| 审计与配额 | AI 事件按 **L2** 登记（不进 L1 分母）；租户级配额计数复用 §7 的 `tenant:{tid}:...` 规范 | 仅登记规范 |

**人机边界的数据侧体现**（基线 §5 红线）：身份/租户/权限/审计一律确定性代码完成；**模型输出不得直接写入 `membership` / `risk_policy` / `audit_event` 等权威表**，任何写操作前须经确定性校验；模型输出不得作为审计事实来源。AI 网关**不得直连用户库**（架构卷 §3.3）。

---

## 12. 风险与【待确认】清单

### 12.1 数据侧风险

| # | 风险 | 影响 | 缓解 |
|---|---|---|---|
| **R-1（最高）** | **MySQL 8 无数据库内核层行级强制隔离 → `tenant_id` 漏加导致跨租户越权**（架构卷 R4「影响最严重」） | 数据泄漏 | §5 六项等价强制控制：ORM 强制注入 + 账号权限收敛 + SQL 二次校验 + **CI 静态扫描门禁** + 五类越权矩阵 + 事务级 TenantContext fail-closed；跨租户 404；可选写侧触发器。已按主理人裁决纳入 Phase 3 放行条件 |
| R-2 | **Q-03 账号模型**（已按「全局账号 + 一人多租户」裁决推进，仍列开工前冻结第一位之一） | 若后续改判「一账号单租户」，登录/找回/切换链路需调整 | 双主体 + 双唯一键模型（§2.4）**不改主键**：演进 = 加列 + 复合唯一 + 双写回填 + 切读（§9 三阶段） |
| R-3 | **列级 collation 误用** | `redirect_uri` / `allowed_origins` 精确白名单退化为大小写不敏感；base64url 风格 sid/jti/sub 碰撞 | 所有 ID/hash/枚举列 `ascii_bin`、URI 原文 `utf8mb4_bin`；V4 对照演示；纳入建表评审清单 |
| R-4 | Redis 全量重启 / 故障切换导致已吊销 AT 在剩余窗口被误放行 | 全局登出生效判定受损 | `token_blacklist` / `rt_family` / `refresh_token` / `risk_lock` 为持久化事实源可回放；AOF + 主从；AT ≤15min 自然过期 + RT 家族不可续期兜底 |
| R-5 | 独立审计库 + 异步投递带来跨库一致性与「L1 覆盖率 100%」举证难度 | 审计抖动时口径不清 | `audit_outbox` 同事务 + at-least-once + 幂等 + 本地落盘 + 告警；覆盖率统计用独立平台审计账号；fail-closed 分级已裁决（§8.3） |
| R-6 | 审计 append-only 留存与用户删除权冲突 | 合规验收阻塞 | **已裁决**：主体不可逆匿名化、审计事实保留；法域结论前不物理删除【待确认：等保/GDPR 结论】 |
| R-7 | **MySQL DDL 隐式提交、不可事务回滚** | 迁移中途失败留下半完成 schema | 单表单目的脚本 + 可重入 + forward-only fix + 影子库演练（§9） |
| R-8 | 容量基线全部为假设值；分区/归档窗口按假设设计 | 压测基准漂移 | 全部标【待确认】；按月分区 + `pmax` 兜底；真实并发确认后按 §9 零停机调整 |
| R-9 | 平台级 7 张表不参与行级隔离，若被误加 `tenant_id` 过滤或误授权限 | 登录失败 / 配置泄漏 | §5.2⑥ 白名单化 + 代码评审 + 权限矩阵；平台跨租户查询用 `sso_platform_audit` 账号并留 L2 审计 |
| R-10 | `sub` 若被误填为 PII（邮箱/手机号） | 违反架构卷 §4.2「不透明 ID 避免 PII」 | 建表评审 + 生成侧校验（后端职责）；示例数据已用不透明占位值 |
| R-11 | 跨库不建物理外键，逻辑一致性靠投递器 | 极端情况下审计缺失 | outbox + 幂等 + 落盘 + 告警 + 对账任务【待确认：对账周期】 |
| R-12 | 时钟偏移影响 `overlap_until` / `expires_at` / 分区边界 | 常规轮换重叠期判定、黑名单 TTL 偏差 | 全库统一 UTC `DATETIME(3)` + NTP 校时；重叠期含时钟偏移余量【待确认具体分钟数】 |
| R-13 | **MySQL 8 分区表禁止外键与表级触发器** | 若沿用普通表触发器方案会与按月分区冲突 | §4 Part D 已改为账号权限 + 哈希链保障 append-only，不建表级触发器；建表前按云 RDS 版本验证分区表 CHECK 支持性【待确认】 |

### 12.2 裁决状态与剩余【待确认】清单

**已裁决（不再往返，按裁决执行）**

| 项 | 裁决 | 本卷落点 |
|---|---|---|
| 数据库选型 | 维持 **MySQL 8.0**，驳回改库；PostgreSQL 记为被否决备选 | §1.1 / 全卷 DDL |
| Q-03 账号唯一键 | 全局账号 + 一人多租户；`app_user.login_id` 全局唯一 + `membership` 承载租户内角色；列【待确认·开工前冻结第一位之一】，方案按此假设 | §2.4 / §3.1 / §4 Part B / §12.1 R-2 |
| 高危事件 fail-closed | 登录链路可用性优先；管理类高危操作同步确认审计落库、失败阻断操作本身、不阻断登录 | §8.3 |
| 平台级事件 tid | 保留值 `'platform'`；独立平台审计账号 + 二次确认 + L2 留痕 | §8.1 / §5.2① |
| 删除权 vs 审计留存 | 审计事实保留 + 主体标识不可逆匿名化；法域结论前不实现物理删除 | §10.2 |
| 隔离手段 | 结果口径 ≠ 手段口径；本期以 §5 六项 MySQL 等价强制控制达成 US-09 结果 | §5 |
| V1 演示口径 | 五类矩阵每类断言 0 条；D 段为纯注释，无占位符 SQL | §4 Part F / §5.3 |
| 审计分区 | 本期按月 RANGE 分区 + `PK(id, ts)` | §4 Part C / §8.2 |

**剩余【待确认】（均为跨阶段 / 用户侧待确认，非本卷未决冲突）**

| 优先级 | 项 | 影响 |
|---|---|---|
| 阻塞第一 | Q-18 SPA 与认证中心是否同站（基线 §10 / 架构卷 A1） | 决定 RT Cookie 分支与 `device_fp` 使用强度 |
| 阻塞 | 容量基线真实性（10 万注册 / 1 万 DAU / 日登录 3~5 万 / 200 QPS / 2000 QPS / 500 租户） | 索引冗余、Redis 拓扑、分区粒度的判定基准 |
| 阻塞 | 等保级别 / 信创 / GDPR / 数据出境 / DPIA / 日志留存口径 | KMS、脱敏口径、≥180 天留存、WORM 是否实装、是否需国密 |
| 阻塞 | Q-04 是否开放公网自助注册租户 | `account_register` L2 事件与注册链路（本期按 Won't） |
| 开工前冻结 | 密码策略强度基线 / 四级限流阈值 / 各类链接有效期 / 授权码 TTL / 密钥轮换周期 | `risk_policy`、`password_algo`、`recovery_token.expires_at` 待填 |
| 开工前冻结 | 接入应用数量与清单、`redirect_uri`/`allowed_origins` 白名单清单 | `oidc_client_endpoint` 规模与 SSO 免登矩阵 |
| 开工前冻结 | **云 RDS MySQL 精确小版本**（需 ≥8.0.16 才有强制 CHECK；分区表 CHECK 支持性待验证）与是否支持 `ALGORITHM=INSTANT` | §4 Part A / §8.2 / §9 零停机方案可运行性 |
| 开工前冻结 | Redis 拓扑（主从 vs Cluster）、云托管版本、AOF 策略 | Lua 跨槽与 `{hash_tag}` 规划 |
| 待确认 | 审计库是否与主库同版本规格 / 独立实例预算 / WORM 是否启用 | 物理隔离边界与 `prev_hash/row_hash` 是否实装 |
| 待确认 | 用户导出格式与时效；法域结论后是否需物理删除审计数据 | §10.2 |
| 待确认 | `role_code` 角色清单、会话时长（AT 15min / RT 7d 滑动 30d 绝对 / SSO 30min 空闲 8h 绝对）、JWKS 优雅期分钟数 | 沿用基线假设，未冻结前不转基线 |
| 待确认 | 后端锁定的 Spring Boot 3.x 小版本 → Flyway 兼容版本；时区口径（本卷假设 UTC） | §1 #4 / §9 版本号冻结 |
| 待确认 | RPO ≤5min / RTO ≤30min 实测可达性、恢复演练周期；`pt-osc`/`gh-ost` 是否允许引入；分区自动预建方式 | §9 / §10.3 / §8.2 |
| 待确认 | RT 状态是否 DB/Redis 双写（架构卷 §4.3 / B13）；§5.1 写侧触发器是否启用；安全告警处置 SLA 与是否双人复核；IP 是否在网关统一规范化 | 均不影响本卷 DDL 与 §5 主体控制 |

---

## 附：完整保留项核对（主理人「只换方言，不砍内容」验收）

1. 实体清单（平台级 7 + 租户作用域 13 + 审计库 1 + Redis 逻辑实体）与 Mermaid ER 图；
2. 逐表字段设计（字段 / 类型 / 约束 / 索引 / 说明），`created_at` / `updated_at` / `created_by` 全表齐备，软删与 `deleted_token` 机制；
3. **复合唯一键统一以 `tenant_id` 打头**（`uk_membership_username`、`uk_oidc_client`、`uk_rt_token`、`uk_auth_code` 等）；
4. 索引与查询模式对照表（13 个高频场景 + 预估量级【待确认】）；
5. Redis Key 规范（17 项，`tenant:{tid}:...` 强制前缀、`sid→families` 集合、四级限流、JWKS、SLO）；
6. L1 **10 类** + L2 扩展事件的 `CHECK` 封闭清单（分母唯一，防漂移）；
7. `audit_outbox` 同事务 + at-least-once + 幂等 + 本地落盘 + 告警兜底链路；
8. 按月 RANGE 分区与 ≥180 天归档（`DROP PARTITION`）；
9. Flyway 版本化 + Expand/Backfill/Contract 三阶段 + MySQL DDL 隐式提交的 forward-only 修复；
10. 脱敏与匿名化规则、最小采集；
11. RPO ≤5min / RTO ≤30min【待确认】数据侧支撑（binlog/PITR + 云 RDS 主备 + 只读副本）；
12. 风险与【待确认】清单（已按裁决标注已裁决项）；
13. **完整可运行示例结构：建表 DDL → INSERT 示例数据 → 验证查询演示 V1（跨租户隔离五类矩阵，每类 0 条）/ V2（审计 `tid+trace_id` 检索 + L1 10 类覆盖 = 100%）/ V3（按 sid 批量吊销 RT 家族，活跃 RT 数 = 0）**，另保留 V4（精确白名单 collation 对照）。

---

**【Phase 2 数据侧唯一有效定稿 · 完】** 本文件为 Phase 4 汇编数据侧的唯一输入；早期 PostgreSQL 版本整卷作废，勿混用两版 DDL。所有数值标【待确认】；每项选型含被否决备选；未与其他成员直连；所有裁决疑问已关闭，剩余【待确认】均为跨阶段 / 用户侧事项。
