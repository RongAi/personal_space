# ADR-0001 · 技术选型冻结

- 状态：**Accepted（已冻结，基线 §13.1 / 交付方案 §3 唯一口径）**
- 日期：2026-11-21
- 决策者：主理人裁决（来源：`phase1-baseline.md` §13 / `SSO-Delivery-Plan-FINAL.md` §3）

## 背景

面向公网外部客户的 SaaS「智能体应用」基础工程，三步走：① SSO 单点登录 ② 前后端分离页面 ③ 后端核心。公网 SaaS 属性推导出多租户隔离、公网攻防、审计留痕、隐私合规四项不可裁剪约束。本 ADR 固化全栈技术选型，作为工程初始化与后续实现的唯一基线；分卷只做职责内落地细化，不得另起炉灶重做选型。

## 决策（冻结选型）

| 领域 | 定稿选型 | 版本 |
|---|---|---|
| 前端 | Vue 3 + Vite + TypeScript + Pinia + Vue Router | Vite 4（兼容 Node 14 构建），生产建议 Node ≥18 |
| 后端运行时 | Java 17 + Spring Boot 3.x + Spring Security 6 | Boot 3.3.x |
| 认证协议实现 | Spring Authorization Server（SAS 1.3+）之上自建 OIDC Provider | 1.3.x |
| 安全框架 | Spring Security 6（Resource Server 本地验签 + Method Security） | 随 Boot |
| ORM / 租户注入 | MyBatis-Plus（`TenantLineInnerInterceptor`） | 3.5.x |
| 网关 | Spring Cloud Gateway 4.x + 云 WAF/CDN/Nginx Ingress | SCG 4.1.x |
| 数据库 | MySQL 8.0（云 RDS 主备 + 只读副本） | ≥8.0.16（CHECK 强制生效） |
| 缓存 | Redis 7（主从 / Cluster，云托管） | 7.x |
| Redis 客户端 | Lettuce（主）+ Redisson（仅分布式锁 / 令牌桶） | — |
| 对象存储 | S3 兼容（COS/OSS/S3），私有化 MinIO | — |
| 消息 / 搜索 | 本期不引入重型 MQ / 搜索引擎；领域事件 + 异步线程池 + Redis Pub/Sub；Outbox = MySQL 本地表 + 应用内定时投递器 | — |
| 迁移工具 | Flyway（`core` / `audit` 双路径） | 10.x |
| 部署 | Docker + Kubernetes（或云托管容器）+ 多可用区 | — |
| 可观测 | OTel + Prometheus + 结构化 JSON 日志 | — |
| API 文档 | OpenAPI 3.1 契约先行冻结（M0），Apifox 统一维护 | 3.1 |
| 测试 | JUnit 5 + Spring Boot Test + Testcontainers + MockMvc/RestAssured | — |

## 被否决备选及理由

| 领域 | 被否决 | 理由 |
|---|---|---|
| 后端 | Spring Boot 2.7 + 旧 Spring Security OAuth2 AS | 停止维护；与 Java 17 / 新安全模型不匹配 |
| 后端 | Node/NestJS、.NET | 双栈成本；与已冻结 Java 单栈冲突 |
| 认证 | Keycloak / 商业 IdP | 双用户体系、独立运维面 |
| 认证 | 从零自研 OIDC 全套 | 协议与攻击面审计成本极高 |
| 认证 | 仅 OAuth2 Client / Resource Server | 只能做 RP，无法签发令牌 |
| ORM | Spring Data JPA / Hibernate | 租户注入点分散、缓存难自证 |
| ORM | 裸 JdbcTemplate | 无集中拦截器，必漏 `tenant_id` |
| 网关 | Kong / APISIX 自建集群 | MVP 过重 |
| 网关 | 纯 Nginx 承担全部网关职责 | 能力不足 |
| 数据库 | PostgreSQL 15 + RLS | 基线已冻结 MySQL；RLS 非本期不可替代项；记为演进备选（触发：等保三级以上 / 合同要求内核层强制隔离 / 首次应用层隔离漏配越权） |
| 数据库 | MongoDB / 纯内存库 | 强关系模型与持久化灾备不满足 |
| 数据库 | 每租户独立库（全量） | 500 租户下连接 / 备份 / 升级 / 迁移成本线性爆炸 |
| 缓存 | Memcached / 仅本地 Caffeine | 无法跨实例共享黑名单 / 限流状态 |
| 消息 | Kafka / RabbitMQ / Elasticsearch 集群 | 本期吞吐需求不明，运维与分区治理成本过高；审计检索按 `tid+trace_id` 点查 B-tree 足够 |
| 部署 | 传统虚机裸部署 / 全量 FaaS | Java 冷启动、有状态 OAuth 不契合 |

## 后果

- 正面：单一技术栈降低运维与协作成本；SAS 之上自建 OIDC 既复用成熟协议实现又保留生产必需的 5 大自研扩展点；OpenAPI 契约先行让前后端并行（② 不依赖 ③ 完成）。
- 负面：SAS 默认行为不满足生产，需自研 5 个扩展点（见 `sso` 模块 `extension/`）；MySQL 无内核层行级隔离，靠 6 项等价强制控制 + CI 门禁 + 越权矩阵举证达成 US-09 结果（见 `docs/database/design-spec.md`）。

## 相关

- `phase1-baseline.md` §13.1
- `SSO-Delivery-Plan-FINAL.md` §3 技术选型
- `sso/src/main/java/com/personalspace/sso/extension/`（5 大扩展点桩）
