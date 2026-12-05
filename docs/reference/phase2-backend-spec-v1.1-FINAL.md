# Phase 2 · 后端工程实现规格（③ How）· **v1.1 定稿（FINAL）** · 程不宕

> **★ 定稿声明（Phase 4 汇编唯一后端侧输入）**：本文件 `phase2-backend-spec-v1.1-FINAL.md` 为**后端侧 v1.1 定稿**，已合并主理人「3 处硬冲突裁决 + 附带收敛小项」的全部定点修订。**v1.0（`phase2-backend-spec.md`）作废**；**中间稿 `phase2-backend-spec-v1.1.md` 亦作废**；**三者勿混用**，Phase 4 汇编、前端 Mock、契约测试一律以本 FINAL 文件为准。
> **版本沿革**：v1.1 依据主理人「开工前增量冻结」+ 基线 **§13 架构卷 v1.2 正式定稿增量** + `SSO-Architecture-v1.2-FINAL.md` 全文，对 v1.0 做结构性修订；本 FINAL 在其之上合并定点修订。凡与基线 §13 / 架构卷定稿冲突者，以定稿为准；本卷只做职责内落地细化，**不另起炉灶重做选型**。
> **定位**：Q-01 裁决中的 ③「后端代码 = 全后端工程实现规格（How）」；① SSO = 协议与行为级契约规格（What），二者靠 **M0 冻结的行为级契约**（端点 + 错误码 + Token 声明 + 状态转换 + SLO 广播格式 + 时序）衔接，不构成重复实现。Q-02：本卷是**设计规格，不是实现上线**，不含实际编码交付。
> **数字纪律**：全文所有数值（容量、性能、可用性、时长、阈值、次数、TTL、参数、轮换周期）均为**假设前提**，沿用基线 §3 / §6、架构卷 §4.8/§8.1 或本层工程假设，一律【待确认】，冻结后才转承诺；§14 集中列出假设前提与不成立时处置。**工期/人力/人日一律引用架构卷 §9（M0~M5、W1~W11），本卷不另编工期**。
> **边界纪律**：不写建表 DDL / 索引 / 分区物理方案（data-engineer 定稿，本文仅给逻辑字段与状态机）；不写前端页面 / 组件 / CSP 具体值 / Token 浏览器存储实现（frontend-engineer 定稿）；不写容器编排 / 部署脚本 / 网络策略具体配置（DevOps 定稿，本文仅给配置骨架与依赖声明）。**禁止与其他成员直连**，疑问与冲突一律回传主理人裁决。
> **v1.1 相对 v1.0 的 12 处结构性修订**：① 选型表改为「复核 + 落地论证 + 被否决备选」，冻结 SAS 1.3+ / SCG 4.x / MySQL 8 / Redis 7 / 无重型 MQ；② 架构由微服务拓扑改为**模块化单体 + 认证中心独立部署**；③ 删除自造 `/admin/*` 路径，全表改用**正式端点契约**；④ 统一错误体改为 `{code, message, trace_id, details?}`；⑤ **跨租户返回 404 而非 403**；⑥ 新增 **SAS 之上 5 个自研扩展点**专节（含 KMS 持久化 JWK / M1 重启演练）；⑦ 新增 **`sid → RT 家族集合` 二级索引**与按 sid 批量吊销；⑧ 补 id_token 5min、AT 不放角色、`sub` 不透明化；⑨ 异步方案改为**领域事件 + 异步线程池 + Redis Pub/Sub + Outbox 持久化兜底**；⑩ 多租户改 `tenant_id` / `tenant:{tid}:` 前缀 / 三重一致性 / 切换即重新授权 / CI 静态扫描；⑪ 登录改为**认证中心托管登录页**，SPA 不自建凭据表单；⑫ B2 口径按基线 §13.7（S-2/S-3 仍按原值判定、不标待重新定义），并登记契约缺口回传裁决（本 FINAL 已按裁决采纳补齐，见 §4.2 / §4.6 / §4.7）。
>
> **FINAL 相对中间稿 v1.1 的定点修订合并清单（主理人裁决，全部已落地）**：
>
> | # | 裁决项 | 本 FINAL 落点 |
> |---|---|---|
> | 1 | **端点路径系统性对齐 §13.3 正式契约** | §4 全表逐项核对；`GET /userinfo`、`GET /api/v1/auth/session`、`POST /api/v1/accounts/password/*`、`POST /api/v1/tenants/{tid}/switch`、`GET/POST /api/v1/clients`、`GET /api/v1/tenants/{tid}/audit-events`、`POST /api/v1/admin/keys/rotate` 等**一律正式路径**；**卷内不残留任何简写/自造路径**；`POST /auth/login` 保留并显式标注为「认证中心托管登录页表单提交端点」；**附录 A** 给出完整端点替换清单（旧→新） |
> | 2 | **RabbitMQ 从主选移除、改列演进触发项** | §1 #10、§2.1、§2.2 图、§12.1/§12.2：本期投递通道 = **Outbox 表 + 定时投递器 / 领域事件 + 异步线程池 / Redis Pub/Sub / Redis `slo:retry` LIST·STREAM**；**演进触发条件显式登记**；重试/退避/死信/告警设计**全部保留** |
> | 3 | **服务形态措辞统一「模块化单体 + 认证中心独立部署」** | §2.1/§2.2/§2.3/§3.1：禁用微服务化措辞；§2.2 图标题改为「模块依赖图（代码边界，非物理服务拓扑）」；§2.3 单向依赖禁令**全部保留**；补「物理部署单元数量由 DevOps 与架构定稿，代码模块隔离不因合部署而合并包」 |
> | 4 | 版本冻结措辞 | Java 17 + Boot 3.x + Security 6 + **SAS 1.3+ / SCG 4.x / MySQL 8.0 / Redis 7** 冻结；具体小版本【待确认】+ 兼容矩阵（Flyway / MyBatis-Plus / SCG 4.x）核对后冻结，登记 §14.2 |
> | 5 | Redis 故障 fail-open 与高危操作阻断并存 | §6.5 / **§11.5**：登录链路 fail-open + 告警 + 本地落盘补偿；高危管理操作（key_rotate / member_role_change / token_revoke / 策略变更）**同步确认审计落库、失败阻断该操作本身**；两者**分别写进验收用例** |
> | 6 | Q-03 / Q-18 / introspect | Q-03 按「**全局账号 + 一人多租户**」推进【待确认·开工前冻结】，只保留 `sub`/`switch` 逻辑依赖；Q-18 B1 主选、B2 配置开关不写死、结论前免登指标「待冻结」；introspect「默认不启用、仅 INTERNAL + mTLS」论证写入**附录 B「决策与权衡」** |
> | 7 | 数据库口径清零 | 全卷统一 **MySQL 8.0**；§1 #4/#6 清除一切异构数据库特有语法/能力字样与残留，被否决备选改写为 MySQL 8.0 语境 |
> | 8 | 契约补充端点补齐 | §4.0 标注「契约补充」；账户类并入 **§4.2**、管理类补齐 US-14/27/30/36/03/13 所需补充端点并统一 `/api/v1/` 前缀于 **§4.6**、INTERNAL 运维端点于 **§4.7**；§4.5 三个 JSON 示例路径同步；**B1 `Set-Cookie` 精确形态**按裁决落定 |

---

## 1. 后端选型**复核表**（冻结结论 / 复核意见 / 后端落地论证 / 被否决备选）

> 本节**不重新选型**。左两列来自基线 §13.1 / 架构卷 §2.1 定稿；后两列是我作为后端成员补充的**工程落地论证**与**被否决备选复核**。凡定稿已否决的方案，本卷不再翻案。

| # | 领域 | **定稿冻结结论** | 我的复核意见 | 后端落地论证（How） | 被否决备选及理由（复核） |
|---|---|---|---|---|---|
| 1 | 运行时 / 框架 | **Java 17 + Spring Boot 3.x + Spring Security 6**（定稿冻结）；具体小版本以发布时最新稳定版为准【待确认】 | 一致，冻结措辞收敛为「Boot 3.x」；**具体小版本【待确认】，须与 Spring Cloud Gateway 4.x、Flyway（数据侧迁移）、MyBatis-Plus 做兼容矩阵核对后冻结**（登记 §14.2） | parent `dependencyManagement` 锁 Boot/Security/SAS/MyBatis-Plus/Flyway/OTel 版本；Jakarta EE 9+ 命名空间；启动自检 fail-fast（§3.3） | ① **Boot 2.7 + 旧 Spring Security OAuth2 AS**：旧 AS 模块停维护、安全更新风险（定稿否决，复核认同）。② **Node/NestJS、.NET**：与既定 Java 栈不一致，双栈运维成本。③ **Boot 3.3+/Java 21**：JDK 已拍板 17，升级属需求变更；虚拟线程收益有限，列演进不采纳 |
| 2 | **认证协议实现** | **Spring Authorization Server（SAS 1.3+）之上自建 OIDC Provider**（定稿冻结） | 一致，冻结为 **SAS 1.3+**；具体稳定小版本【待确认】随 #1 兼容矩阵一并核对冻结 | 以 SAS 为协议基座，5 个自研扩展点见 **§2.4**；扩展层走 `domain.port` 接口隔离，不侵入 SAS 内部类，降低升级耦合 | ① **Keycloak / 商业 IdP**：引入第二套用户体系与独立运维面，与「自建账号中心」冲突（定稿否决）。② **从零自研 OIDC 全套**：PKCE / redirect_uri / iss-aud / logout_token / Mix-Up 攻击面审计成本极高（定稿否决）。③ **仅 OAuth2 Client / Resource Server**：只能做 RP，无法签发（**v1.0 漏列，本次补齐**）。④ Nimbus JOSE 直接拼装：只是 JOSE 库，等价自研 |
| 3 | 安全框架 | Spring Security 6（随 Boot 3.x） | 一致 | Resource Server 本地验签（`NimbusJwtDecoder` + **JWKS 缓存**）+ Method Security（`@PreAuthorize`）；认证中心侧 SAS 与 Security 6 同源 | ① Apache Shiro：无原生 OIDC / JWT RS 支持，需自建过滤器链。② 自写 Servlet Filter 全套：重复会话固定防护/CSRF/异常翻译，易漏 |
| 4 | ORM / 租户注入 | 架构卷 §5.2 指定「ORM 拦截器 / Hibernate Filter / **MyBatis 拦截器**自动注入 `WHERE tenant_id = :current`」，**未强制 ORM 产品** | **主选 MyBatis-Plus**（`TenantLineInnerInterceptor`），与 MySQL 8.0 兼容，且租户条件集中注入点唯一 | 拦截器全局生效，`TenantContext` 为空直接抛异常（fail-closed）；审计/分页/导出动态 SQL 可控；**CI 静态扫描检查漏加 tid**（§3.3、§9） | ① **Spring Data JPA / Hibernate**：需 Filter + `@Where` + discriminator 组合，注入点分散；懒加载/一二级缓存/N+1 使「任何访问强制带 tid」难自证；本期不做每租户独立库/独立表组（架构卷 §10.1 否决：连接/备份/升级成本随租户数线性爆炸），物理隔离不可用 → 否决（作为架构卷允许的 Hibernate Filter 备选保留，但不主选）。② **裸 JdbcTemplate / 裸 SQL**：无集中拦截器，必漏，且与「禁止裸 SQL 绕过」冲突 → 否决 |
| 5 | 网关 | **Spring Cloud Gateway 4.x** + 云 WAF/CDN/Nginx Ingress（边缘） | 一致，v1.0 补 4.x 版本与边缘分层 | SCG 全局过滤器统一：jti 黑名单消费、JWT 本地验签卸载、**CORS 由网关统一处理**（后端不下放）、四级限流入口、`trace_id` 注入、租户上下文透传；WAF/CDN/Ingress 承担 TLS 终止与边界防护 | ① **Kong / APISIX 自建集群**：本期无异构治理需求，额外中间件与运维面，MVP 过重（定稿否决）。② **纯 Nginx/OpenResty 承担全部网关职责**：缺细粒度 JWT 声明校验与租户上下文透传（定稿否决）。③ 云托管 API 网关：黑名单/审计/租户上下文需插件，多环境一致性差（US-33） |
| 6 | 数据库 | **MySQL 8.0**（云 RDS 主备 + 只读副本） | 一致，v1.0 未列 DB 选型，本次补 | 用户/租户/成员/凭据摘要/客户端注册/RT 家族持久化/Outbox 表同库；`(tenant_id, ...)` 联合索引方向【物理 DDL 由 data-engineer 定稿】；本地事务边界在 application 层；DB 版本迁移走 Flyway（与 #1 兼容矩阵一并冻结） | ① **MongoDB / 文档库**：强关系模型 + 跨行事务 + 租户一致性约束，文档模型不契合。② **纯内存/嵌入式库**：不满足持久化与灾备。③ **异构关系库 / 依赖其特有行级安全或半结构化列能力的方案**：与定稿 MySQL 8.0 + data-engineer 物理模型不一致，本期不引入（定稿冻结，演进亦需重新裁决） |
| 7 | 缓存 | **Redis 7**（主从/Cluster，云托管） | 一致，v1.0 补版本 | 承载 SSO 会话、RT 家族哈希、**sid→家族集合二级索引**、jti 黑名单、四级限流计数、验证码、JWKS 缓存、SLO 广播状态、幂等键；key 前缀 `tenant:{tid}:`（§9） | ① **Memcached**：数据结构单一、无持久化，撑不起 Token 状态/限流/分布式锁。② **仅本地 Caffeine**：无法跨实例共享会话，认证中心无法水平扩展（仅允许作 **JWKS 公钥缓存**，不作黑名单/限流判定源） |
| 8 | Redis 客户端 | 架构卷未指定（我 v1.0 选型保留） | **Lettuce（Spring Data Redis 默认）为主 + Redisson 仅用于分布式锁/令牌桶** | Lettuce 基于 Netty、线程安全、与 Boot 3 / WebFlux 网关匹配；Redisson 可重入锁 + 看门狗用于「并发刷新只成功一次」「密钥轮换全局互斥」 | ① **Jedis**：阻塞式、池化、与 Reactive 网关不匹配。② 纯本地缓存存黑名单：多实例不共享，违背 R-03 与 RPO/RTO |
| 9 | 对象存储 | **S3 兼容（COS/OSS/S3），私有化用 MinIO** | 一致，v1.0 未列，本次补 | 本期用途有限：头像、**审计导出文件 / 归档**（导出任务产物落对象存储，DB 只存任务与引用）；服务端加密 + 生命周期 + 按 `tenant:{tid}/` 前缀隔离 | ① **本地磁盘 / NFS**：不可水平扩展、无生命周期与加密审计，公网 SaaS 不合规（定稿否决）。② 把导出文件直接落业务库大字段：拖垮 DB、备份膨胀 |
| 10 | **消息 / 搜索** | **本期不引入重型 MQ 与搜索引擎**；领域事件 + 异步线程池，跨实例广播用 **Redis Pub/Sub** | **重大修订**：v1.0 的「Outbox + RabbitMQ + 独立 worker + 死信队列」改为定稿口径；**RabbitMQ 由主选移除，改列演进触发项** | 见 **§12**：**本期投递通道 = Outbox 表 + 定时投递器 / Spring 领域事件（`@TransactionalEventListener`）+ 有界异步线程池 / Redis Pub/Sub（SLO 广播重试、JWKS 刷新广播、审计补偿）/ Redis `slo:retry` LIST 或 STREAM 承载 SLO 重试队列**（与数据侧定稿一致）；**可靠性由 MySQL 8.0 的 Outbox 持久化表 + 补偿扫描兜底**（Pub/Sub 不持久化、线程池重启丢任务，单靠二者会「静默丢弃」，必须通过 Outbox 满足基线硬约束）。**重试 / 退避 / 死信状态位 / 告警设计全部保留**（演进时可直接复用）。审计检索走 MySQL 8.0 索引，本期不建检索引擎 | ① **Kafka 集群**：MVP 吞吐需求不明确、分区治理与运维成本过高（定稿否决）。② **RabbitMQ / RocketMQ 集群**：**本期不引入，明确列为演进触发项**——触发条件：审计事件量或 SLO 广播量增长到「定时投递 / Redis Pub/Sub」无法承载，或需延迟队列 / 死信精细化治理时，经主理人裁决后引入（架构卷 §10.3）。③ **Elasticsearch / OpenSearch 集群**：本期无全文检索需求，独立集群成本过高（定稿否决），演进备选。④ **仅 `@Async` 内存线程池无持久化**：实例重启丢任务，违背「审计写入失败不得静默丢弃」与 RPO ≤5min【待确认】→ 否决 |
| 11 | 部署 | Docker + Kubernetes（或云托管容器）+ 多可用区；ConfigMap/Secret + 云 KMS；CI/CD 灰度 | 一致 | 本文只给**配置骨架**（§3.4）与配置治理原则（§3.3），容器编排 / 网络策略 / Ingress 具体配置由 DevOps 定稿，不越界 | ① 传统虚机裸部署：扩缩容、密钥轮换、灰度与自愈弱。② 全量 FaaS/Serverless：Java 冷启动、SSO 有状态会话与 OAuth 交互不契合 |
| 12 | 可观测 | OTel + Prometheus + 结构化 JSON 日志平台（架构卷 §1.2 / §8.2） | 一致 | **Micrometer（指标）+ OpenTelemetry SDK/Collector（链路）+ SLF4J/Logback JSON**；Actuator `liveness/readiness/prometheus`；`trace_id` 贯穿网关→认证中心→业务→审计（§12.3） | ① 仅自写日志 + Prometheus 直埋：无统一 trace 传播，`tid + trace_id` 检索无法自证。② SkyWalking/Zipkin 私有协议：厂商绑定，OTel 为 CNCF 标准。③ 商业 APM 全托管：成本与数据出境口径【待确认】未定 |
| 13 | API 文档 | OpenAPI 3.1 契约先行冻结（架构卷 §6 / §9.4 M0） | 一致 | springdoc-openapi 生成，M0 冻结**行为级契约**（端点 + 错误码 + Token 声明 + 状态转换 + SLO 广播格式 + 时序）进 Git；供 ② 前端 Mock 与 ③ 契约测试共用 | ① Swagger 2.0 / springfox：停维护、不兼容 Boot 3。② 手写 Word/Markdown 路径清单：无法表达状态转换与错误码语义、无法自动化校验与 Mock（Q-01 选项 B 被否决的正是纯路径清单） |
| 14 | 测试 | 架构卷 §7 / §8.2 / §9.4 隐含 | 保留并补 CI 门禁 | JUnit 5 + Spring Boot Test + **Testcontainers（真实 MySQL 8 / Redis 7）** + MockMvc/RestAssured 契约测试 + Given/When/Then 转安全自动化用例集 + SCA/SAST + **CI 静态扫描检查漏加 tid** + **重启演练（M1 密钥持久化硬门槛，§8）** | ① 纯 Mock 单测：覆盖不了 Lua CAS / 并发刷新 / 多实例一致性。② 开发期全量端到端压测前置：属 Phase 3。③ 无 SCA：安全依赖不扫漏洞不可接受 |

> 复核结论：**定稿 10 项全部承接，无翻案**；补 4 项架构卷未指定但后端必须的落地件（ORM 产品、Redis 客户端、可观测组件、测试门禁），并给被否决备选。v1.0 中与定稿冲突的 **RabbitMQ 主选 / 微服务拓扑 / `/admin/*` 自造路径 / 跨租户 403**，已在对应章节按定稿改写（RabbitMQ 改演进触发项、模块化单体、正式端点、跨租户 404）。**`introspect` 按主理人裁决保留为「正式端点、默认关闭、仅 INTERNAL + mTLS」**（论证见附录 B D-1）。

---

## 2. 服务与模块划分（**模块化单体 + 认证中心独立部署，本期不做微服务拆分**）

### 2.1 单元清单（**物理部署单元 / 模块化单体内强边界模块**；代码边界，非物理服务拓扑）

> **形态口径（主理人裁决）**：本期只有 **2 个独立部署单元**（网关层 + 认证中心），其余全部是**同一应用单体内、以包隔离 + 内部接口契约约束的强边界模块**。下表「形态」列只描述**代码边界与职责**；**物理部署单元数量由 DevOps 与架构定稿，代码模块隔离不因合部署而合并包**——即合部署不等于合并 jar 模块、不等于允许跨模块直接访问内部实现。

| 单元 | 形态（**定稿口径**） | 职责 | 依赖（单向） | 技术栈 |
|---|---|---|---|---|
| **API Gateway**（`sso-api-gateway`） | **独立部署单元 · 网关层**（基础设施层，可水平扩展、无状态） | 路由、**CORS 统一处理**、限流、JWT 本地验签卸载、jti 黑名单消费、`trace_id` 注入、租户上下文透传（**不接受客户端租户头覆盖**） | → 认证中心、→ 应用单体；共享 Redis 7 | Spring Cloud Gateway **4.x** / WebFlux / Security Resource Server |
| **认证中心 auth-center**（`sso-auth-server`） | **独立部署单元 A · 认证中心**（物理独立、唯一持签名私钥、独立安全域/审计域、登录峰值独立伸缩、故障隔离） | OIDC Provider（授权/令牌/JWKS/内省/吊销/UserInfo）、**托管登录页**、SSO 会话、风控、RT 轮换与吊销、SLO 广播、密钥轮换、审计旁路 | → 用户与租户中心（**内部接口**）、MySQL 8.0、Redis 7、KMS/Vault、独立审计库 | Spring Boot 3.x + Security 6 + **SAS 1.3+** + 5 个自研扩展点（§2.4） |
| **用户与租户中心**（`sso-user-tenant`） | **应用单体内强边界模块**（独立包 + 内部接口契约，代码模块隔离是硬约束） | 用户、租户、成员关系、角色权限（RBAC）、凭据校验、租户配置与套餐、客户端注册（按租户维度） | → MySQL 8.0 / Redis 7；**禁止依赖认证中心** | Spring Boot 3（模块化单体内 jar 模块） |
| **业务后端骨架**（`sso-biz-backend`） | **应用单体内强边界模块 / 本期占位**（资源服务器） | `/api/v1/me`、`* /api/v1/{resource}` 资源服务器；消费 JWT 身份上下文；冻结 OpenAPI 契约 | → 网关校验后的身份上下文 + 用户与租户中心（权限查询）；**禁止反向依赖认证中心内部实现** | Spring Boot 3 Resource Server |
| **审计写入模块**（`sso-audit-service`） | **应用单体内强边界模块 + `audit-client` SDK**（各单元以 infrastructure 依赖引入） | L1 10 类 + L2 事件写入**独立审计库**（append-only）、检索/导出（US-12/US-30）、**写入失败兜底**（本地落盘 + Outbox + 告警 + 幂等重放 + 覆盖率校验） | → 独立审计库（与业务库权限分离）、Outbox 表 | Spring Boot 3 + MySQL 8.0 |
| **异步任务模块**（`sso-notification-worker`） | **应用单体内强边界模块**（无对外 API） | 消费领域事件：找回/邀请邮件、SLO Back-Channel 广播重试、审计补偿回放、JWKS 强制刷新广播 | 邮件通道（外部）、各 RP 广播端点（外部）、Outbox 表、Redis Pub/Sub、`slo:retry` 重试队列 | Spring 领域事件 + 有界线程池 + Resilience4j |
| **AI 网关边界**（`sso-ai-gateway (stub)`） | **后续迭代独立部署单元，本期空模块占位**（虚线占位，本期不部署、零实装、零实现、零依赖） | 占位端点 `/api/v1/ai/invoke`、`/api/v1/ai/quota` 仅登记契约；**本期零模型调用、零编排、零 SDK 依赖**；不得直连用户库 | 只消费 Token 校验/内省与配额服务；**零依赖**于本期其他单元，反向也禁止 | 空模块 + 契约占位（§13） |
| Vue3 SPA | 独立静态部署（CDN） | OIDC 授权发起、state/nonce/PKCE、AT 内存、静默刷新、登出；**不自建凭据表单** | → 网关 / 认证中心 | frontend-engineer 定稿 |
| sso-common / sso-infrastructure | **共享 jar 模块**（非部署单元） | 统一响应/错误码/异常、TraceContext、幂等抽象、脱敏、`audit-client` 接口、Redis/Lua 封装、JWKS 解码、租户拦截器、Outbox、限流、凭据加解密 | 被各单元单向依赖，**禁止反向依赖** | 纯 Java / Spring 基础设施 |

> **形态判定（架构卷 §1.5 / §3.1，主理人裁决）**：本期**不做微服务拆分**，采用**模块化单体 + 认证中心独立部署**。
>
> | 物理部署类别 | 定稿清单 |
> |---|---|
> | **独立部署** | `sso-api-gateway`（网关层）+ `sso-auth-server`（认证中心，唯一持签名私钥、独立安全/审计域） |
> | **应用单体（模块化单体内强边界模块）** | `sso-user-tenant`、`sso-biz-backend`、`sso-audit-service`（审计写入模块）、`sso-notification-worker`（异步任务模块） |
> | **独立存储** | 独立审计库 + 共享 Redis 7 |
> | **空模块占位** | `sso-ai-gateway (stub)`，零实现零依赖（保留 ✓） |
>
> **物理部署单元数量由 DevOps 与架构定稿，代码模块隔离不因合部署而合并包**；用户与租户中心、业务后端、审计写入、异步任务为**同一部署单元内的强边界模块**（包隔离 + 内部接口契约），避免分布式事务与服务治理成本。v1.0 的「7 个独立服务 + 独立 worker + stub」微服务拓扑**作废**；本卷不再使用「独立用户中心服务 / 独立审计服务」等微服务化措辞。

### 2.2 模块依赖图（Mermaid，**代码边界，非物理服务拓扑**）

```mermaid
flowchart TB
    Browser["浏览器 / Vue3 SPA（CDN 静态）"]
    Edge["云 CDN / WAF / Nginx Ingress<br/>TLS 终止 · DDoS · 机器人防护【DevOps】"]
    GW["API Gateway（独立组件 · SCG 4.x）<br/>CORS 统一 / 限流 / JWT 本地验签卸载<br/>jti 黑名单消费 / trace_id 注入 / 租户上下文透传"]

    subgraph AUTHUNIT["认证中心 auth-center（唯一独立部署服务 · 独立安全域）"]
        OIDC["OIDC Provider（SAS 1.3+）<br/>+ 5 个自研扩展点（§2.4）"]
        LOGIN["托管登录页 / SSO 会话 / 风控"]
        KEYS["JWKS / 密钥轮换（KMS 托管）"]
        REVOKE["RT 轮换 / 重放检测 / sid→家族索引 / SLO 广播"]
    end

    subgraph APPUNIT["应用单体（模块化单体 · 同一部署单元）"]
        UT["用户与租户中心<br/>user/tenant/membership/RBAC/凭据/客户端注册"]
        BIZ["业务后端骨架<br/>资源服务器 /api/v1/*（本期占位）"]
        AUDIT["审计模块<br/>L1+L2 / 独立审计库写入 / 补偿"]
        ASYNC["通知与异步任务模块<br/>领域事件 + 有界线程池 + Outbox 补偿"]
        AISTUB["AI 网关边界（占位）<br/>本期零实装 / 零模型调用 / 零依赖"]
    end

    MYSQL[("MySQL 8.0<br/>业务库 tenant_id 行级隔离 / Outbox 表")]
    REDIS[("Redis 7<br/>SSO会话/RT家族/sid索引/jti黑名单/限流/Pub-Sub")]
    AUDITDB[("独立审计库<br/>append-only · 按 tid 标记 · ≥180d【待确认】")]
    OSS[("对象存储 S3 兼容<br/>头像/导出/归档")]
    KMS[("KMS / Vault<br/>签名私钥（禁止入库/入代码库）")]
    MAIL["邮件通道（外部 · 本期假设邮箱【待确认】）"]
    RP["已登记 RP 的 Back-Channel 端点（外部）"]
    OBS["OTel + Prometheus + JSON 日志平台"]

    Browser --> Edge --> GW
    GW -->|OIDC 协议端点| OIDC
    GW -->|业务 API + Bearer AT| BIZ
    OIDC --> LOGIN
    OIDC --> KEYS
    OIDC --> REVOKE
    OIDC -->|"内部接口（跨部署单元，通信方式【待确认】）"| UT
    BIZ -->|"身份上下文 / 权限实时查询（tid+sub）"| UT
    KEYS --> KMS
    OIDC --> MYSQL
    OIDC --> REDIS
    UT --> MYSQL
    UT --> REDIS
    BIZ -.->|audit-client（SDK 旁路）| AUDIT
    UT -.->|audit-client（SDK 旁路）| AUDIT
    OIDC -.->|audit-client（SDK 旁路）| AUDIT
    GW -.->|audit-client（SDK 旁路）| AUDIT
    AUDIT --> AUDITDB
    AUDIT -->|写入失败 → Outbox 补偿| MYSQL
    ASYNC --> MAIL
    ASYNC -->|Back-Channel 广播 + 重试| RP
    ASYNC -->|Pub/Sub 跨实例广播 / JWKS 强制刷新 / 黑名单补偿| REDIS
    APPUNIT -->|领域事件| ASYNC
    UT --> OSS
    GW -.-> OBS
    OIDC -.-> OBS
    BIZ -.-> OBS
    AUDIT -.-> OBS
    AISTUB -.->|"虚线：后续迭代独立部署单元，本期无连线、无调用"| GW

    classDef stub fill:#eee,stroke:#999,stroke-dasharray: 5 5,color:#777
    class AISTUB stub
```

> **图注**：本图为**代码模块依赖图（代码边界，非物理服务拓扑）**，不表示微服务拆分；`AUTHUNIT`/`APPUNIT` 内的方框是**同一 JVM 内强边界包或独立部署单元**，不是各自独立的服务进程。本期无独立 MQ 节点——跨实例投递信号走 `REDIS` 的 Pub/Sub 与 `slo:retry` 重试队列，可靠投递走 `MYSQL` 的 Outbox 表 + 定时投递器（§12.1）。**物理部署单元数量由 DevOps 与架构定稿**。

### 2.3 依赖关系说明与**依赖方向禁令**（架构卷 §3.3 逐条落地）

| # | 禁令 / 规则 | 后端落地 |
|---|---|---|
| 1 | 上层依赖下层，禁止反向与循环依赖 | `controller/endpoint → application → domain ← infrastructure`；`domain` 定义 `port` 接口，infrastructure 实现，不 import Spring/Redis/SAS 具体类 |
| 2 | **禁止业务后端反向依赖认证中心内部实现** | 业务后端只消费「网关校验后的身份上下文（`tid`/`sub`/`scope`）+ 用户与租户中心实时权限」；**不 import** `sso-auth-server` 任何包；不查认证中心的会话/RT 状态 |
| 3 | **禁止用户与租户中心依赖认证中心** | 用户与租户中心只暴露内部接口（凭据校验、租户元数据、权限查询）；不感知 OIDC / Token / 会话 |
| 4 | **禁止任何模块循环依赖** | 跨模块只允许两类耦合：① M0 冻结的契约 DTO（放 `sso-common`）；② `audit-client` 基础设施 SDK；Maven 模块依赖图为 DAG，CI 加循环依赖检测【待确认是否启用】 |
| 5 | **网关/资源服务器禁止信任客户端自定义租户头**（客户端头仅展示层提示） | 网关 `TenantHeaderGuard` 将客户端租户头**排除出 TenantContext 构造链**，仅可透传至展示层且不参与任何鉴权/查询；上下文唯一来源 = **签名 Token 的 `tid`**（§9） |
| 6 | **AI 网关不得直连用户库** | 本期占位模块零数据源依赖；未来只消费 Token 校验/内省与配额服务（§13） |
| 7 | **认证中心托管登录页** | 密码输入发生在**认证中心域**；SPA 不自建凭据表单直传密码。**`POST /auth/login` 保留**（主理人裁决），但必须显式标注为「**认证中心托管登录页的表单提交端点**：认证中心域、非 `/api/v1/` 业务 API、前端不直接调用、由浏览器导航提交」；属认证中心内部实现，不列入对外业务 API 契约，避免与业务契约混淆（§4.1、§5） |
| 8 | 故障隔离 | AT 由网关/资源服务器**本地验签（JWKS 缓存）**，认证中心故障期间存量 AT 仍可用（直至过期）；网关黑名单只查共享 Redis 7，不回连认证中心应用 |
| 9 | 审计单向旁路 | 所有单元经 `audit-client` 上报，审计模块**不回调**业务模块；补偿回放由异步任务模块完成 |
| 10 | 认证中心 ↔ 用户与租户中心的调用 | 定稿为「**内部接口**」。因二者分属不同部署单元，具体通信方式（内部 HTTP + mTLS / 共享领域 jar 各连同一库）为【待确认】，**已列入 §14 回传主理人裁决**；被否决：认证中心直连对方 DB 表绕过内部接口（造成双写与隔离绕过） |

### 2.4 **SAS 之上的 5 个关键自研扩展点**（定稿 §13.5 / 架构卷 §2.3，务必避免「开箱即用」误判）

| # | 扩展点 | SAS 默认行为与风险 | 后端落地（类 / 接口 / 存储） | 验收门禁 |
|---|---|---|---|---|
| **①** | **签名密钥持久化** | **SAS 默认启动时内存生成 JWK，重启即换密钥 → 全量 Token 失效**（风险：高·易踩坑） | 自定义 `JWKSource<SecurityContext>` / `JwtEncoder`：从 **KMS/Vault** 按 `jwk.kms-key-id` 加载**固定版本化密钥对**，替换默认 `ImmutableJWKSet` 内存生成；私钥不出 KMS、不入库、不入代码库；资源服务器只拉公钥；`kid` 与密钥版本绑定；常规/紧急轮换见 §8 | **M1 验收硬门槛，含重启演练**：认证中心滚动重启前后 `kid` 不变、存量 AT/id_token 仍可验签、`/.well-known/jwks.json` 公钥一致；演练失败不得进 M2（架构卷 R3 / §9.4） |
| **②** | **RT 轮换 + 重放检测 + `sid → RT 家族集合` 二级索引** | SAS 默认 RT **不轮换**；且无按会话批量吊销能力 | 自定义 `OAuth2AuthorizationService` + `OAuth2TokenGenerator<OAuth2RefreshToken>`：opaque RT（服务端仅存 `token_hash`）+ 家族状态机（§6.3）；Redis 7 键 `tenant:{tid}:rt:sid:{sid} → Set<family_id>` 二级索引；登出/改密/风控/租户停用**按 sid(+sub+tid) 批量吊销该会话下全部 RT 家族**（B1/B2 通用，§7） | 专项用例：并发刷新只成功一次、旧 RT 复用吊销整族、**一个 sid 派生多个 RP 家族时全部不可再换发新 AT**（架构卷 R5 / 附录 B-3） |
| **③** | **SLO Back-Channel `logout_token` 签发与广播重试** | SAS 原生以 **RP-Initiated Logout** 为主，不提供 Back-Channel 广播编排 | 自定义 `/connect/backchannel-logout` 契约 + `LogoutTokenGenerator`（用 ACTIVE kid 签名）+ 已登记 RP 广播表 + **Outbox 重试**（指数退避、最大次数、死信状态位、P1 告警）+ 每次尝试写 `slo_broadcast`(L2)；本期认证中心**主要作为发出方**（§7） | 广播失败重试与告警可查、RP 按 `jti` 去重幂等、`logout_token` 校验 iss/aud/exp/jti/sid |
| **④** | **Token 声明注入** | SAS 默认声明不含 `tid` / 租户层级 / scope 按套餐收敛 | `OAuth2TokenCustomizer<JwtEncodingContext>`：按 `OAuth2TokenType.ACCESS_TOKEN` 与 `ID_TOKEN` **分离定制**——AT 注入 `jti/tid/sid/scope/azp/client_id/tenant_tier`（**不放角色**）；id_token 注入 `tid/sid/nonce/auth_time/acr/amr`；scope 按 `tenant_tier` 裁剪收敛；值来自可信认证上下文，**绝不接受请求头** | 用例：AT 内无 roles 声明、角色变更后实时权限查询生效、跨租户 scope 不越权 |
| **⑤** | **多租户登录识别** | 无多租户概念，风险：高（隔离正确性） | 授权入口按**子域 / 托管登录页选租户 / 邀请码**识别 → 绑定 **SSO 会话（`sid`）与 Token.tid**；网关按 Host 做路由与品牌展示但**鉴权只认 Token.tid**；`oidc_client` 客户端注册按**租户维度**（`tenant_id` 归属）或平台级登记；单用户多租户由 membership 决定可切换列表 | 用例：伪造租户头 + 跨租户登录识别 + 一人多租户切换均不产生跨租户数据 |

> 这 5 点是「买下 SAS 协议正确性」之后**必须自研**的部分，也是本卷 How 的核心工作量；不写清楚会被误读为 SAS 开箱即用即可交付（架构卷 §2.3 明确警示）。

---

## 3. 工程结构（Maven 多模块 / 包结构 / 配置治理 / 配置骨架）

### 3.1 Maven 多模块（**模块化单体**形态，非微服务）

```
sso-platform (parent, packaging=pom)
├── pom.xml                          # dependencyManagement 锁 Boot 3.x / SAS 1.3+ / Security 6 /
│                                    #   SCG 4.x / MyBatis-Plus / Redis7 / OTel 版本
├── sso-common                       # 统一响应 R<T>、统一错误体、错误码枚举、SsoException、
│                                    #   TraceContext、幂等抽象、脱敏工具、TenantContext 定义、
│                                    #   audit-client 接口、M0 冻结的契约 DTO
├── sso-infrastructure               # Redis7/Lua 封装、MyBatis-Plus TenantLineInnerInterceptor、
│                                    #   JWKS 解码与缓存、Outbox 仓储、四级限流、凭据加解密、
│                                    #   领域事件发布、邮件/HTTP 客户端端口与 Resilience4j 封装
│
├── sso-auth-server                  # 【独立部署单元 A】认证中心（唯一持私钥，独立安全/审计域）
├── sso-app                          # 【独立部署单元 B】应用单体（模块化单体，聚合下列强边界模块）
│   ├── sso-user-tenant              #   强边界模块：用户/租户/成员/RBAC/凭据/客户端注册
│   ├── sso-biz-backend              #   强边界模块：资源服务器 /api/v1/*（本期占位）
│   ├── sso-audit-service            #   强边界模块：审计写入/检索/导出/补偿（独立审计库）
│   ├── sso-notification-worker      #   强边界模块：领域事件/线程池/Pub-Sub/slo:retry/Outbox 补偿
│   └── sso-ai-gateway-stub          #   占位包：零实现、零模型调用、零 SDK 依赖
├── sso-api-gateway                  # 【独立部署单元 · 网关层】SCG 4.x（边缘网关）
└── sso-ai-gateway (future)          # 【后续迭代独立部署单元】本期空模块占位，不进本期构建产物
```

> 模块坐标 = **代码边界（非物理服务拓扑）**；`sso-app` 内各模块为同一 JVM 内的**强边界包 + 内部接口契约**，不拆进程、不拆库、不引入服务发现。本期可部署 jar 共 3 个：`sso-auth-server`（认证中心）、`sso-app`（应用单体）、`sso-api-gateway`（网关层）；彼此只走内部接口 / 网关转发（通信方式【待确认】，§14）。**物理部署单元数量由 DevOps 与架构定稿，代码模块隔离不因合部署而合并包**；本期物理部署单元数量与副本数由 DevOps 定稿【待确认】。**保留 Maven 多模块与四层包结构不动**（主理人裁决：代码模块隔离是硬约束）。

### 3.2 单模块内四层包结构（以 `sso-auth-server` 为例）

```
com.example.sso.auth
├── endpoint / controller     # 只做协议适配与参数绑定：OIDC 端点、托管登录页、
│                             #   /connect/logout、/connect/backchannel-logout、内省
├── application (service)     # 用例编排（事务边界在这里）：AuthorizeUseCase、TokenIssueUseCase、
│                             #   RefreshRotateUseCase、SloOrchestrator、KeyRotateUseCase、
│                             #   TenantResolveUseCase、ClientRegistrationUseCase
├── domain                    # 领域模型与规则（无框架依赖）：SsoSession / RtFamily / RtNode /
│   ├── model                 #   SidFamilyIndex / SigningKey / AuthorizationCode / LogoutToken /
│   │                         #   TenantContext / RiskPolicy（含状态机）
│   └── port                  #   接口：RtFamilyRepository / SidIndexRepository / BlacklistWriter /
│                             #   SessionStore / KeyStore / BroadcastSender / AuditRecorder / MailSender
└── infrastructure            # 实现 domain.port：SAS 适配器（5 扩展点）、Redis 7 仓储（Lua 原子）、
                              #   MySQL 8 Mapper、JWKSource(KMS)、Outbox、audit-client 实现、
                              #   领域事件发布、Resilience4j 封装的外部 HTTP 客户端
```

**依赖方向**：`endpoint → application → domain ← infrastructure`；横切统一落点（避免散落）：`trace_id`（网关过滤器 + MDC）、租户注入（`sso-infrastructure` 拦截器）、错误码翻译（`@RestControllerAdvice`）、幂等（`IdempotencyInterceptor`）、限流（网关 + 应用层两级）、审计（`audit-client`）、**CORS（仅网关，后端不下放）**。

### 3.3 配置管理与多环境隔离（US-33）

| 原则 | 落地 |
|---|---|
| 配置分层 | `application.yml`（公共）→ `application-{dev,test,staging,prod}.yml`（环境差异）→ 环境变量 / K8s ConfigMap 覆盖 → **敏感值仅由 Secret + 云 KMS 注入**；优先级固定，禁止环境间互相引用配置文件 |
| **凭据不入库 / 不入库代码库** | DB 账号、Redis 凭据、SMTP 凭据、RP `client_secret`、**JWK 签名私钥**均不写业务库、不进 Git、不进镜像；私钥在 KMS/Vault 只存 `key_ref`；启动按引用取用（§2.4① / §8） |
| **各环境凭据互不通用** | 每环境独立生成 JWK 密钥对、DB/Redis 账号、SMTP 凭据、RP client_secret；**JWT `iss` 带环境标识**，签发与验签双向校验 `iss`，杜绝「测试环境 Token 打到生产」 |
| **配置变更可追溯（US-33）** | 非敏感配置进 Git + MR 评审；敏感项占位引用；变更记录 `who/when/what/old→new（脱敏）` 落 L2 `tenant_config_change`（不进 L1 分母）；运行时动态配置（限流阈值、风控策略）必须经管理端点 + R3 二次确认 + 留痕，禁止直接改库 |
| **精确白名单禁通配** | `issuer` / `redirect-uris` / `allowed-origins` / `post-logout-redirect-uris` / `scopes` 全部**精确字符串白名单**，禁止通配、禁止前缀宽松匹配、禁止 fragment；注册时校验，运行期拒绝非白名单值（架构卷 §4.8 / §7.2） |
| 启动自检 fail-fast | 必需配置齐全、`iss` 与环境匹配、KMS 可达且**加载到固定 kid**（不是内存生成）、至少一把 ACTIVE 公钥、审计库连通、Redis 7 连通、租户拦截器已装配；任一失败**拒绝启动** |
| **CI 门禁（新增）** | ① Secret 扫描；② 依赖 SCA/SAST；③ **静态扫描检查漏加 `tenant_id`**（架构卷 §5.2 / R4：任何裸 SQL / Mapper / 缓存 key 拼接漏 tid 即阻断合并）；④ 循环依赖检测【待确认是否启用】；⑤ **LLM SDK 依赖白名单**（阻断模型 SDK 混入本期构建【待确认是否启用】）；⑥ M1 重启演练脚本纳入流水线（§8） |

### 3.4 关键配置骨架（仅结构，不含实现代码；架构卷 §4.8 键名，全部【待确认】）

```yaml
sso:
  oidc:
    issuer: https://auth.{env}.example.com        # 带环境标识，禁通配
    clients:
      portal-spa:
        redirect-uris: [https://app.example.com/callback]        # 精确白名单
        allowed-origins: [https://app.example.com]               # 网关统一消费，禁 *
        post-logout-redirect-uris: [https://app.example.com/bye] # 精确白名单
        scopes: [openid, profile]                               # 按租户套餐收敛
  token:
    at-ttl: 15m
    id-token-ttl: 5m
    rt-idle: 7d
    rt-absolute: 30d
    rotation: true
    reuse-detection: true
    rt-cookie-name: RT             # B1 Set-Cookie: RT=<opaque>; ...; Path=/oauth2/token（裁决精确形态）
  session:
    sso-idle: 30m
    sso-absolute: 8h
    cookie-same-site: Lax          # B1；B2 分支由配置开关切换【待确认】
    cookie-prefix: __Host-         # 仅作用于认证中心域 SSO 会话 sid Cookie（Path=/）；RT Cookie 不带此前缀
  jwk:
    kms-key-id: ${JWK_KMS_KEY_REF}  # 私钥不出 KMS
    rotation-days: 90
    overlap-window: 15m            # ≤ AT 15min + 时钟偏移余量【待确认具体分钟数】
  ratelimit:
    account: { threshold: ... }    # 四级阈值全部【待确认】
    ip:      { threshold: ... }
    tenant:  { threshold: ... }
    global:  { threshold: ... }
  tenant:
    required-claim: tid
    strict-object-ownership: true
  audit:
    retention-days: 180           # ≥180d【待确认等保/合规口径】
    async: true
    sensitive-fields:
      mask: [password, token, code, code_verifier, phone, id_no]
```
> **CORS 仅由网关统一处理**：精确 origin 白名单、禁 `*`、`Allow-Credentials: true` 时回显具体 origin、仅放行必要方法与头（Authorization / Content-Type / X-Request-Id）、预检缓存；**后端不下放 CORS**。安全响应头（HSTS / CSP / `X-Content-Type-Options` / `Referrer-Policy: no-referrer` / `Permissions-Policy`）由网关统一注入，具体 CSP 值属前端成员【不越界】。

---

## 4. 完整 API 清单与契约（**一律采用架构卷 §6 正式端点路径**）

### 4.0 约定

- **统一错误体（定稿）**：`{ "code": "...", "message": "...", "trace_id": "...", "details?": { } }`。成功响应可带业务数据体；**错误响应严格只用这 4 个字段**（v1.0 的 `ts` / `data` 从错误体移除）。
- **OIDC 端点**遵循 RFC 6749 / OIDC `error` 规范：`invalid_request` / `invalid_client` / `invalid_grant` / `unauthorized_client` / `access_denied` / `unsupported_grant_type` / `invalid_scope` / `login_required` / `interaction_required`，附 `error_description`、`state` 原样回传；由适配器把内部 code **向内收敛**映射。
- **HTTP 语义（定稿）**：400 参数 / 401 未认证或 `invalid_token` / 403 越权（**仅同租户内角色或 scope 不足**）/ **404 资源不存在（跨租户访问一律 404，防资源存在性探测）** / 409 冲突 / 422 校验失败 / 429 限流或配额 / 5xx 服务异常。
- **禁止回显**：账号是否存在、堆栈、Token、密码、内部主机名；登录/找回/注册统一错误文案 + 恒定响应时序（防账号枚举）。
- **鉴权缩写**：`ANON` 匿名；`SSO` 认证中心域 SSO Cookie（`sid`）；`AT` Bearer AT（网关本地验签）；`AT+R2` 租户管理员（`path.tid == Token.tid`）；`AT+R3` 平台运营安全管理员（敏感操作二次确认）；`CLIENT` RP 客户端认证；`INTERNAL` 服务间（client_credentials + mTLS【待确认】，不暴露公网）。
- **幂等键**：`IK` = `Idempotency-Key`；`PUT` 方法天然幂等；`ONE` 一次性业务键（code / reset_token / jti / logout_token jti）；`STATE` 状态机幂等；`—` 只读。
- **限流归属**：四级 `账号 / IP / 租户 / 全局` 中实际命中级别（阈值全部【待确认】）。
- **`trace_id` 由网关注入并贯穿全链路与审计**；所有端点经网关统一 CORS / 限流 / trace_id。
- **★ 契约补充（主理人裁决采纳）**：架构卷 §6 / 基线 §13.3 正式端点契约未覆盖、但基线 Must 故事（US-14 风控、US-27 凭据管理、US-30 审计导出、US-36 密钥轮换、US-03 改密、US-13 角色变更）所必需的能力，经主理人「开工前定点修订」裁决**予以采纳为契约补充端点**，统一 `/api/v1/` 前缀，**账户类并入 §4.2、管理类集中列于 §4.6**；其鉴权/错误码/幂等/限流列与正式端点同标准，管理类一律 `AT+R3` + 二次确认。`INTERNAL` 运维端点（`/actuator/*`、`/internal/metrics/slo`）保留于 **§4.7**，不暴露公网。**卷内端点一律为 §13.3 正式形态或本节标注的契约补充形态，不残留任何简写/自造路径**；旧→新逐条映射见**附录 A（仅历史对照，非当前端点定义）**。
- **★ `POST /auth/login` 定性（主理人裁决保留）**：`POST /auth/login` **保留**，但定性为「**认证中心托管登录页的表单提交端点**」——认证中心域内部端点、**非 `/api/v1/` 业务 API、不计入 §13.3 对外端点清单、前端 SPA 不直接调用、由浏览器导航提交**；仅登记于 §4.1 表并显式标注，避免与业务契约混淆（与 §2.3 禁令第 7 条一致）。

### 4.1 认证中心 OIDC Provider（架构卷 §6.1 正式路径）

| 方法/路径 | 用途 | 请求 | 响应 | 鉴权 | 主要错误码 | 幂等键 | 限流归属 |
|---|---|---|---|---|---|---|---|
| `GET /.well-known/openid-configuration` | OIDC 发现元数据 | — | 200 issuer / 端点列表 / `code_challenge_methods_supported:["S256"]` / `grant_types_supported`（**不含 implicit/password**）/ `jwks_uri` | ANON | — | — | IP / 全局 |
| `GET /.well-known/jwks.json` **或** `GET /oauth2/jwks`（**二选一，架构卷允许并列**；选定后在发现文档 `jwks_uri` 中保持一致【待确认】） | JWKS 公钥（含 kid，仅 ACTIVE + OVERLAP） | — | 200 `{keys:[...]}` | ANON | — | — | IP / 全局 |
| `GET /oauth2/authorize` | 授权端点，授权码 + PKCE(S256)，携 SSO Cookie 免登；**按子域/登录页识别租户** | `response_type=code`, `client_id`, `redirect_uri`(精确白名单), `scope`, `state`, `nonce`, `code_challenge`, `code_challenge_method=S256` | 302 `redirect_uri?code&state`；无会话则 **302 认证中心托管登录页** | SSO Cookie / 交互会话 | `invalid_request`（缺/非 S256 PKCE、implicit/ROPC 拒绝）、`unauthorized_client`（redirect_uri 不匹配）、`access_denied`、`login_required`、`interaction_required` | `ONE`（code 一次性） | IP / 租户 / 全局 |
| `POST /oauth2/token` | `authorization_code`（带 code_verifier）/ `refresh_token` | form：grant_type、code+code_verifier 或 refresh_token（B1 走 HttpOnly Cookie）、client_id | 200 `access_token` + `id_token` + `token_type` + `expires_in` + `scope`；**RT 不进 body**（B1 `Set-Cookie`；B2 请求体/头） | public client + PKCE；refresh 携 RT | `invalid_grant`（PKCE 失败、code 复用、RT 重放/家族吊销——**统一文案**）、`invalid_client`、`invalid_request` | `ONE`（code / RT 节点原子消费） | 账号 / IP / 租户 / 全局 |
| `POST /oauth2/revoke` | 令牌吊销（触发 `token_revoke` L1） | `token`, `token_type_hint`, client 认证 | 200（**无论 token 是否存在均 200**，防探测） | CLIENT | `invalid_client` / `invalid_request` | `STATE` | 账号 / IP / 全局 |
| `POST /oauth2/introspect` | 令牌内省（**仅内部服务 / 后续 AI 网关校验 opaque 令牌；默认关闭，按内部场景显式开启**） | `token`, `token_type_hint` | 200 `{active, ...}` | **INTERNAL**（client_credentials + mTLS【待确认】，默认关闭） | `invalid_client` | — | IP / 全局 |
| `GET /userinfo` | OIDC UserInfo | Bearer AT（scope `openid profile`） | 200 `sub / tid / name / ...`（脱敏） | AT | 401 `invalid_token` | — | 账号 / IP / 租户 / 全局 |
| `GET /connect/logout` | RP-Initiated Logout（全局登出四要件主入口） | `id_token_hint`, `post_logout_redirect_uri`（精确白名单）, `state` + CSRF | 302 回跳；清 SSO/RT Cookie；**广播异步不阻塞响应** | `id_token_hint` + CSRF | `invalid_request` | `STATE`（sid 幂等） | 账号 / IP / 全局 |
| `POST /connect/backchannel-logout` | 校验 `logout_token`（**本期主要作为发出方**；RP 侧接收端按同一契约实现） | form `logout_token=<JWT>` | 200 / 400 / 401 | logout_token 验签 | 400 `invalid_request` / 401 | `ONE`（`jti` 去重） | IP / 全局 |
| `GET /api/v1/auth/session` | SSO 会话状态查询 / 静默认证辅助 | SSO Cookie | 200 `{sid, sub, tid, authenticated, idle_remaining, absolute_remaining}`；失败 `login_required` / `interaction_required` | SSO Cookie | 401 | — | 账号 / IP / 全局 |
| `POST /auth/login`（**契约内标注项·保留**） | **认证中心托管登录页的表单提交端点**：认证中心域、非 `/api/v1/` 业务 API、**前端 SPA 不直接调用、由浏览器导航提交**；不列入对外业务 API 契约 | form 账号密码 + CSRF + 风控令牌（认证中心内部，凭据不经 SPA） | 302 续发授权码 / 统一错误文案重试 | SSO 交互会话 + CSRF（认证中心域第一方） | `AUTH_CREDENTIAL_INVALID`（**统一文案，不区分账号不存在/密码错/锁定/限流**）、`RATE_LIMITED` | `STATE`（恒定响应时序防枚举） | 账号 / IP / 租户 / 全局 |

> **端点替换与决策说明（FINAL 合并）**：
> - `/oauth2/userinfo` → **`GET /userinfo`**；`/oauth2/jwks` 与 `GET /.well-known/jwks.json` **二选一并列**（选定后 `jwks_uri` 一致）；`/auth/session` → **`GET /api/v1/auth/session`**；`/password/forgot|reset` → **`POST /api/v1/accounts/password/forgot|reset`**；`/tenants/{tid}/switch` → **`POST /api/v1/tenants/{tid}/switch`**；`/admin/clients` → **`GET/POST /api/v1/clients`**；`/tenants/{tid}/audit-events` → **`GET /api/v1/tenants/{tid}/audit-events`**；`/admin/keys/rotate` → **`POST /api/v1/admin/keys/rotate`**。逐条映射见**附录 A**。
> - **`POST /oauth2/introspect` 保持「正式端点但默认关闭、仅 INTERNAL（client_credentials + mTLS）」**：业务鉴权路径仍为**网关/资源服务器本地验签 + 共享 Redis jti 黑名单**，绝不每次回中心内省——正是 D-4 否决的「2000 QPS【待确认】全打认证中心、抖动即全站 401」。此「默认不启用」论证经主理人裁决**采纳**，写入**附录 B「决策与权衡」**。
> - `POST /auth/login` 依裁决**保留**并显式标注其「托管登录页表单提交端点」性质（§4.0、§2.3 禁令第 7 条），避免与业务契约混淆。

### 4.2 账户与租户（架构卷 §6.2 正式路径）

| 方法/路径 | 用途 | 请求 | 响应 | 鉴权 | 主要错误码 | 幂等键 | 限流归属 |
|---|---|---|---|---|---|---|---|
| `POST /api/v1/accounts/register` | 注册（**本期 Won't，Q-04 待确认**） | `{...}` + 风控令牌 | 201（若 Q-04 改判） | ANON + 风控令牌 | 409 / 422 / **429**；**统一文案防枚举** | `IK` | 账号 / IP / 租户 / 全局 |
| `POST /api/v1/accounts/password/forgot` | 找回发起 | `{username/email}` | **统一 202**「若账号存在，重置链接已发送」（无论账号是否存在） | ANON | 429 / 422；对外恒定 202 | `IK` | 账号 / IP / 租户 / 全局 |
| `POST /api/v1/accounts/password/reset` | 一次性凭证原子校验并重置；**重置后所有既有会话全失效** | `{reset_token, new_password}` | 200；销毁全部 SSO 会话 + 按 sid 批量吊销 RT 家族 + 相关 AT 写 jti 黑名单 | ANON（一次性令牌） | 422 / `RESET_TOKEN_INVALID`（统一文案，不区分过期/已用/不存在）/ 429 | `ONE` | 账号 / IP / 租户 / 全局 |
| `POST /api/v1/accounts/password/change`（**契约补充·US-03**） | 主动 / 首次强制改密（登录态内修改自身凭据） | `{old_password, new_password}` + CSRF | 200；`password_change`(L1) 审计 + **改密后按 sid 批量吊销全部 RT 家族** + 相关 AT 写 jti 黑名单；`must_change_password` 置 false | AT + CSRF（或受限首登会话） | 401 / 422 `PARAM_INVALID` / 403（旧密码错统一文案）/ 429 | `IK` | 账号 / IP / 租户 / 全局 |
| `POST /api/v1/auth/logout` | SPA 侧兜底触发全局登出 | SSO Cookie + CSRF | 200/302；委托 `/connect/logout` 四要件 | SSO Cookie + CSRF | 401 | `STATE` | 账号 / IP / 全局 |
| `GET /api/v1/tenants` | 租户查询 | 分页 | 200 列表（按 Token.tid / R3 元数据级） | AT+R2（本租户）/ AT+R3 | 403（同租户内权限不足）/ **404（跨租户）** | — | IP / 租户 / 全局 |
| `POST /api/v1/tenants` | 租户开通（平台级） | `{name, tier, config}` | 201；L2 `tenant_config_change` | **AT+R3**（R2 不可改平台级，二次确认） | 403 / 409 / 422 | `IK` | IP / 全局 |
| `GET /api/v1/tenants/{tid}/members` | 成员列表（强制本租户，不含密码 hash） | 分页/过滤 | 200 | AT+R2（`tid` 强校验）/ AT+R3 | 403 / **404** | — | IP / 租户 / 全局 |
| `POST /api/v1/tenants/{tid}/members` | 新增成员 / 邀请 / 角色授予（`member_role_change` L1 审计） | `{email, role, granted_clients[]}` | 201；邀请邮件走异步（§12） | AT+R2 / AT+R3 | 403 / **404** / 409 / 422 | `IK` | IP / 租户 / 全局 |
| `DELETE /api/v1/tenants/{tid}/members` | 移除成员 / 撤销授权 + 即时会话失效 | `{uid}` 或路径参数 | 200 `STATE` 幂等 | AT+R2 / AT+R3 | 403 / **404** | `STATE` | IP / 租户 / 全局 |
| `POST /api/v1/tenants/{tid}/switch` | 切换当前租户 = **重新授权换发新 Token**（不原地改声明，需重新鉴权/风控） | `{target_tid}` | 200 新授权上下文（新 `tid` 声明的新 AT/RT）；`tenant_switch` L1 审计 | AT + membership 校验 + 风控 | 403（非授权租户）/ **404** / 422 | `IK` | 账号 / IP / 租户 / 全局 |
| `GET /api/v1/tenants/{tid}/audit-events` | 审计事件检索（**R2 严格仅本租户**） | `ts范围 / action / result / actor / trace_id / 分页` | 200（L1 10 类 + L2；敏感字段已脱敏） | AT+R2（`tid` 强校验）/ 审计员 / AT+R3 | 403 / **404** / 422 | — | IP / 租户 / 全局 |
| `GET /api/v1/clients` | OIDC 客户端列表（**凭据恒脱敏**） | 分页 | 200 | AT+R3（R2 仅本租户应用【待确认边界】） | 403 | — | IP / 租户 / 全局 |
| `POST /api/v1/clients` | OIDC 客户端注册（`redirect_uri` / `allowed_origins` / `logout URI` / `scope`，**全部精确白名单**；按租户维度） | `{client_id, tenant_id, redirect_uris[], allowed_origins[], backchannel_logout_uri, scopes[], grant_types[]}` | 201 + **`client_secret` 仅此一次明文返回**（之后永不回显）；L2 `client_register_change` | AT+R3（平台级）/ AT+R2（本租户应用【待确认】） | 403 / 409 `CLIENT_ID_CONFLICT` / 422 | `IK` | IP / 租户 / 全局 |

### 4.3 业务后端与 AI 网关占位（架构卷 §6.3 正式路径）

| 方法/路径 | 用途 | 请求 | 响应 | 鉴权 | 主要错误码 | 幂等键 | 限流归属 |
|---|---|---|---|---|---|---|---|
| `GET /api/v1/me` | 当前用户档案与所属租户（**roles 来自 `tid+sub` 实时权限查询，不来自 AT**） | Bearer AT | 200 `{sub, tid, roles, scopes, granted_clients, must_change_password}` | AT（scope `profile`）+ tid | 401 / 403 | — | 账号 / IP / 租户 / 全局 |
| `*` `/api/v1/{resource}` | 业务资源（二三步实装，本期占位） | Bearer AT | 按资源契约 | AT + tid + **对象归属 `owner+tid`** + RBAC | 401 / 403 / **404（跨租户）** / 429 | 按资源 | IP / 租户 / 全局 |
| `POST /api/v1/ai/invoke` | 智能体调用（**预留，后续迭代；本期零实装、零模型调用**） | — | 明确「未启用」错误（404 / 501【待确认返回码】），**不触发任何模型调用** | AT + 租户配额 + 审计（预留） | 401 / 403 / **429 配额** / 504（预留） | `IK`（预留） | 租户 / 全局（预留） |
| `GET /api/v1/ai/quota` | 租户 AI 配额与用量（**预留**） | — | 同上，本期不实装 | 租户管理员 / 平台（预留） | 403（预留） | — | 租户 / 全局（预留） |

### 4.4 统一错误码表（**可区分未授权 / 过期 / 无权限**；`code` 承载于统一错误体）

| `code` | HTTP | 含义 | 典型场景 | 前端动作 |
|---|---|---|---|---|
| `AUTH_UNAUTHORIZED` | 401 | **未授权**：无凭证 / 畸形 / 签名无效 | 缺 AT、验签失败 | 跳登录（认证中心托管页） |
| `AUTH_TOKEN_EXPIRED` | 401 | **过期**：`exp` 已过 | AT 15min【待确认】到期 | 触发静默刷新 |
| `AUTH_TOKEN_REVOKED` | 401 | **已吊销**：jti 黑名单 / 登出集合 / 家族吊销 / 紧急轮换 | 「下一次校验即失败」 | 强制重认证 |
| `AUTH_FORBIDDEN` | 403 | **无权限（限同租户内）**：role / scope 不足、R2 越本租户内权限 | 同租户越权 | 错误态 + 告警 |
| `NOT_FOUND` | **404** | **跨租户访问 / 资源不属于本租户 / 资源不存在**（防存在性探测，定稿硬约束） | 伪造 `X-Tenant-Id` 请求他租户资源、跨租户 ID | 统一「不存在」错误态 + L2 告警 |
| `AUTH_INVALID_CLIENT` | 401 | client 认证失败 / 凭据已停用（OIDC `invalid_client`） | 凭据停用后授权 | — |
| `AUTH_INVALID_GRANT` | 400 | code / RT 无效（**统一文案**，OIDC `invalid_grant`） | code 重放、PKCE 失败、RT 家族吊销 | 重认证 |
| `AUTH_CREDENTIAL_INVALID` | 401 | 登录**统一文案**（不区分账号不存在/密码错/锁定/限流） | 托管登录页提交 | 统一错误态 |
| `PARAM_INVALID` / `AUTH_PKCE_REQUIRED` | 400 / 422 | 参数错 / 非 S256 PKCE / redirect_uri 不匹配 / 校验失败 | 授权端点 | 错误态 |
| `RATE_LIMITED` | 429 | 四级限流 / AI 配额命中 | 撞库 / 超配额 | `Retry-After` 退避 |
| `TENANT_CONTEXT_INVALID` | 400 / **404** | 缺 tid / 租户上下文异常 / 租户停用（fail-closed；跨租户归入 404） | 越权用例 | 拒绝 + 告警 |
| `IDEMPOTENCY_CONFLICT` | 409 | 幂等键冲突（同键不同参 / 处理中） | 重复提交 | 按快照返回或重试 |
| `CLIENT_ID_CONFLICT` / `CONFLICT` | 409 | 资源冲突 | 客户端注册 / 成员 | — |
| `RESET_TOKEN_INVALID` | 422 | 一次性凭证无效（**统一**，不区分过期/已用/不存在） | 找回 | — |
| `INTERNAL_ERROR` | 500 | 兜底（**不回堆栈 / 不含敏感 / 不含内部主机名**） | 未知异常 | 通用错误态 |

**全局异常处理器**：`@RestControllerAdvice` 分层映射——`SsoException(code)` → 对应 code；`MethodArgumentNotValidException` → `PARAM_INVALID`(400/422)；`AuthenticationException` → 细分 `AUTH_UNAUTHORIZED / AUTH_TOKEN_EXPIRED / AUTH_TOKEN_REVOKED`（**可区分是硬要求**）；`AccessDeniedException` → 403（同租户内）；**跨租户/资源不属于本租户 → 统一 404 `NOT_FOUND`**（在用例层对象归属校验处主动抛 `ResourceNotFoundException`，绝不先判 403 泄露存在性）；限流 → 429；幂等 → 409；兜底 → 500 + `trace_id` 进日志（不回栈）。响应体统一 `{code, message, trace_id, details?}`。OIDC 端点由适配器把内部 code 收敛为 `error` 规范值。

### 4.5 关键端点 JSON 示例（3 个，均用正式路径）

**示例 A — `POST /oauth2/token`（authorization_code + PKCE S256，B1 同站分支）**

请求（form-urlencoded；CORS 由网关统一：精确 origin 白名单 + `Allow-Credentials` 回显具体 origin）：
```json
{
  "grant_type": "authorization_code",
  "code": "SplxlOBeZQQYbYS6WxSbIA",
  "redirect_uri": "https://app.example.com/callback",
  "client_id": "portal-spa",
  "code_verifier": "dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk"
}
```
响应 200（**RT 不进 body**；AT 15min / id_token 5min【待确认】，均由 KMS 固定 kid 签发）：
```json
{
  "access_token": "eyJraWQiOiJrMjAyNi0xMSIsImFsZyI6IlJTMjU2In0...",
  "token_type": "Bearer",
  "expires_in": 900,
  "scope": "openid profile",
  "id_token": "eyJraWQiOiJrMjAyNi0xMSIsImFsZyI6IlJTMjU2In0..."
}
```
**B1 `Set-Cookie` 精确形态（主理人裁决保留，勿改）**：
```http
Set-Cookie: RT=<opaque>; HttpOnly; Secure; SameSite=Lax; Path=/oauth2/token; Max-Age=604800
```
RT 7 天滑动 / 30 天绝对【待确认】由家族状态强制；`Max-Age=604800` 为 7 天秒数【待确认】。AT 仅浏览器内存；AT **不含 roles**（`/api/v1/me` 的 roles 由 `tid+sub` 实时权限查询得，非 AT 声明）。`code_challenge_method != S256` → 400 `invalid_request`；`code` 二次使用 → 400 `invalid_grant` + 重放告警。
> **Cookie 名技术注解**：RT Cookie 名为 `RT`（**不带 `__Host-` 前缀**）——`__Host-` 前缀规范强制 `Path=/` 且禁 `Domain`，与本裁决要求的 `Path=/oauth2/token` 路径收敛**不兼容**，故 B1 RT 采用 `RT=` + Path 收敛形态。§3.4 配置骨架的 `cookie-prefix: __Host-` **仅作用于认证中心域的 SSO 会话 `sid` Cookie**（`Path=/`），与 RT Cookie 互不影响；两者均由 `HttpOnly+Secure+SameSite=Lax` + CSRF（`state`/Origin）防护，脚本不可读。

**示例 B — 跨租户访问 → 统一错误体 + 404（防存在性探测）**

请求：
```http
GET /api/v1/tenants/t-9999/audit-events HTTP/1.1
Authorization: Bearer <AT，签名声明 tid=t-1001>
X-Tenant-Id: t-9999        ← 客户端自定义租户头，网关仅作展示层提示，绝不用于鉴权
```
响应 **404**（不是 403）：
```json
{
  "code": "NOT_FOUND",
  "message": "资源不存在",
  "trace_id": "4bf92f3577b34da6a3ce929d0e0e4736"
}
```
> 网关取**签名 tid=t-1001**；`t-9999` 不属于该用户 membership → 用例层主动抛 `ResourceNotFoundException` → 404；返回他租户数据条数 = 0（US-09 红线）。同租户内角色不足才返回 403 `AUTH_FORBIDDEN`。响应体**不含堆栈、Token、内部主机名、账号是否存在**。

**示例 C — `POST /api/v1/tenants/{tid}/switch`（切换租户 = 重新授权换发新 Token）**

请求：
```json
{ "target_tid": "t-2002" }
```
响应 200（**不原地改声明**；重新鉴权 + 风控通过后换发全新 Token）：
```json
{
  "code": "OK",
  "message": "success",
  "trace_id": "4bf92f3577b34da6a3ce929d0e0e4736",
  "details": {
    "switched_to": "t-2002",
    "mode": "REAUTHORIZE",
    "behavior": "旧 tid 声明的 Token 不原地修改；重新授权换发新 AT/RT，旧会话按 sid 处理",
    "audit": "tenant_switch"
  }
}
```
> `target_tid` 不在该用户 membership 授权集合 → 404 `NOT_FOUND`；切换需重新鉴权/风控，禁止静默跨租户（架构卷 §5.2）。

### 4.6 **契约补充端点（主理人裁决采纳 · 全部统一 `/api/v1/` 前缀）**

> 基线 §8 / Must 故事（US-14/27/30/36/03/13）要求、但架构卷 §6 正式端点清单未列出的能力，**经主理人「开工前定点修订」裁决予以采纳为契约补充端点**，统一 `/api/v1/` 前缀落地如下（§4.0 已标注「契约补充」）。**只改路径形态，不改鉴权 / 错误码 / 幂等 / 限流语义**：管理类一律 `AT+R3` + 二次确认，凭据类恒脱敏，全部经网关统一 CORS / 限流 / `trace_id`。所有数值【待确认】。

| 分组 | 方法/路径 | 用途 | 鉴权 | 主要错误码 | 幂等键 | 限流归属 |
|---|---|---|---|---|---|---|
| **应用注册与凭据（US-27）** | `GET /api/v1/clients/{client_id}` | 客户端详情（**凭据恒脱敏**，含启用状态、多版本 `secret_id`、SLO URI 登记） | AT+R3 / AT+R2（本租户应用【待确认边界】） | 403 / **404** | — | IP / 租户 / 全局 |
| 同上 | `PATCH /api/v1/clients/{client_id}` | 更新 `redirect_uris` / `allowed_origins` / `post_logout_redirect_uris` / `scopes`（**全部精确白名单禁通配**）；写 L2 `client_register_change` | AT+R3（二次确认） | 403 / **404** / 422 | `IK` | IP / 全局 |
| 同上 | `POST /api/v1/clients/{client_id}/secret/rotate` | 凭据轮换（多版本重叠期）；**新 `client_secret` 仅此一次明文返回**，之后恒脱敏 | AT+R3（二次确认） | 403 / **404** / 409 | `IK` | IP / 全局 |
| 同上 | `POST /api/v1/clients/{client_id}/secret/{secret_id}/disable` | 停用指定版本凭据 → SAS client 认证失败 `AUTH_INVALID_CLIENT`，**应用无法授权**（US-27） | AT+R3（二次确认） | 403 / **404** / 409 | `STATE` | IP / 全局 |
| 同上 | `POST /api/v1/clients/{client_id}/backchannel/register` | 登记 / 更新 `backchannel_logout_uri` + `session_required`（https 精确登记【待确认校验规则】）；写 L2 `client_register_change` | AT+R3 | 403 / **404** / 422 | `IK` | IP / 全局 |
| **成员与授权（US-13）** | `PATCH /api/v1/tenants/{tid}/members/{uid}/role` | 成员角色变更（`member_role_change` L1 审计）；RBAC + `tid` 强校验 | AT+R2（`path.tid == Token.tid`）/ AT+R3 | 403 / **404** / 422 | `IK` | IP / 租户 / 全局 |
| 同上 | `DELETE /api/v1/tenants/{tid}/members/{uid}` | 移除成员 / 撤销授权 + 即时会话失效；**与 §4.2 正式端点 `DELETE /api/v1/tenants/{tid}/members` 为同一 handler 的 `{uid}` 路径参数精确形式**（§13.3 正式形态为不带 `{uid}`、uid 走 body；本契约补充给出 REST 精确形式，二者择一在 M0 冻结【待确认】，不重复实现） | AT+R2 / AT+R3 | 403 / **404** | `STATE` | IP / 租户 / 全局 |
| 同上 | `PUT /api/v1/tenants/{tid}/members/{uid}/grants` | 全量覆盖该成员的 `granted_clients[]` 授权集合 | AT+R2 / AT+R3 | 403 / **404** / 422 | `PUT` 天然幂等 | IP / 租户 / 全局 |
| **风控（US-14）** | `GET /api/v1/admin/risk-policies` | 四级限流阈值 / 锁定策略 / 验证码触发阈值查询（平台级） | AT+R3 | 403 | — | IP / 全局 |
| 同上 | `PUT /api/v1/admin/risk-policies` | 动态策略变更（**二次确认 + 留痕**，写 L2 `tenant_config_change`；禁直接改库） | AT+R3（二次确认） | 403 / 422 | `PUT` 天然幂等 | IP / 全局 |
| 同上 | `GET /api/v1/admin/risk-alerts` | 风控告警查询 / 闭环状态（**风控拦截 100% 产生可查询告警**） | AT+R3 / 审计员 | 403 / **404** | — | IP / 全局 |
| 同上 | `POST /api/v1/admin/risk-alerts/{id}/ack` | 告警确认闭环（操作人 / 结论 / 时间留痕） | AT+R3（二次确认） | 403 / **404** / 409 | `STATE` | IP / 全局 |
| **审计导出（US-30）** | `POST /api/v1/tenants/{tid}/audit-events/export` | 异步导出任务创建（**R2 严格仅本租户**；产物加密落对象存储、DB 只存任务与引用）；写 L2 审计导出事件 | AT+R2（`tid` 强校验）/ 审计员 / AT+R3 | 403 / **404** / 422 / 429 | `IK` | IP / 租户 / 全局 |
| **密钥轮换（US-36）** | `POST /api/v1/admin/keys/rotate` | 常规 / 紧急轮换（同一端点 `reason` 区分，§8.2）；**R3 二次确认 + 全程留痕**，紧急路径 P0 告警 | AT+R3（**二次确认强制**） | 403（缺二次确认）/ 422（未知 `reason` fail-closed） | `IK` | IP / 全局 |
| 同上 | `GET /api/v1/admin/keys` | 密钥版本清单（**仅 `kid`/`alg`/`status`/时间/原因，无私钥明文**） | AT+R3 | 403 | — | IP / 全局 |

> **处置说明**：v1.1 中间稿曾将以上能力登记为「契约缺口、不自行造路径」，主理人裁决后**全部采纳并给定正式路径**，本 FINAL 已如上落地；原「回传裁决」状态**关闭**。仍属【待确认】的仅是行为细节（R2 客户端边界、SLO URI 校验规则、导出任务生命周期、二次确认令牌形态），不阻塞 M0 端点形态冻结。密钥轮换的**行为规格与安全门禁**见 §8.2 / §8.3；凭据存储与停用语义见 §10.4；风控执行模型见 §10.2。

### 4.7 INTERNAL 运维端点（**不暴露公网，保留**）

| 方法/路径 | 用途 | 鉴权 | 说明 |
|---|---|---|---|
| `GET /actuator/health/liveness` | 存活探针（不查外部依赖，避免依赖抖动误重启） | `INTERNAL`（仅集群内网 / 运维面） | §12.4；与 §3.3 fail-fast 区分 |
| `GET /actuator/health/readiness` | 就绪探针（KMS / Redis 7 / MySQL 8.0 / 审计库 / ACTIVE 密钥 / 必需配置自检通过才 `UP`） | `INTERNAL` | §12.4 |
| `GET /actuator/prometheus` | Prometheus 指标抓取（Micrometer） | `INTERNAL` | §12.3 / §12.4 |
| `GET /internal/metrics/slo` | SLO 传播 / 广播重试 / Outbox 积压等内部观测聚合（US-34） | `INTERNAL`（client_credentials + mTLS【待确认】） | 观测旁路，不进对外 M0 行为级契约；具体字段【待确认】 |

> **网关路由纪律**：`/actuator/*` 与 `/internal/*` 由网关显式拒绝公网来源（仅放行运维网段 / mTLS 服务间），与 §4.0「禁止回显内部主机名」、§10.3 边界防护一致；这些是**运维面**，不计入对外业务 API 契约。

---

## 5. OIDC 授权码 + PKCE S256 实现要点（**认证中心托管登录页**）

### 5.1 时序图（Mermaid）

```mermaid
sequenceDiagram
    autonumber
    actor U as 用户与浏览器
    participant SPA as Vue3 SPA
    participant GW as API 网关(SCG 4.x)
    participant AS as 认证中心(SAS 1.3+ 扩展层)
    participant LOGIN as 认证中心托管登录页
    participant UT as 用户与租户中心(单体内模块)
    participant R as Redis 7
    participant AUD as 审计模块

    U->>SPA: 访问应用，未登录
    SPA->>SPA: 生成 state/nonce/code_verifier → code_challenge=BASE64URL(SHA256(verifier))
    SPA->>GW: GET /oauth2/authorize?response_type=code&client_id&redirect_uri&scope&state&nonce&code_challenge&code_challenge_method=S256
    GW->>AS: 转发（trace_id 注入 / 四级限流 / CORS 统一）
    AS->>AS: ①强制 PKCE=S256；implicit/ROPC 拒绝；redirect_uri 精确白名单；client 启用状态
    AS->>AS: ②多租户登录识别：按子域 / 登录页选租户 → 解析 tenant_id（扩展点⑤）
    AS->>R: 查 SSO 会话 sso:{sid}（认证中心域第一方 Cookie）
    alt 无有效 SSO 会话（或空闲/绝对过期）
        AS-->>U: 302 → 认证中心托管登录页（密码输入发生在认证中心域，SPA 不接触凭据）
        U->>LOGIN: 提交账号密码（HTTPS，认证中心域）
        LOGIN->>UT: 内部接口：凭据校验(Argon2id) + 四级限流 + 风控 + membership/租户校验
        UT-->>LOGIN: 结果 + tid + 租户套餐 + 角色范围（不返回明文凭据）
        LOGIN->>R: 建 SSO 会话 sid（空闲30m/绝对8h【待确认】）+ 绑定 tid + 初始化 sid→RT 家族索引
        AS->>AUD: login_success / login_fail（result 承载 fail|rate_limited）
    else 已有有效 SSO 会话（静默免登 / 跨站顶级导航 GET 仍携 Lax Cookie）
        Note over AS: 不打断用户，直接续发该 RP 的 code（J-3 免登）
    end
    AS->>R: SETNX authcode:{code} = {client_id,sub,tid,redirect_uri,code_challenge,scope,nonce,sid,exp≤60s【待确认】}
    AS-->>SPA: 302 redirect_uri?code=<一次性>&state=<原值>
    SPA->>SPA: 校验 state 一致（防 CSRF / Mix-Up）
    SPA->>GW: POST /oauth2/token {code, code_verifier, redirect_uri, client_id}（B1 凭据 Cookie / B2 不带凭据）
    GW->>AS: 转发
    AS->>R: Lua 原子 GET+DEL authcode:{code}（二次使用 → invalid_grant + 重放告警）
    AS->>AS: 校验 code 绑定三元组；常量时间比较 BASE64URL(SHA256(code_verifier)) == code_challenge
    AS->>AS: 扩展点④：TokenCustomizer 分别定制 AT(jti/tid/sid/scope/azp/client_id/tenant_tier，无 roles) 与 id_token(tid/sid/nonce，5min)
    AS->>AS: 用 KMS 固定 kid 签发 AT(15min) + id_token(5min) + opaque RT(建家族)
    AS->>R: 写 RT 家族/节点 + sid→家族集合二级索引
    AS->>AUD: token_issue（L1，result=success）
    AS-->>SPA: 200 {access_token, id_token, token_type, expires_in, scope} + Set-Cookie RT=<opaque>(B1) / body RT(B2)
    SPA->>SPA: AT 仅内存（Pinia）；不写 localStorage/sessionStorage/IndexedDB/URL
```

### 5.2 实现要点清单（对齐基线 §6 US-04 + 架构卷 §7.2）

| 要点 | 落地（工程侧 How） |
|---|---|
| 强制 PKCE S256 | `OAuth2AuthorizationRequestResolver` 扩展：缺 `code_challenge` / `method != S256` → 400 `invalid_request`；发现文档只声明 `S256`；`grant_types_supported` 不含 implicit/password；SAS 配置层**不注册** implicit / ROPC grant（禁用而非仅文档声明）；契约测试断言恒拒 |
| 禁用 implicit / ROPC | 同上 + `unsupported_grant_type` 兜底；public client **不下发 client_secret** |
| code 一次性 | Redis 7 `SETNX` + **Lua 原子 GET+DEL**；TTL ≤60s【待确认】；与 `client_id / redirect_uri / code_challenge / sid / tid` 强绑定，兑换逐项比对；二次使用 → `invalid_grant` + L2 重放告警 + 计数 |
| redirect_uri / post_logout_redirect_uri 精确白名单 | 精确字符串列表，禁通配 / 禁 fragment / 禁前缀宽松匹配 / 禁开放重定向；授权与兑换两处都比对，且必须与 code 绑定值一致 |
| 防 Mix-Up / code 注入 / CSRF / 重放 | `state` 原样回传并校验；`nonce` 绑定 id_token；校验 `iss` 与 state 与 client 绑定关系；PKCE 使截获 code 无 verifier 无法兑换；code 短 TTL + 一次性；`Origin` 校验 + 网关精确 CORS 白名单 |
| **托管登录页（定稿新增）** | 密码只在**认证中心域**提交；业务 SPA 不自建凭据表单、不直传密码；登录表单提交端点属认证中心内部实现，**不列入对外 API 契约**；避免凭据暴露给多个前端与账号枚举面扩散 |
| **多租户登录识别（扩展点⑤）** | 按子域 / 登录页选租户 / 邀请码识别 → 绑定 SSO 会话与 Token.tid；网关按 Host 只做路由与品牌展示，鉴权只认 Token.tid；客户端注册按租户维度 |
| SSO 会话与静默免登 | `sid` 写 `__Host-` 前缀 HttpOnly Cookie（`SameSite=Lax`【Q-18 B1】）；空闲 30m / 绝对 8h【待确认】；Spring Session + Redis 7 外置，实例无状态可水平扩展；**跨站顶级导航 GET 仍携 Lax Cookie，故 J-3 在 B2 下依然成立**（基线 §13.7 / 附录 B-2） |
| 防枚举 | 统一文案 + 统一响应 + **恒定响应时序**（账号不存在也执行一次等价 Argon2id 校验） |

---

## 6. Token 全生命周期服务设计（架构卷 §4.2 / §4.3 定稿）

### 6.1 载荷声明表

| 属性 | **id_token** | **access_token** | **refresh_token** |
|---|---|---|---|
| 格式 | JWT | JWT（**RS256(RSA-2048) / ES256** 非对称）【待确认算法】 | **opaque 高熵不透明随机串，服务端仅存哈希（不是 JWT）** |
| 有效期【待确认】 | **5 min** | **15 min** | 7 天滑动 / 30 天绝对 |
| 关键载荷 | `iss/sub/aud/exp/iat/auth_time/nonce/acr/amr` + **`tid`** + **`sid`** | `iss/aud/sub/exp/iat` + **`jti`/`tid`/`sid`/`scope`/`azp`/`client_id`/`tenant_tier`** | 服务端记录：`token_hash / family_id / sid / sub / tid / client_id / issued_at / expires_at / device_fp / status` |
| 用途 | 前端解析身份声明，**不用于 API 鉴权** | 资源服务器鉴权**唯一**凭据 | 换取新 AT |
| 校验 | 前端校验 `nonce/iss/aud/exp` | 网关/资源服务器**本地验签**（JWKS 缓存，无远程调用）+ aud/exp/tid | 认证中心 `/oauth2/token` 校验 |
| 吊销 | 靠短时效 | **默认不进黑名单**（靠 15min 自然过期，避免膨胀）；仅登出/紧急吊销写短期 jti 黑名单 | 立即失效（删哈希 / **按 sid 批量吊销全部家族**） |

**定稿要点（v1.1 新增/修订）**：
1. **AT 不放角色**：角色由资源服务器按 `tid + sub` **实时查权限**，避免角色变更滞后造成越权；AT 只放粗粒度 `scope`。`/api/v1/me` 返回的 `roles` 是实时查询结果，**不是 AT 声明**（示例 A/C）。
2. `sub` 为**租户内不透明唯一 ID**（UUID/雪花），避免暴露手机号/邮箱等 PII；`tid` 必须签名保护。
3. `tenant_tier` 支撑 scope 按租户套餐裁剪收敛（扩展点④）。
4. **被否决**（架构卷 §10.1）：JWT 型 RT（无法即时吊销）、AT 长期有效 + 全量 jti 黑名单（膨胀）、AT/RT 落 localStorage、implicit/ROPC、Front-Channel iframe 作 SLO 主机制。
5. **id_token 5min** 为 v1.1 新增（v1.0 未明确）。

### 6.2 有效期与上限（全部【待确认】，沿用基线 §3/§6 + 架构卷 §4.8）

| 对象 | 值 | 强制点 |
|---|---|---|
| id_token | 5min【待确认】 | JWT `exp`；前端解析后丢弃 |
| AT | 15min【待确认】 | JWT `exp`；无状态，服务端不存白名单 |
| RT 滑动 | 7 天【待确认】 | 每次成功刷新重置，**不得超过家族绝对上限** |
| RT 绝对 | 30 天【待确认】 | 家族 `created_at` 起算，刷新不延长 |
| SSO 会话 | 空闲 30min / 绝对 8h【待确认】 | Redis 7 会话 key TTL + 双时间戳 |
| authorization code | ≤60s【待确认】 | Redis TTL + 一次性消费 |
| jti 黑名单 / RP 登出集合 | TTL = 该 AT 剩余寿命（≤15min） | 自动过期清理 |
| logout_token | ≤2min【待确认】 | 防重放 |
| 密钥轮换周期 | 90 天 + 泄漏紧急【待确认】 | §8 |

### 6.3 RT 家族逻辑结构、**`sid → RT 家族集合` 二级索引**与重放检测（仅逻辑字段/状态机，**物理 DDL 由 data-engineer 定稿**）

```
RtFamily: family_id, sub, tid, sid, client_id, device_fp(B2), created_at,
          absolute_expires_at, status[ACTIVE|REUSED|REVOKED], current_token_hash, seq
RtNode:   token_hash, family_id, issued_at, sliding_expires_at, used_at,
          status[ISSUED|USED|REVOKED], parent_token_hash, trace_id
SidIndex: tenant:{tid}:rt:sid:{sid} → Set<family_id>     ★定稿新增二级索引
```
- 只存 `hash(rt)`，**不存明文 RT**；家族链由 `parent_token_hash` 串起，可审计刷新链。
- **二级索引必要性（定稿 §13.4 / 架构卷 §4.3）**：一个 SSO 会话可派生**多个 RP 的独立 RT 家族**（B2 分支尤甚）。登出/改密/风控/租户停用必须**按 `sid(+sub+tid)` 批量吊销该会话下全部 RT 家族**，而非仅单个家族；B1/B2 通用，也是多 RP 场景的正确做法。B2 下 US-07 抽检口径即要求「该 sid 下任一 RT 家族均不可再换发新 AT」（附录 B-3）。
- 双写：Redis 7 存实时判定态（判定源，TTL = RT 绝对寿命），MySQL 8 落关键持久化兜底（RPO ≤5min【待确认】）；**是否需 DB 双写 RT 状态为【待确认】**（架构卷 §4.3 / §10.5 B 类第 13 条），不一致时以 Redis 吊销态优先（fail-closed），差异由 Outbox 补偿。

**刷新轮换算法（`RefreshRotateUseCase`，伪代码）**：
```
refresh(rt, client_id, device_fp, trace_id):
  h = SHA256(rt)
  node = redis.get("tenant:{tid}:rt:node:" + h)
  if node == null: return invalid_grant + L2 告警（未知 RT，统一文案）
  fam = family[node.family_id]
  if fam.status != ACTIVE or now > fam.absolute_expires_at:
      return invalid_grant（家族已吊销/绝对到期，需重认证）

  // ① 并发控制：同一 rt 只允许一个刷新成功
  if !tryLock("tenant:{tid}:lock:rt:" + h, ttl=5s【待确认】):
      snap = redis.get("tenant:{tid}:refresh_result:" + h)
      if snap != null: return snap        // 并发请求复用首个结果，不签第二个 RT
      return 409 IDEMPOTENCY_CONFLICT / 425（附 Retry-After）

  if node.status == USED:
      // ② 区分「瞬时并发」与「事后重放」：极短期结果快照 + 同设备 → 并发，不吊销
      snap = redis.get("tenant:{tid}:refresh_result:" + h)
      if snap != null and sameDevice(device_fp): return snap
      // ③ 真重放：旧 RT 被复用 → 吊销整个 RT 家族
      CAS fam.status ACTIVE -> REUSED（Lua 原子）
      revoke_family(fam): 全部节点 REVOKED + 从 SidIndex 移除该 family_id
                          + 该 sid 下未过期 AT 写 jti 黑名单
      audit(token_refresh, result=risk_reuse_detected) + 高优告警
      return invalid_grant（统一文案，不泄露检测细节）

  if now > node.sliding_expires_at: return invalid_grant（滑动过期）
  CAS node.status ISSUED -> USED（原子消费）
  new_rt = secureRandom(256bit)
  new_node = {status:ISSUED, parent:h, sliding: now+7d clamp 到 fam.absolute, trace_id}
  fam.current_token_hash = H(new_rt); fam.seq++
  new_at = signAT(jti=new, tid, sid, scope, azp, client_id, tenant_tier; 无 roles; kid=ACTIVE)
  redis.set("tenant:{tid}:refresh_result:" + h, {new_at, new_rt}, TTL=10s【待确认】)
  audit(token_refresh, result=success)
  return 200（B1 Set-Cookie RT=<opaque>; Path=/oauth2/token / B2 body + 设备绑定校验）
```
> **并发刷新只成功一次**：分布式锁 + `ISSUED→USED` CAS + `refresh_result` 短期快照三件套；关键是**不能把同一 RT 的瞬时并发误判为攻击而误吊销整个家族**（架构卷 R5）。快照窗口内同设备第二次请求直接返回首个结果；快照过期后旧 RT 再来才判重放。

### 6.4 B1 / B2 分支的 RT 通道（Q-18 未冻结，配置开关驱动；**按基线 §13.7 口径**）

| 项 | B1 同站（**主选，架构侧推荐**） | B2 跨站降级 A |
|---|---|---|
| RT 载体 | Cookie 名 `RT`（**裁决精确形态**：`Set-Cookie: RT=<opaque>; HttpOnly; Secure; SameSite=Lax; Path=/oauth2/token; Max-Age=604800`），Path 收敛 `/oauth2/token`、脚本不可读；**不带 `__Host-` 前缀**（前缀要求 `Path=/`，与收敛冲突；`__Host-` 仅用于 SSO `sid` Cookie） | 前端内存持有，**页面刷新不恢复 RT**（改走重新授权或顶级导航静默认证）；`/token` CORS 精确白名单 + `Allow-Credentials: false` + `withCredentials=false`，不依赖凭据 Cookie |
| 后端差异 | 依赖 `state` + Origin/Referer + SameSite 做 CSRF 防护 | 强制 `device_fp` 绑定（设备指纹 + UA 粗粒度 + client_id，跨设备拒绝）+ 重放检测 + 不写任何可读 Cookie；必选 11 项补偿控制（CSP/Trusted Types/SRI/禁第三方脚本/日志脱敏/安全评审 gate）**属前端成员职责，后端仅配合响应头与不落可读 Cookie**【不越界】 |
| 通用 | 轮换、家族、重放吊销、**按 sid 批量吊销全部家族**、AT 仅内存、「标记泄漏后下一次校验即失败」**两分支一致** | 同左；服务端仍持每个 RT 家族 hash，吊销能力不变 |
| **B2 判定口径（基线 §13.7，覆盖 §6 旧措辞）** | — | **S-2 免登成功率 ≥99.9% / S-3 免登 P95 ≤2s 在 B2 下仍按原值判定【待 Q-18 冻结】，不标「待重新定义」、不降级、J-3 不删**；判定句只看「是否需重新提交凭据」，不限机制；跨站顶级导航 GET 携 Lax SSO Cookie 使 J-3 成立，B2 解决的是 J-4 静默刷新，二者互补 |
| 不写死 | 通过 `sso.session.cookie-same-site` / RT 通道配置切换；Q-18 结论前两套都保留 | 架构侧**不推荐 B2**，优先 B1 同站子域；B2 须**安全评审批准为 gate**，并登记残余风险「XSS 可窃取内存态 RT」 |

### 6.5 jti 黑名单数据结构与网关消费（对齐 R-03 / D-4）

| 项 | 设计 |
|---|---|
| 存储 | **共享 Redis 7**：`tenant:{tid}:blacklist:jti:{jti}` = `{reason, sid, sub, tid, revoked_at, trace_id}`，TTL = 该 AT `exp - now`（≤15min）；辅助 `tenant:{tid}:blacklist:sid:{sid}` 支撑按会话批量失效；**AT 默认不进黑名单**，仅登出/紧急吊销时写入（架构卷 §4.3） |
| 写入方 | `SloOrchestrator`（登出）、`RefreshRotateUseCase`（重放吊销）、`KeyRotateUseCase`（紧急轮换）、密码重置/改密、风控标记接口 |
| 消费方 | **API 网关统一消费**：SCG 全局过滤器在路由前本地验签 → 取 `jti` → Redis 7 `EXISTS` → 命中即 401 `AUTH_TOKEN_REVOKED`；**每次请求实时查，不做本地正缓存**，保证「所有经网关的新请求下一次校验即被拒绝」 |
| 性能 | 单次 Redis GET；本地 JWT 校验 P99 ≤20ms【待确认】需压测验证；2000 QPS【待确认】下 Redis 7 就近部署 + 连接池复用 |
| Redis 故障降级 | **fail-open + 立即告警 + L2 降级记录**，依赖兜底四件套；**不 fail-closed**（否则即 D-4 否决的「Redis 抖动即全站 401」）；恢复后由异步任务模块补偿回放本地落盘的黑名单写请求 |
| RP 侧通道 | RP 用 `logout_token` 的 `sid/sub` 维护**本地短期登出集合**（TTL = AT 剩余寿命）；**不要求 RP 回连认证中心应用** |
| **不承诺**（写入契约） | 离线 / 未收到广播的 RP 在 AT 剩余有效期内原子即刻拒绝、所有 RP 状态强一致——**明确不承诺** |

**「令牌泄漏标记后下一次校验即失败」**：风控或紧急轮换调用内部标记 → 同步写 jti 黑名单 + 按 sid 吊销全部 RT 家族 → 下一个经网关请求 `EXISTS` 命中 → 401；RP 侧通过 logout_token 登出集合命中拒绝。

---

## 7. 全局登出 / SLO 服务设计

### 7.1 四要件流程（Mermaid；**第②项按 sid 批量吊销全部 RT 家族**）

```mermaid
flowchart TB
    A["SPA → GET /connect/logout（或 POST /api/v1/auth/logout 兜底）<br/>id_token_hint + post_logout_redirect_uri(精确白名单) + state + CSRF"] --> B["SloOrchestrator（认证中心 application 层）"]
    B --> C["① SSO 会话销毁<br/>DEL sso:{sid} + 清 SSO sid Cookie(__Host-) 与 RT Cookie(Path=/oauth2/token)（同步）"]
    B --> D["② 按 sid(+sub+tid) 批量吊销该会话下【全部】RT 家族<br/>查 SidIndex → 遍历 family_id → 全部 REVOKED<br/>audit token_revoke(L1)"]
    B --> E["③ AT 短期黑名单<br/>该 sid 下未过期 AT jti → 写共享 Redis 7<br/>TTL=剩余寿命（网关统一消费）"]
    B --> F["④ Back-Channel Logout 广播<br/>查已登记 RP → 签发 logout_token<br/>→ Outbox + 异步线程池 POST（不阻塞登出响应）"]
    C --> G["302 post_logout_redirect_uri?state"]
    D --> G
    E --> G
    F --> H["异步模块：指数退避重试 + 每次写 slo_broadcast(L2)<br/>超限 → Outbox 死信状态位 + P1 告警 + 人工处置"]
    B --> I["audit logout(L1) + slo_broadcast(L2) 全量留痕"]
    G --> J["判定对齐 D-4：中心侧即时失效 + 网关/RP 双通道<br/>+ AT ≤15min 自然过期兜底；不承诺离线 RP 原子即刻拒绝"]
```

> ①②③ 在登出响应返回前**同步完成**；④ 因涉及外部 RP、可能超时/不可达，**异步化且不阻塞用户登出响应**。Front-Channel iframe 降级为兜底（第三方 Cookie 禁用趋势下不可靠）。

### 7.2 logout_token 结构（OIDC Back-Channel Logout 1.0）

```json
{
  "iss": "https://auth.{env}.example.com",
  "aud": "portal-spa",
  "iat": 1732190042,
  "exp": 1732190162,
  "jti": "lo-9f3c1e7a",
  "events": { "http://schemas.openid.net/event/backchannel-logout": {} },
  "sid": "sso-sid-7b1c",
  "sub": "u-88213",
  "tid": "t-1001"
}
```
- 用当前 ACTIVE kid 签名（AT / id_token / logout_token 可用不同密钥隔离影响面【待确认】）；RP 校验 `iss/aud/events/iat(防重放)/jti(去重)/exp/sid`；`tid` 为**本期私有扩展声明**（非标准，供 RP 按租户维护登出集合），契约文档显式标注。
- RP 侧用 `sid/sub` 写本地登出集合，**TTL = AT 剩余寿命**；不回连认证中心。

### 7.3 广播登记、重试与告警（**无重型 MQ，Outbox + 线程池 + Pub/Sub**）

| 项 | 落地 |
|---|---|
| 登记表 | `oidc_client.backchannel_logout_uri` + `session_required` + 启用状态；变更写 L2 `client_register_change`；URI 必须 https + 精确登记【待确认校验规则】 |
| 投递 | 登出领域事件 → `Outbox` 表（与登出业务同本地事务）→ 有界异步线程池逐 RP POST `logout_token=<JWT>`；**重试队列用 Redis `slo:retry` LIST 或 STREAM**（与数据侧定稿一致【待确认选型】）+ 定时投递器（§12.1），Outbox 为可靠性来源；**跨实例**用 Redis 7 Pub/Sub 广播「有待投递 Outbox」信号，各实例竞争扫描（幂等按 `event_id`），Pub/Sub **只作触发不作可靠通道** |
| 超时 | 单次连接 ≤1s / 读取 ≤2s【待确认】；**总广播预算不阻塞 `/connect/logout` 响应** |
| 重试 / 退避 | 指数退避 1→2→4→8→16s + 抖动，最大 5 次【待确认】；每次尝试写 `slo_broadcast`(L2：`rp_id/result/latency_ms/attempt/trace_id`)；重试携带同一 `jti`，RP 按 `jti` 去重幂等 |
| 超限 | Outbox 记录置 `DEAD` 死信状态位（**不是 MQ DLQ**）+ **P1 高优告警** + 人工处置台；广播失败率超阈值【待确认】额外告警 |
| 告警联动 | 广播失败、Redis 降级、**风控拦截 100% 产生可查询告警**（告警查询能力见 §4.6「风控」契约补充端点 `GET /api/v1/admin/risk-alerts` / `POST /api/v1/admin/risk-alerts/{id}/ack`） |

### 7.4 D-4 判定视角落地（逐句映射，**不得承诺不可达指标**）

| 定稿判定句要素 | 后端落地 | 明确不承诺 |
|---|---|---|
| 中心侧 SSO 会话与 RT 家族**即时失效** | ①②③ 同步完成；按 sid 批量吊销**全部**家族；`logout`(L1) + `token_revoke`(L1) | — |
| **所有经网关的新请求下一次校验即被拒绝** | 网关 `JtiBlacklistGatewayFilter` 实时 `EXISTS` 共享 Redis 7，无本地正缓存 → 401 `AUTH_TOKEN_REVOKED` | 「中心抖动即全站 401」式强一致 —— 由 Redis 故障 fail-open 降级规避 |
| RP 侧 `logout_token` `sid/sub` 本地短期登出集合 | RP 维护集合，TTL = AT 剩余寿命；**不要求 RP 回连认证中心应用** | **离线 / 未收到广播的 RP 原子即刻拒绝**、**所有 RP 状态强一致** |
| 兜底四件套 | ① AT ≤15min 自然过期 ② RT 家族已吊销无法续期 ③ 广播失败重试 + 告警 ④ 全量审计（`logout` L1 + `slo_broadcast` L2） | — |
| 观测项 | 指标 `slo_propagation_seconds`（登出 → 最后一个 RP 停止接受旧 AT），目标 ≤ AT 剩余寿命、最坏 ≤15min；**仅观测，不作通过判定** | 把观测项写成验收红线 |
| **B2 抽检口径（附录 B-3）** | 对**每一个**已登记 RP 各抽一条登出后携带旧 AT 的请求，断言下一次校验返回 401；并断言该 sid 下**任一** RT 家族均不可再换发新 AT；前提 RP 在线且广播送达 | — |

**失败兜底**：Redis 7 不可用 → 黑名单写请求本地落盘 + Outbox 补偿回放 + 告警，请求 fail-open 依赖 AT 自然过期；异步线程池饱和 → Outbox 持久化不丢、补偿扫描补投；RP 全不可达 → 死信状态位 + P1 告警，**不阻塞用户登出**。

---

## 8. JWKS 密钥轮换服务（**含 SAS 内存 JWK 陷阱与 M1 重启演练**）

### 8.1 ★ 首要硬门槛：签名密钥持久化（定稿 §13.5① / 架构卷 R3）

> **SAS 默认启动时内存生成 JWK，重启即换密钥 → 全量 Token 失效。** 这是「开箱即用」最易踩的坑。

| 项 | 落地 |
|---|---|
| 问题 | 默认 `ImmutableJWKSet` / 内存 `RSAKey` 随进程生成，认证中心滚动重启后 `kid` 与公钥全变 → 存量 AT / id_token 全部验签失败、JWKS 缓存失效、全站 401 |
| 方案 | 自定义 `JWKSource<SecurityContext>` + `JwtEncoder`，从 **KMS/Vault** 按 `jwk.kms-key-id` 加载**固定版本化密钥对**；私钥不出 KMS、不入库、不入代码库、不进日志；`kid` 绑定密钥版本；资源服务器仅拉公钥 |
| **M1 验收硬门槛（架构卷 §9.4 / R3）** | **含重启演练**：① 记录重启前 `/.well-known/jwks.json` 的 `kid` 与公钥；② 滚动重启认证中心全部副本；③ 断言 `kid` 不变、公钥一致、重启前签发的 AT / id_token **仍可本地验签通过**、存量 RT 仍可刷新；④ 演练失败**不得进入 M2** |
| 监控 | `kid` 变更告警（非计划变更视为 P0）、KMS 不可达告警、密钥临近过期告警 |

### 8.2 常规 / 紧急双路径流程表（同一端点、原因码区分，R-05）

| 步骤 | `reason=ROUTINE`（常规，零中断；架构卷 §4.7 四步） | `reason=EMERGENCY`（泄漏，允许中断） |
|---|---|---|
| 1 | 取全局互斥锁 `lock:key:rotate`（防并发双主密钥）；生成新密钥对 `new_kid` | 同左，立即生成并抢占 ACTIVE |
| 2 | **① 先把新公钥发布到 JWKS（双 kid 并存）** | **立即从 JWKS 下线 old 公钥**（不等重叠期） |
| 3 | **② 切换签发使用 new kid**；新令牌一律用新 kid；**③ 旧公钥保留至「旧 AT 最长寿命 + 缓冲」**（重叠期 ≤15min + 时钟偏移余量【待确认具体分钟数】），期间旧 kid 签发的未过期 AT **正常通过校验**，在线会话不中断 | 查出所有 `old kid` 签发且未过期的 AT → **批量写 jti 黑名单**（TTL = 剩余寿命），由网关统一消费 |
| 4 | **④ 重叠期结束 → 旧公钥下线**；此时旧 AT 已自然过期，**无需黑名单亦不影响在线用户** | **按 `sid(+sub+tid)` 吊销关联的全部 RT 家族** → 强制重认证 |
| 5 | 全程 `key_rotate`(L1, result=success, reason=ROUTINE) + 优雅期长度纳入监控告警 | **P0 高优告警** + `key_rotate`(L1, reason=EMERGENCY) + L2 `force_logout`；**明确允许会话中断、不承诺零中断** |
| 6 | 旧密钥归档 `RETIRED`，私钥引用保留【待确认留存】 | 旧密钥标记 `REVOKED`、私钥引用吊销；后续 logout_token / 广播用 new kid |
| 7 | 广播 `jwks.refresh` 领域事件（Redis Pub/Sub）触发各单元/RP **刷新本地 JWKS 缓存** | 同左 + **网关 jti 黑名单实时兜底**「RP 仍缓存旧公钥」的窗口 |

```mermaid
flowchart LR
    R["POST /api/v1/admin/keys/rotate（§4.6 契约补充端点）<br/>{reason} + R3 二次确认"] --> C{"原因码校验<br/>未知 → 422 fail-closed"}
    C -->|ROUTINE| A1["① 新公钥发布 JWKS（双 kid 并存）"] --> A2["② 切签发到新 kid<br/>③ 旧公钥保留 重叠期≤15min+偏移<br/>旧 AT 正常验签·零中断"] --> A3["④ 重叠期结束旧公钥下线<br/>无需黑名单"] --> A4["key_rotate 审计 + 优雅期告警"]
    C -->|EMERGENCY| B1["旧公钥立即下线"] --> B2["相关 AT 写 jti 黑名单"] --> B3["按 sid 吊销全部 RT 家族·强制重认证"] --> B4["P0 告警 + key_rotate + force_logout<br/>允许会话中断"]
```

### 8.3 kid 管理与消费端降级

| 项 | 设计 |
|---|---|
| 逻辑字段 | `signing_key(kid, alg[RS256 RSA-2048 / ES256], status[ACTIVE\|OVERLAP\|RETIRED\|REVOKED], created_at, activated_at, retired_at, reason, public_jwk, key_ref)`；无私钥明文 |
| JWKS 端点 | 仅暴露 `ACTIVE + OVERLAP` 公钥；`RETIRING` 重叠期内仍暴露；`RETIRED/REVOKED` 不下发 |
| **消费端未知 kid** | 网关/资源服务器遇未知 `kid` → **触发强制刷新 JWKS**；**刷新失败沿用上一版缓存 + 告警**（架构卷 §4.7 降级口径，不直接全站拒绝） |
| 原因码 fail-closed | 未知 `reason` → 422 且**不做任何轮换**；`EMERGENCY` 缺 R3 二次确认 → 403；操作人 / `old_kid→new_kid` / 二次确认令牌全程留痕 |
| 审计 | 两种模式共用 `key_rotate`(L1)；`reason` 与 kid 写入审计扩展字段（**不拆 L1 分母**）；紧急路径另产 L2 `force_logout` |
| 并发 | 全局锁 `lock:key:rotate`；常规轮换期间 `/oauth2/token` 仍可用 ACTIVE kid 签发，不中断签发 |
| 本期不做 | JWE 加密（HTTPS 已足够，列可选增强【待确认】） |

---

## 9. 多租户隔离落地（**四维隔离，架构卷 §5 定稿**）

### 9.1 过滤器 / 拦截器链（顺序即强制点）

```mermaid
flowchart LR
    REQ["请求进入"] --> F1["① TraceIdFilter（网关）<br/>生成/透传 trace_id → MDC / Reactor Context"]
    F1 --> F2["② TenantHeaderGuard（网关·强制点）<br/>客户端自定义租户头【排除出 TenantContext 构造链】<br/>仅可作展示层提示 → 检测到伪造记 L2 告警 + 指标"]
    F2 --> F3["③ JwtAuthenticationFilter<br/>本地验签（JWKS 缓存，不回连认证中心）<br/>从【签名 tid 声明】取唯一租户凭据"]
    F3 --> F4["④ TenantContext + 三重一致性校验<br/>Token.tid == 上下文 tid == 资源 owner tid<br/>tid 格式/存在/租户状态；空或非法 → fail-closed"]
    F4 --> F5["⑤ scope 按 tenant_tier 裁剪<br/>权限按 tid+sub 实时查询（AT 不放角色）"]
    F5 --> F6["⑥ MyBatis-Plus TenantLineInnerInterceptor<br/>所有 SELECT/INSERT/UPDATE/DELETE 自动注入<br/>WHERE tenant_id = :current；禁裸 SQL 绕过"]
    F6 --> F7["⑦ 用例层对象级归属：owner + tid 双重校验<br/>@PreAuthorize RBAC + scope；R2 严格本租户"]
    F7 --> OK["返回本租户数据"]
    F4 -.->|任一失败| DENY["跨租户 → 404 NOT_FOUND（防存在性探测）<br/>同租户内权限不足 → 403 AUTH_FORBIDDEN<br/>上下文缺失 → 400 TENANT_CONTEXT_INVALID<br/>+ L2 告警；他租户数据条数=0"]
    F6 -.->|TenantContext 缺失| DENY
```

### 9.2 四维隔离落地表

| 维度 | 定稿方案 | 后端落地 |
|---|---|---|
| **数据** | 共享库 + 共享表 + **`tenant_id` 行级隔离** | MyBatis-Plus 拦截器自动注入 `WHERE tenant_id = :current`（**字段名由 `tid` 改为 `tenant_id`，对齐 data-engineer DDL**）；**禁止裸 SQL 绕过**；唯一索引、联合查询、分页、导出强制带 tid；**CI 静态扫描检查漏加 tid**（§3.3，架构卷 R4「影响最严重」）；慢查询按 tid 打标 |
| **缓存** | Redis key 强制前缀 **`tenant:{tid}:...`** | 会话、RT 家族、**SidIndex**、jti 黑名单、限流计数、验证码、幂等键、刷新快照统一前缀（v1.0 的 `sso:{tid}:` 作废）；**禁止由客户端输入拼接 key**；跨租户共享对象须显式白名单 |
| **Token** | AT 携带签名 `tid` | 网关/资源服务器强制 `Token.tid == 上下文 tid == 资源 owner tid` **三重一致性校验**；**不接受任何客户端请求头覆盖**（客户端头仅展示层提示）；scope 按 `tenant_tier` 裁剪；AT 不放角色 |
| **租户识别与切换** | 登录时按子域 / 登录页 / 邀请码识别 → 写入 SSO 会话与 Token.tid | 扩展点⑤（§2.4）；网关按 Host 做路由与品牌展示但鉴权只认 Token.tid；单用户多租户由 membership 决定可切换列表；**切换租户 = 重新授权换发新 Token，不原地改声明，需重新鉴权/风控，禁止静默跨租户**（示例 C） |

### 9.3 越权防护与 fail-closed 清单

| 项 | 落地 |
|---|---|
| 水平越权 | 每个对象访问做 **`owner + tid` 双重归属校验**；ID 用**不可枚举 ID（UUID/雪花）**降低 IDOR，但**不依赖不可枚举性作为唯一防线** |
| 垂直越权 | RBAC + scope 双重校验；平台管理员（R3）与租户管理员（R2）权限严格分离，管理端接口单独鉴权；R2 **不可读明文密码、不可改平台级策略** |
| **跨租户** | **返回 404 `NOT_FOUND` 而非 403**，防资源存在性探测（用例层主动抛 `ResourceNotFoundException`，不先判 403） |
| 即时生效 | 租户停用 / 成员移除 → 依赖短 AT + **按 sid 批量吊销 RT 家族** + 权限实时查询，不依赖长时效 Token 内角色 |
| R3 边界 | 可跨租户做**元数据与策略级**管理；不可读用户明文凭据；敏感操作（密钥紧急轮换、策略变更、凭据停用、告警闭环）**二次确认 + 留痕** |
| fail-closed 清单 | 无 tid / 格式非法 / 三重不一致 / 租户停用 / 客户端头伪造 / 缓存 key 缺 tid / 网关可信上下文缺失 / TenantContext 为空 → **拒绝 + 告警**，绝不降级放行 |
| 越权验收用例 | 伪造 `X-Tenant-Id: t-9999`（示例 B）→ 头被排除出上下文 + 取签名 tid + 404 + 返回他租户数据条数 = **0**；纳入每个 Epic 的 Given/When/Then（基线 RK-03） |
| 本期不做 | 每租户独立库（架构卷 §10.1 否决：连接/备份/升级/迁移成本随租户数线性爆炸）；每租户独立签名密钥 |

---

## 10. 安全与风控执行

### 10.1 密码存储与策略

| 项 | 选型 / 落地 | 被否决备选及理由 |
|---|---|---|
| 密码哈希 | **Argon2id**（`Argon2PasswordEncoder`；m=19MiB / t=2 / p=1 为 OWASP 建议假设【待确认】；参数须结合登录 P95 ≤800ms【待确认】压测与等保口径冻结）。架构卷 §7.1 允许「Argon2id 或 bcrypt(cost≥10)」 | ① **bcrypt($2a$, cost≥10)**：架构卷允许的次选，无内存硬度、GPU/ASIC 抗性弱于 Argon2id，本期不主选但保留为兼容 fallback。② SHA-256/512 加盐 / MD5 / 可逆加密：快速哈希或可逆，否决。③ PBKDF2：内存硬度不足，仅作等保/信创指定时合规 fallback【待确认】。④ 明文/加密存储：违反基线，否决 |
| 存储纪律 | 只存 hash；密码永不进日志/审计/响应/异常；`/api/v1/me`、成员列表、审计均不含密码字段 |
| 密码策略（US-03） | 长度优先 + 复杂度/历史次数【待确认】；初始凭据由 R2/R3 开通时生成**一次性随机密码** + `must_change_password=true`；首次登录在**认证中心托管登录页**强制改密，改密成功前不签发正常 AT（仅受限会话）；`password_change`(L1) 审计 |
| 改密 / 重置后全失效 | 复用 §7 ①②③：销毁全部 SSO 会话 + **按 sid 批量吊销全部 RT 家族** + 相关 AT 写 jti 黑名单 |

### 10.2 四级限流（算法 + 阈值【待确认】+ 归属）

| 级 | 维度 / Redis 7 Key | 算法 | 假设阈值【待确认，给前提】 | 命中动作 | 主要归属端点 |
|---|---|---|---|---|---|
| 账号 | `tenant:{tid}:rl:acct:{H(sub)}` | Lua 原子滑动窗口（失败计数） | 连续失败 5 次 / 15min → 临时锁定 15min【待确认，前提：登录峰值 200 QPS】 | 统一文案 + `login_fail(result=rate_limited)` + 锁定 + 告警 | 托管登录页提交、找回/重置 |
| IP | `rl:ip:{ip}` | SCG `RequestRateLimiter`（Redis 令牌桶） | 100 次/min【待确认，前提：单 IP 正常用户 <5 次/min】 | 429 `RATE_LIMITED` + `Retry-After` + 告警；`X-Forwarded-For` 只信**可信代理链**（防伪造头绕过） | 全部公网端点 |
| 租户 | `tenant:{tid}:rl:tenant` | Lua 令牌桶 | 单租户登录 50 QPS / 业务 2000 QPS 内配额【待确认，前提：500 租户均摊】 | 限该租户、不拖垮全站 + 告警 | 全部带 tid 端点 |
| 全局 | `rl:global` | SCG 令牌桶 | 认证 200 QPS 登录 / 业务 2000 QPS【待确认，沿用基线 §3】 | 保护认证中心总容量 + 告警 | 全部 |

- **四级串联**：任一级命中即拒；每级独立计数、独立告警、**风控拦截 100% 产生可查询告警**（写告警记录 + L2 + 指标）。
- **账号锁定 / 解锁**：`ACTIVE → LOCKED_TEMP（自动到期）/ LOCKED_ADMIN（R2 本租户 / R3 解锁）`；解锁留痕；锁定原因**不对外泄露**（防枚举）。
- **风险触发式验证码**（架构卷 §7.1 / §4.8 `captcha.trigger=adaptive`）：按风险分自适应触发【待确认阈值】；验证码校验走 Redis 7，超时/次数限制。
- **Redis 7 故障时**：限流降级为单机 Guava 令牌桶兜底【待确认是否启用】+ 立即告警，**不全放行也不 fail-closed 全拒**（避免全站 401），具体策略回传主理人裁决。

### 10.3 防枚举 / CSRF / XSS / 重放 / 越权 / 注入

| 面 | 对策 |
|---|---|
| **防账号枚举** | 登录/找回/注册（本期 Won't 但契约保留）统一错误文案 + 统一 HTTP 状态 + 统一错误体 + **恒定响应时序**（账号不存在也执行一次等价 Argon2id 校验）；真实原因仅写审计 `result`；`forgot` 恒定 202；`/oauth2/revoke` 恒定 200；**禁止回显账号是否存在/堆栈/Token/密码/内部主机名** |
| CSRF | 授权码 `state` 绑定、`nonce` 绑定 id_token、PKCE（public client 无 secret）、SSO `sid` Cookie 的 `__Host-` 前缀 + RT Cookie 的 `Path=/oauth2/token` 收敛 + `SameSite=Lax`、Origin/自定义头校验、**登出与管理端点 CSRF Token** |
| XSS | 后端配合：不设置任何可被脚本读取的认证 Cookie；**安全响应头由网关统一注入**（HSTS / CSP / `X-Content-Type-Options: nosniff` / `Referrer-Policy: no-referrer` / `Permissions-Policy`）；输出编码、不回显未净化输入；CSP 具体值 / Trusted Types / SRI / DOMPurify **属前端成员职责**【不越界】 |
| **CORS** | **网关统一处理**：精确 origin 白名单（来自 `allowed_origins`）、禁 `*`、Allow-Credentials 时回显具体 origin、仅放行必要方法与头、预检缓存；**后端不下放 CORS**；B2 下 `/oauth2/token` 必须 `Allow-Credentials: false` |
| 重放 | PKCE S256、一次性 code、`state`/`nonce`/`jti`、RT reuse detection、logout_token `jti`/`iat` 去重、时间戳与时钟容忍【待确认】、写操作幂等键 |
| 越权 | §9 全链；水平 `owner+tid`、垂直 RBAC+scope、跨租户 **404**、不可枚举 ID 不作唯一防线 |
| 注入 / SSRF / 供应链 | 参数化查询与 ORM（禁裸 SQL）、输入校验、依赖 SCA/SAST/DAST、镜像扫描；**SSRF 主要面向后续 AI 工具调用，本期在边界层预留出网白名单要求**（§13） |

### 10.4 密钥与凭据管理

| 凭据 | 存储 | 回显 | 停用 / 轮换 |
|---|---|---|---|
| 用户密码 | Argon2id hash | 永不回显 | 改密即按 sid 失效全部会话 |
| RP `client_secret` | **hash 存储**（多版本 + `secret_id`） | **仅创建/轮换响应一次性明文返回**，之后任何 GET 恒脱敏 | 支持重叠期多版本；`disable` 后 SAS client 认证失败 → `AUTH_INVALID_CLIENT`，**应用无法授权**（US-27）；轮换/停用写 L2 `client_register_change`（端点见 §4.6「应用注册与凭据」契约补充端点） |
| 签名私钥 | **KMS/Vault 版本化引用**，不入库/不进代码库/不进日志 | 永不回显 | §8 双路径轮换 + **M1 重启演练** |
| 找回 `reset_token` | 仅存 hash | 一次性链接（原子校验） | TTL【待确认】+ 次数限制 + 用后即焚 |
| 传输 | TLS 1.2+（HSTS）【证书/域名待确认，DevOps】；内部服务 mTLS【待确认】 | — | 配置/凭据不落 Git，CI secret 扫描 |

---

## 11. 统一错误码、幂等、事务与审计兜底

### 11.1 统一错误体与错误码

见 **§4.4**（统一错误体 `{code, message, trace_id, details?}` + 错误码表 + 全局异常处理器 + **跨租户 404**）。要点复述：可区分 `AUTH_UNAUTHORIZED`(401 未授权) / `AUTH_TOKEN_EXPIRED`(401 过期) / `AUTH_TOKEN_REVOKED`(401 已吊销) / `AUTH_FORBIDDEN`(403 同租户内无权限) / `NOT_FOUND`(**404 跨租户**)；OIDC 端点收敛为 `error` 规范；禁止回显敏感信息。

### 11.2 幂等键与去重存储

| 项 | 设计 |
|---|---|
| 键 | `Idempotency-Key` 请求头；**涉及资金、订单、消息发送的接口必做**——本期无资金/订单，但「消息发送」（找回邮件、邀请、SLO 广播）与全部 POST 写操作强制 |
| 存储 | Redis 7 `tenant:{tid}:idem:{service}:{principal}:{key}` = `{status: PROCESSING\|COMPLETED, params_hash, response_snapshot, ts}`，Lua 原子 `SETNX`；TTL 24h【待确认】 |
| 语义 | 同键 + 同 `params_hash` → 返回首次快照（不重复副作用）；同键 + 不同参 → 409 `IDEMPOTENCY_CONFLICT`；`PROCESSING` → 409/202 + `Retry-After` |
| 天然幂等 | `PUT` 全量覆盖、code / reset_token / logout_token `jti` 一次性、jti 黑名单 `SET`、家族吊销 / 凭据停用状态机、`GET` 只读 |
| 覆盖 | §4 各表「幂等键」列逐条标注；网关 `IdempotencyInterceptor` 统一拦截；写操作未带键且非天然幂等 → 422 `PARAM_INVALID`（防重复副作用）【待确认是否强制拒绝或自动补键】 |

### 11.3 事务边界与一致性

| 项 | 设计 |
|---|---|
| 本地事务 | `@Transactional` 边界在 **application 层用例方法**（非 controller / repository）；**事务内禁止远程调用**（邮件、HTTP 广播、Redis 黑名单写、Pub/Sub 发布不放进 DB 事务）；领域事件用 `@TransactionalEventListener(AFTER_COMMIT)` 发布，避免提交前副作用 |
| **跨模块一致性（无重型 MQ）** | **Outbox 模式**：业务数据 + 待发事件**同一本地事务**落 MySQL 8 Outbox 表 → 异步线程池扫描投递 → Redis Pub/Sub 只作跨实例「有新待办」触发信号；覆盖 SLO 广播、审计补偿、邀请/找回邮件、JWKS 刷新广播。**不引入 XA / Seata / 消息集群**（定稿口径） |
| Redis ↔ MySQL 一致性 | **吊销类**（登出/重放/紧急轮换）：**先写 Redis 7 令实时拦截立即生效**（「下一次校验即失败」优先），再异步持久化；DB 写失败 → Outbox 补偿重放 + 告警。**签发类**（RT 家族创建）：先 MySQL 8 持久化（RPO ≤5min【待确认】）再写 Redis 缓存；**是否需 DB 双写 RT 状态【待确认】** |
| 并发控制 | RT 轮换 = Redis 锁 + `ISSUED→USED` CAS + 结果快照；密钥轮换 = 全局锁 `lock:key:rotate`；`client_id` 唯一约束；限流 = Lua 原子 |
| 一致性级别 | 认证/吊销判定 = **强一致（共享 Redis 7 实时）**；跨模块副作用 = **最终一致（Outbox + 重试，可查可告警）** |

### 11.4 审计写入失败**不得静默丢弃**（基线硬约束，架构卷 §7.3「异步旁路 + 重试与告警」）

```
业务用例 → audit-client → 审计模块（独立审计库 append-only）
                │
                └─ 失败（网络/库不可用/线程池饱和/超时）
                     ① 本地磁盘落盘：append-only JSON（已脱敏，含 ts/actor/tid/action/result/ip/ua/trace_id + event_id）
                     ② 写 MySQL 8 Outbox 补偿表（与业务事务同落库）
                     ③ 立即告警（审计降级 P1）+ 指标 audit_write_degraded_total + 响应打降级标记
                     ④ 业务请求可继续（不把合规写入失败变成 5xx 打断登录），但**绝不吞异常**
                     ⑤ 异步任务模块恢复后按 event_id 幂等重放、去重；成功写 L2 记录
                     ⑥ 定时任务校验「L1 10 类齐全性」，缺失类告警（覆盖率 100% 举证）
```
- **Outbox 投递语义（主理人裁决保留）**：审计 Outbox + **at-least-once（至少一次投递）** + **幂等**（按 `event_id` 去重）+ 本地磁盘落盘 + 告警 + 补偿回放，六件套齐全；at-least-once 必然可能重复投递，故**消费端幂等是硬前提**，重复事件按 `event_id` 去重后不进 L1 分母、不重复计数。
- **明确禁止**：`try-catch` 吞异常、仅 `log.warn`、丢弃事件、失败不计数。
- **L1 分母唯一性**：只数 10 类（`login_success/login_fail/logout/token_issue/token_refresh/token_revoke/password_change/tenant_switch/member_role_change/key_rotate`）；成功/失败/限流/重放由 `result`（`success|fail|rate_limited|risk_reuse_detected`）承载，**不拆新类型**；`rt_reuse_detected` 作为 `token_refresh` 的 `result` 值不独立成事件。L2（`slo_broadcast`、`client_register_change`、`password_reset`、`force_logout`、`tenant_config_change`、`account_register`（若 Q-04 改判）、`mfa_*`、审计导出、审计降级）落库可检索但**不进 L1 分母**。
- 字段 `ts/actor/tid/action/result/ip/ua/trace_id`（架构卷 §7.1 另含 `risk_flags`）；`audit-client` 内置脱敏器，**不含明文密码 / 完整 Token / 完整手机号证件号**；可按 `tid + trace_id` 检索。
- 审计**独立库**（append-only，可选 WORM / 哈希链防篡改【待确认】）、与业务库权限分离、业务账号无删除权限；按 `tid` 标记；R2 查询**仅本租户**；留存 ≥180 天【待确认】。

### 11.5 **审计写入失败处置分流：登录链路 fail-open vs 高危管理操作 fail-closed（主理人裁决并存）**

> 主理人裁决：Redis 故障 **fail-open + 告警 + 本地落盘补偿**（§6.5 / RK-B02，登录链路可用性优先）与「**高危管理操作须同步确认审计落库，失败阻断该操作本身**」**两者并存**，分别写进验收用例，不得互相覆盖。

| 分流 | 适用范围 | 审计写入策略 | 失败时动作 | 一致性取舍 |
|---|---|---|---|---|
| **A · 可用性优先（fail-open）** | **登录链路**：`login_success/fail`、`token_issue`、`token_refresh`、`/oauth2/token`、静默认证、找回发起 | 异步旁路（§11.4）+ 本地落盘 + Outbox + 告警 + 幂等重放 | **不因审计/Redis 故障把登录变 5xx**，请求继续；绝不吞异常，降级标记 + 补偿回放 + L1 齐全性校验 | 最终一致，靠 Outbox 与覆盖率举证兜底 |
| **B · 合规优先（fail-closed，阻断自身）** | **高危管理操作**：`key_rotate`（US-36）、`member_role_change`（US-13）、`token_revoke`、风控/限流**策略变更**（US-14）、凭据停用/轮换（US-27）、租户配置变更 | **同步审计**：审计记录与业务状态变更在**同一本地事务**落独立审计库（或同事务 Outbox 且投递前不得返回成功），操作返回前**必须确认审计已落库** | **审计落库失败 → 阻断该操作本身**：业务事务回滚、返回 5xx `INTERNAL_ERROR`（统一错误体，不含堆栈/主机名）、不产生任何副作用、立即 P1 告警；**不允许「操作成功但审计缺失」** | 强一致（该类操作宁可失败也不留无痕变更） |

- **B 类「同步确认」落点**：application 层用例方法上 `@Transactional`，`audit-client` 的 `recordMandatory(...)` 与业务写操作共享事务；`recordMandatory` 抛异常即触发回滚，由全局异常处理器（§4.4）转 5xx + `trace_id`。**与 §11.3「事务内禁止远程调用」不冲突**：审计库写入是本地 JDBC 事务，不是邮件/HTTP 广播等远程副作用。
- **与 A 类并存**：A 类用 `recordAsync(...)`（`AFTER_COMMIT` 旁路），B 类用 `recordMandatory(...)`（同事务），两种 API 明确区分，CI 静态检查高危端点必须调用 `recordMandatory`【待确认是否启用】。
- **验收用例（分别举证，Given/When/Then）**：
  - **A 类用例**：模拟 Redis 7 不可用 + 审计库短暂抖动 → 登录仍返回 200、Token 正常签发；断言本地磁盘有脱敏事件、Outbox 有 `PENDING` 记录、恢复后按 `event_id` 幂等重放、L1 10 类齐全性校验通过、无重复事件。
  - **B 类用例**：模拟审计库写入失败 → 调用 `POST /api/v1/admin/keys/rotate`、`PATCH /api/v1/tenants/{tid}/members/{uid}/role`、`PUT /api/v1/admin/risk-policies` → **断言操作返回失败、密钥 `kid` 未切换 / 角色未变更 / 策略未生效（业务事务已回滚）**、审计与业务均无残留副作用、P1 告警已产生；恢复后重试成功且审计与业务状态一致。
  - **回归用例**：`key_rotate` 正常路径仍产生 `key_rotate`(L1, result=success) 并满足 §8 M1 重启演练门禁，不受分流影响。

---

## 12. 异步、第三方集成、限流存储与可观测（**无重型 MQ 定稿口径**）

### 12.1 异步机制与可靠性论证（FINAL · 主理人裁决：本期轻量起步，RabbitMQ 演进触发）

> **本期投递通道全家桶（定稿）**：**Outbox 表 + 定时投递器 / Spring 领域事件 + 异步线程池 / Redis Pub/Sub / Redis `slo:retry` LIST 或 STREAM**。不引入任何独立 MQ broker。

| 层 | 定稿机制 | 作用 | **可靠性边界** |
|---|---|---|---|
| 触发 | Spring **领域事件**（`@TransactionalEventListener(AFTER_COMMIT)`） | 业务提交后发布「待办」语义 | 进程内，重启即丢 → **必须配 Outbox** |
| 持久化 | **MySQL 8.0 Outbox 表**（与业务同本地事务） | 事件 `event_id / type / payload / status[PENDING|DONE|DEAD] / attempt / next_retry_at` | **可靠性的真正来源**；实例重启后可扫描补投 |
| **定时投递器** | 各实例**定时扫描 Outbox `PENDING` 且 `next_retry_at <= now`**（配合分布式锁/分片避免重复投递），按 `event_id` 幂等 | Outbox 的**主动补偿投递**，不依赖内存事件是否触发 | 扫描周期 / 批量【待确认】；即使 Pub/Sub 信号丢失也能补投，是重启后恢复的主力 |
| 执行 | **有界 `ThreadPoolTaskExecutor`**（有界队列 + 明确拒绝策略 + 优雅关闭） | 邮件、SLO 广播 POST、JWKS 刷新通知、审计补偿 | 饱和/重启丢内存任务 → 靠 Outbox 扫描补偿，**不允许直接丢弃** |
| 跨实例 | **Redis 7 Pub/Sub** | 广播「某 Outbox 批次待处理 / JWKS 已轮换 / 黑名单补偿」信号，各实例竞争扫描（按 `event_id` 幂等） | **Pub/Sub 不持久化、订阅者离线即丢消息** → **仅作触发，绝不作可靠投递通道**；定时投递器兜底 |
| **SLO 重试队列** | **Redis `slo:retry` LIST 或 STREAM**（与数据侧定稿一致【待确认选型】） | SLO Back-Channel 广播重试的即时排队（指数退避 + 抖动、最大次数、死信状态位） | Redis LIST/STREAM 非持久化强保证 → **与 Outbox 双写，Outbox 为可靠性来源**；Redis 故障本地落盘 + 告警 |
| 检索 | MySQL 8.0 索引（审计库按 `tid + trace_id + action + ts`） | 审计查询与导出 | 本期**不建 ES / OpenSearch**（定稿否决） |

> **专业提示**：单靠「领域事件 + 线程池 + Pub/Sub」无法满足基线「审计写入失败不得静默丢弃」与 RPO ≤5min【待确认】——三者都是**内存态/非持久化**通道。本卷补充 **Outbox 持久化表 + 定时投递器 + 补偿扫描 + 本地磁盘落盘**作为可靠性兜底，这是在**不引入重型 MQ** 前提下满足硬约束的必要组合，不违背定稿（Outbox 只是 MySQL 8.0 本地表，不是 Kafka/RabbitMQ/ES 集群）。
>
> **RabbitMQ = 演进触发项（非本期主选，主理人裁决）**：**触发条件**——① 审计事件量或 SLO 广播量增长到「定时投递 / Redis Pub/Sub」无法承载；② 需延迟队列 / 死信精细化治理 / 优先级队列。满足其一且经主理人裁决后，方可引入独立 broker（架构卷 §10.3）。**重试 / 指数退避 / 抖动 / 最大次数 / `DEAD` 死信状态位 / P1 告警 / 幂等去重设计本期已全部就绪，演进时直接复用，不删除、不重做**。

### 12.2 异步场景表

| 场景 | 异步方案 | 重试 / 退避 | 补偿 | 一致性级别 |
|---|---|---|---|---|
| 找回 / 邀请邮件 | Outbox → 线程池 → `MailClient` 端口 | ≤3 次【待确认】+ 指数退避 + 抖动 | Outbox 积压 + `DEAD` 状态位 + 告警 + R2 人工介入 | 最终一致 |
| SLO Back-Channel 广播 | Outbox + Redis `slo:retry` LIST/STREAM → 定时投递器 / 线程池 POST（§7.3、§12.1） | ≤5 次【待确认】，1→2→4→8→16s + 抖动 | `DEAD` 死信状态位 + P1 告警 + 人工处置；网关 jti 黑名单 + AT 自然过期兜底 | 最终一致（不阻塞登出） |
| 审计写入补偿 | 本地落盘 + Outbox → 线程池幂等重放（§11.4） | 持续重放到成功【待确认上限】 | 磁盘队列 + 去重 + L1 齐全性校验任务 | 最终一致（**不静默丢弃**） |
| JWKS 强制刷新广播 | 轮换领域事件 → Redis Pub/Sub → 各单元刷新本地 JWKS 缓存 | ≤3 次【待确认】 | 定时刷新兜底；**未知 kid 触发强制刷新，刷新失败沿用缓存 + 告警**；紧急轮换由网关 jti 黑名单兜底 | 最终一致 |
| 限流计数 | Redis 7 Lua 原子，网关无状态 | — | Redis 故障单机兜底 + 告警 | 强一致（判定） |
| 指标 / 链路 / 日志 | Micrometer + OTel + Logback JSON（异步 appender） | — | 采集端拉取，缓冲队列 | 观测旁路 |

### 12.3 外部依赖治理表（**所有外部调用必须有超时、重试上限、降级路径，禁止裸调用**）

| 依赖 | 超时【待确认】 | 重试上限【待确认】 | 熔断 | 降级方案 | 成本记录 |
|---|---|---|---|---|---|
| 邮件通道（本期假设**邮箱**【待确认】，SMTP / 云邮件 API） | connect 1s / read 3s | 3 次 + 指数退避 | Resilience4j 失败率阈值【待确认】→ OPEN → 半开探测 | Outbox 积压 + 告警 + R2 人工介入；**登录/找回主流程不因邮件失败而失败** | 按 `tid + 通道` 计数（发送/失败量），计费口径【待确认】 |
| RP Back-Channel 端点（外部 HTTP） | connect 1s / read 2s | 5 次 + 退避 | 按 RP 维度熔断，避免单 RP 拖垮广播 | 死信状态位 + P1 告警；网关 jti 黑名单 + AT 自然过期兜底 | 按 `rp_id` 记录尝试/成功/失败次数与耗时 |
| KMS / Vault（私钥引用） | connect 1s / read 2s | 2 次 | 失败率熔断 | **启动期 fail-fast 拒绝启动**；运行期用已加载 ACTIVE 密钥句柄短时降级 + 高优告警，**不允许无密钥签发** | 调用次数 / 失败次数 |
| 共享 Redis 7 | connect/read【待确认】 | 1 次（不重试放大） | 快速失败 | 黑名单写 → 本地落盘 + Outbox 补偿；限流 → 单机兜底 + 告警；**fail-open 但告警**，绝不静默 | 命中率 / 降级次数指标 |
| MySQL 8.0（含 Outbox） | 连接/查询超时【待确认】 | 有限重试 | 快速失败 | Outbox 表兜底、定时投递器 + 补偿扫描补投 | 积压量 / 死信量指标 |
| 对象存储 S3 兼容 | connect 1s / read 5s【待确认】 | 2 次 | 失败率熔断 | 导出任务标记失败 + 告警，可重试生成；不阻塞主链路 | 按 `tid` 存储量 / 请求数 |
| ~~大模型 / AI 网关~~ | — | — | — | **本期零调用 = 最强降级**（§13）；未来接入套用同一笼子（架构卷 §7.4 分级超时/幂等重试/熔断/成本控制） | 本期无 |

### 12.4 指标采集、`trace_id` 贯穿与健康探针（US-34 / 基线 §7.9 两层埋点）

| 层 | 埋点 |
|---|---|
| 网关 | `http_server_requests`、`ratelimit_hit_total{level}`、`jti_blacklist_hit_total`、`tenant_header_forged_total`、JWKS 缓存命中率（目标 ≥99%【待确认】）、未知 kid 强制刷新次数、`trace_id` 生成/透传 |
| 认证中心 | `login_result_total{result}`、`token_issue_latency`（/token P95 ≤200ms【待确认】）、`token_refresh_total{result}`、`rt_family_reuse_total`、`sid_family_batch_revoke_total`、`slo_propagation_seconds`（观测项）、`key_rotate_total{reason}`、`kid_change_unplanned_total`（P0） |
| 业务后端 | 本地 JWT 校验 P99 ≤20ms【待确认】、`business_403_total{tid}`、`cross_tenant_404_total` |
| 审计 / 异步模块 | `audit_write_total{L1,L2}`、`audit_write_degraded_total`、`slo_broadcast_total{rp,result,attempt}`、`mail_send_total{result}`、`outbox_backlog`、`outbox_dead_total` |
| 链路 | OTel span 从网关 → 认证中心 → 用户租户中心 → 业务 → 审计；`trace_id` 同时写入 **JSON 日志字段 + 审计 `trace_id` 字段 + OTel trace**，三者可按 `tid + trace_id` 关联检索 |
| 分层纪律 | **前端 RUM 体验埋点**（成功率 / P95，前端成员）与**服务端结构化安全审计事件**（覆盖率 / 合规举证）分通道，避免重复采集与口径混淆；任何事件不得承载凭据原文 |
| 探针 | `liveness`：进程存活（不查外部依赖，避免依赖抖动误重启）；`readiness`：KMS / Redis 7 / MySQL 8.0 / 审计库 / ACTIVE 密钥 / 必需配置自检通过才 `UP`，未就绪实例不接流量（与 §3.3 fail-fast 一致）。指标与健康端点为 `INTERNAL`，不暴露公网（§4.7 INTERNAL 运维端点） |

---

## 13. 人机边界落地（基线 §5 / §9 + 架构卷 §7.4）

| 确定性职责（**模型绝不介入**） | 落地位置 |
|---|---|
| 身份校验、密码校验 | 认证中心托管登录页 + 用户与租户中心 Argon2id + `AuthenticationProvider`（fail-closed） |
| 令牌签发 / 校验 / 吊销 | SAS 1.3+ + `JwtEncoder` / `NimbusJwtDecoder` / 共享 Redis 7 jti 黑名单 / RT 家族 CAS / 按 sid 批量吊销 |
| 租户隔离判据 | 签名 `tid` 提取链 + 三重一致性 + MyBatis-Plus `tenant_id` 拦截器（§9），空上下文 fail-closed |
| 权限判定 | `@PreAuthorize` + 用例层 `owner + tid` 对象级归属 + `tid+sub` 实时权限查询 |
| 审计事实来源 | `audit-client` 结构化事件（§11.4），**模型输出不得作为审计事实、不得直接触发审计/权限/记账写入** |
| 记账 / 配额 / 敏感动作 | 确定性代码 + R3 二次确认 + 留痕；模型输出进入任何写操作前必须经确定性校验 |

**AI 网关边界（本期仅预留、零实装）**：
- 正式占位端点 `POST /api/v1/ai/invoke`、`GET /api/v1/ai/quota` 已列入 §4.3 契约表，标注「预留，后续迭代」；本期返回明确「未启用」错误，**零模型调用、零编排、零端点实装、零 LLM SDK 依赖**；`sso-ai-gateway-stub` 为空包，parent pom 依赖白名单不含任何模型客户端。
- 形态 = **后续迭代独立部署单元**（本期 `sso-ai-gateway (stub)` 空模块、零实现零依赖，保留 ✓），与认证中心/业务解耦；**不得直连用户库**；只消费 Token 校验/内省与配额服务；供应商密钥仅内部托管、**绝不下发前端**；工具调用统一代理 + 白名单 + 参数校验 + 出网白名单（SSRF 防护）；租户级配额与审计按 `tid` 归集。
- **演进触发条件**：基础工程验收通过 + 明确首个智能体场景与验收指标（基线 §9）；启用时不改动认证核心。
- 未来接入套用架构卷 §7.4 笼子：分级超时（连接 / 首 Token / 总时长）、流式心跳与断连检测、仅幂等错误重试 + 指数退避 + 熔断、配额 429 / 备用供应商降级、`max_tokens` 与租户预算成本控制。
- 与我的角色原则一致：**模型是最不可控的外部依赖**，本期「直接不接入」即最强降级。

---

## 14. 风险与【待确认】清单（**不另编工期，引用 M0~M5**）

### 14.1 后端风险表

| # | 风险 | 影响 | 缓解 | 关联里程碑 |
|---|---|---|---|---|
| RK-B01 | SAS 5 个自研扩展点与 SAS 版本升级耦合 | 升级即改扩展层 | 版本锁定 + **薄扩展层隔离**（`domain.port` 不依赖 SAS 具体类）+ 契约测试 + 升级前回归 | M1/M2 |
| **RK-B02** | **SAS 默认内存 JWK 未替换，重启即换密钥 → 全量 Token 失效** | 全站 401 | **KMS/Vault 版本化固定密钥** + **M1 验收硬门槛含重启演练**（§8.1）；kid 非计划变更 P0 告警 | **M1（硬门槛）** |
| RK-B03 | 共享 Redis 7 成为登出/限流/黑名单实时判定单点 | 抖动影响全站判定 | 主从/Cluster 高可用【待确认，DevOps】；故障 **fail-open + 告警 + 本地落盘补偿 + AT ≤15min 自然过期 + RT 家族已吊销**兜底，**绝不 fail-closed 全站 401**（对齐 D-4） | M3/M5 |
| RK-B04 | 紧急轮换下线旧公钥后，RP/网关本地 JWKS 缓存仍验过旧 AT | 旧 AT 短暂被接受 | **网关 jti 黑名单实时兜底** + `jwks.refresh` 强制刷新 + 刷新失败沿用缓存并告警（不直接全站拒绝） | M2 |
| RK-B05 | 同一 RT 瞬时并发刷新被误判为「旧 RT 复用」→ 误吊销整个家族 | 正常用户被强制登出 | 分布式锁 + `ISSUED→USED` CAS + `refresh_result` 短期快照 + 设备/时间窗区分（§6.3） | M2 |
| RK-B06 | **`tenant_id` 漏加导致跨租户越权（架构卷 R4「影响最严重」）** | 数据泄漏 | ORM 强制注入 + **CI 静态扫描** + 禁裸 SQL + `owner+tid` 双重校验 + **跨租户 404** + 越权测试矩阵 | **M3** |
| RK-B07 | 审计写入失败被静默丢弃 | L1 覆盖率 100% 无法举证 | 本地落盘 + Outbox + 告警 + 幂等重放 + L1 齐全性校验任务（§11.4） | **M4** |
| RK-B08 | **无重型 MQ 下领域事件/Pub/Sub 非持久化，重启丢任务** | 广播/邮件/审计补偿丢失 | **Outbox 持久化表 + 补偿扫描 + 磁盘落盘**三件套（§12.1），Pub/Sub 只作触发 | M4/M5 |
| RK-B09 | Q-18 同站/跨站未定 → B1/B2 两套 RT 通道 | 返工 | **配置开关驱动、不写死**；B2 按基线 §13.7 口径（S-2/S-3 仍按原值判定【待 Q-18 冻结】）；架构侧优先 B1；B2 需安全评审 gate | M0（阻塞第一） |
| RK-B10 | 跨环境凭据互认 / 配置漂移 | 测试 Token 打生产 | `iss` 带环境标识 + 每环境独立密钥/凭据 + 启动自检 fail-fast + CI secret 扫描 | M1 |
| RK-B11 | Argon2id 参数与等保/信创/登录 P95 冲突 | 合规或性能不达标 | 主选 Argon2id，保留 bcrypt(cost≥10)/PBKDF2 合规 fallback【待确认】；参数结合压测与合规口径冻结 | M3 |
| RK-B12 | ① 契约未冻结即 ②③ 并行 → 漂移 | 联调返工 | **M0 冻结行为级契约**（端点 + 错误码 + Token 声明 + 状态转换 + SLO 广播格式 + 时序）+ 契约测试 + 前端 Mock | **M0** |
| RK-B13 | 网关「本地验签 + 每请求实时查 Redis 黑名单」性能权衡 | P99 ≤20ms【待确认】不成立 | 压测验证；Redis 7 就近部署 + 连接池；**不用本地缓存换正确性**；若指标不可达回传主理人做「调整方案 or 调整指标」决策 | M5 |
| RK-B14 | 认证中心（独立部署单元）↔ 用户与租户中心（应用单体内强边界模块）内部接口通信方式未定 | 部署与隔离实现分歧 | §14.2 列【待确认】回传主理人裁决；被否决：直连对方 DB 绕过接口 | M1 |
| RK-B15 | 正式端点清单未覆盖部分基线 Must 能力（原 §4.6 契约缺口） | 契约冻结不完整 | **主理人已裁决采纳为契约补充端点**（§4.2 / §4.6 / §4.7），统一 `/api/v1/` 前缀落地、§4.0 标注「契约补充」；**状态关闭**，仅余行为细节【待确认】 | **M0** |

### 14.2 【待确认】清单（假设前提 / 影响 / 不成立时处置）

| 优先级 | 项 | 本卷采用的假设前提 | 若不成立 | 影响面 |
|---|---|---|---|---|
| **阻塞第一** | **Q-18 SPA 与认证中心是否同站**（基线 §2 R-04 / §13.7） | 默认 **B1 同站同父域**；RT 走 **`RT=<opaque>` `HttpOnly+Secure+SameSite=Lax` Cookie + `Path=/oauth2/token` 收敛**（裁决精确形态；`__Host-` 前缀仅用于 SSO `sid` Cookie）；**B2 下 S-2/S-3 仍按原值判定【待 Q-18 冻结】，不标待重新定义** | 切 B2：RT 前端内存 + 设备绑定 + 重放检测 + `Allow-Credentials:false` + 必选 11 项补偿控制 + **安全评审 gate**；按主理人「调整方案 or 调整指标」裁决 | §5/§6.4/§10.3/§4 全部 Token 通道 |
| 阻塞 | 容量基线（10 万用户 / 1 万 DAU / 日登录 3~5 万 / 登录 200 QPS / 业务 2000 QPS / 500 租户 / 99.95% / RPO≤5min / RTO≤30min）【待确认，沿用基线 §3 + 架构卷 §8.1】 | 全部按定稿假设值设计，不出现双基线 | 压测重算限流阈值、Redis 容量、连接池；回传主理人统一裁决 | §10.2 / §12 / §6.5 |
| 阻塞 | 等保级别 / 信创 / GDPR / 数据出境 / DPIA / 日志留存 ≥180 天【待确认】 | 按「独立审计库 + 留存 ≥180 天 + 日志脱敏 + 最小采集」设计 | 可能改密码算法（国密/PBKDF2）、脱敏口径、审计库地域与留存 | §10.1 / §11.4 / §3.3 |
| 阻塞 | Q-04 是否开放公网自助注册租户 | **按 Won't 推进**（R-06）；仅保留 `/api/v1/accounts/register` 契约位与 L2 `account_register` 扩展位 | 若改判 → 补注册实现 + 反滥用风控 | §4.2 / §11.4 |
| **开工前冻结【待确认】** | **Q-03 账号模型：全局账号 + 一人多租户**（主理人裁决，与数据侧定稿一致） | 按「**全局账号（平台级唯一身份）+ 一人多租户（`membership` 模型）**」假设推进；`sub` 为**租户内不透明 ID**，物理主键模型由 **data-engineer 定稿**，本卷只保留 `sub` 与 `/api/v1/tenants/{tid}/switch` 的**逻辑依赖**，不越界写物理模型 | 若改为「每租户独立账号」，将影响 `sub` 生成、租户切换、找回流程；**主键改动会全量返工**，须开工前冻结 | §4.2 / §6.1 / §9 |
| 开工前冻结 | 密码策略强度 / 四级限流阈值 / 找回链接有效期 / 验证码触发阈值【待确认】 | §10.1/§10.2 给的假设阈值 | Given/When/Then 无法写成可执行用例 | §10 / RK-B05 |
| 开工前冻结 | 接入应用（RP）数量与清单 / RP 是否实现 Back-Channel 接收端【待确认】 | 假设 RP 已登记 `backchannel_logout_uri` 并按规范实现接收端 | 若 RP 不实现 → 只能靠网关黑名单 + AT 自然过期，SLO 传播观测项变化 | §7 / §8 |
| 开工前冻结 | 域名 / 证书 / 邮件发送通道是否就绪【待确认】 | 邮箱通道（SMTP/云 API 二选一由 DevOps 定）、TLS 由边缘层终止 | 找回流程无法端到端演示；改用 R2 人工介入 | §12.3 |
| **需主理人裁决（新增）** | **认证中心 ↔ 用户与租户中心内部接口通信方式** | 假设内部 HTTP + mTLS【待确认】，**不直连对方 DB** | 若改为共享领域 jar 各连同一 MySQL 8，需重新界定事务与隔离边界 | §2.3 / §3.1 / RK-B14 |
| **已裁决关闭** | **契约补充端点**（原 7 项缺口：US-36 密钥轮换 / US-14 风控 / US-30 审计导出 / US-27 凭据轮换停用 / US-34 指标探针 / US-03 改密 / US-13 角色变更） | 主理人裁决**予以采纳**，统一 `/api/v1/` 前缀落地于 §4.2 / §4.6 / §4.7，§4.0 标注「契约补充」；`POST /auth/login` 保留并标注 | **状态关闭，不再回传裁决**；仅余 R2 客户端边界、SLO URI 校验规则、导出任务生命周期、二次确认令牌形态等行为细节【待确认】 | §4.0 / §4.2 / §4.6 / §4.7 / RK-B15 |
| 工程假设 | **Boot 3.x / SAS 1.3+ / SCG 4.x 具体稳定小版本**【待确认】：须与 **Flyway（数据侧迁移）、MyBatis-Plus、SCG 4.x** 做**兼容矩阵核对**后冻结；签名算法 RS256(RSA-2048) 或 ES256、Argon2id 参数 m/t/p【待确认】 | §1 / §8.3 / §10.1 假设值 | 兼容矩阵不一致或升级/换算法需回归扩展层与压测；小版本冻结前不锁死依赖 | §1 / §8 / §10 / §3.1 |
| 工程假设 | code TTL ≤60s、重叠期分钟数（≤15min + 时钟偏移）、logout_token exp ≤2min、广播重试 5 次 / 超时 1s+2s、幂等 TTL 24h、刷新结果快照 10s、Redis 锁 5s、密钥轮换 90 天、重置链接有效期与次数【待确认】 | §5/§6/§7/§8/§11 假设值；全部走配置骨架（§3.4），不硬编码 | 需安全评审与压测后冻结 | 全卷数值 |
| 工程假设 | Redis 7 主从/Cluster 形态、KMS/Vault 产品、MySQL 8 RDS 规格、对象存储厂商、Docker+K8s 具体编排、网络策略与 mTLS、【**是否需 DB 双写 RT 状态**】、【Outbox 表是否与业务同库】、【Pub/Sub 是否需降级为纯扫描】【待确认】 | §2/§12 主选 + 降级；架构卷 §4.3 / §10.5 B 类第 13 条明确「DB 双写 RT 状态」待确认 | 由 DevOps / 架构 / data-engineer 定稿，本文只给原则与依赖声明 | §2 / §3.3 / §9 / §12 |
| 工程假设 | 本期物理部署单元数量与副本数、`sso-ai-gateway-stub` CI 依赖白名单守卫、限流 Redis 故障单机兜底、写操作未带幂等键是否强制拒绝、循环依赖检测是否启用【待确认】 | §2.1 / §3.3 / §10.2 / §11.2 已标注分支 | 回传主理人裁决后切配置 | §2 / §10 / §11 |
| 待确认 | 前端浏览器兼容 / CSP 具体值 / Token 内存实现 / RUM 埋点 / B2 必选 11 项补偿控制落地【待确认】 | 属 frontend-engineer 职责，本文仅给后端配合点（安全响应头由网关注入、不设可读 Cookie、CORS 白名单、`Allow-Credentials:false`） | 由前端成员定稿，后端按契约配合 | §10.3 / §12.4 |

> **处置纪律**：以上任何【待确认】项结论变化，凡涉及 M0 行为级契约（① 视图）或多成员返工的，一律**回传主理人裁决与中转**，不与其他成员直连、不擅自改基线数值、不另编工期（工期引用架构卷 §9：M0~M5、W1~W11、关键路径约 6~10 周【待确认】）。

---

## 附：本卷对基线 §13 / 架构卷 v1.2 定稿的逐条承接自检

| 定稿硬约束 | 本卷落点 |
|---|---|
| 技术选型已冻结（**Java 17 / Boot 3.x / Security 6 / SAS 1.3+ / SCG 4.x / MySQL 8.0 / Redis 7 / S3 / 无重型 MQ / Docker+K8s**），不得另起炉灶、不得写「由成员论证/待论证」 | §1 复核表 14 项全部承接，补 4 项未指定落地件，无翻案；被否决备选逐项复核；**具体小版本【待确认】须与 Flyway / MyBatis-Plus / SCG 4.x 做兼容矩阵核对后冻结**（§14.2 登记） |
| **模块化单体 + 认证中心独立部署**，不做微服务拆分 | §2.1/§2.2/§3.1 措辞统一；禁止「独立用户中心服务/独立审计服务」等微服务化措辞；物理部署单元清单（2 独立部署 + 应用单体内 4 强边界模块 + 独立存储 + stub）；**代码模块隔离不因合部署而合并包** |
| 依赖方向禁令 6 条 + **托管登录页** | §2.3 逐条 + §5 时序图（SPA 不接触凭据）；**`POST /auth/login` 依裁决保留并显式标注为「认证中心托管登录页表单提交端点」**（§2.3 #7 / §4.0 / §4.1） |
| **SAS 之上 5 个自研扩展点**务必写入 | **§2.4 专节**，含 **KMS/Vault 持久化 JWK + M1 重启演练硬门槛**、sid 二级索引、SLO 广播、TokenCustomizer、多租户登录识别 |
| **正式端点契约**（架构卷 §6 / 基线 §13.3）一律用正式路径，**卷内不残留非 §13.3 形态路径** | §4 全表核对；`/userinfo`、`GET /api/v1/auth/session`、`POST /api/v1/accounts/password/forgot|reset|change`、`POST /api/v1/tenants/{tid}/switch`、`GET/POST /api/v1/clients`、`GET /api/v1/tenants/{tid}/audit-events`、`POST /api/v1/admin/keys/rotate` 等；**契约补充端点统一 `/api/v1/` 前缀**（§4.0 标注 + §4.6 落地表 + §4.7 INTERNAL）；**附录 A 端点替换清单（旧→新）**；**`introspect` 正式端点但默认关闭、仅 INTERNAL + mTLS**（论证见附录 B 决策与权衡） |
| 统一错误体 `{code, message, trace_id, details?}` + OIDC `error` 规范 + **跨租户 404** + 禁回显 | §4.0 / §4.4 / §4.5 示例 B；同租户 403 与跨租户 404 明确区分 |
| Token 定稿：id_token 5min / AT 15min 含 jti·tid·sid·scope / **RT opaque 仅存哈希** / **AT 不放角色** / sub 不透明 / 本地验签 / jti 黑名单网关消费 | §6.1/§6.5 |
| **`sid → RT 家族集合` 二级索引 + 按 sid 批量吊销全部家族** | §6.3 / §7.1 第②项 / 附录 B-3 抽检口径 |
| 多租户四维隔离：`tenant_id` 自动注入 / 禁裸 SQL / **CI 静态扫描** / `tenant:{tid}:` 前缀 / **三重一致性** / 切换即重新授权 / `owner+tid` / 404 | §9 全节 + §3.3 CI 门禁 + §4.5 示例 C |
| 配置骨架 §4.8（精确白名单禁通配 / at·rt·sso / 四级限流 / audit≥180d·async·脱敏） | §3.4 YAML 骨架，全部【待确认】 |
| CORS 由网关统一 / 安全响应头 / 密钥 KMS 托管 / 常规四步·紧急轮换 / 未知 kid 强制刷新且失败沿用缓存+告警 | §3.4 / §8.2 / §8.3 / §10.3 |
| 里程碑 M0~M5 与 W1~W11 见架构卷 §9，**不另编工期** | §14 引用 M0/M1/M2/M3/M4/M5；全文无人日/工期数字 |
| Q-18 / B2 按 **§13.7** 口径（S-2/S-3 仍按原值判定、不标待重新定义、J-3 不删、11 项补偿控制、安全评审 gate） | §6.4 / §14.2；显式注明「按 §13.7 覆盖 §6 旧措辞」；**B1 主选、B2 配置开关不写死、结论前免登指标「待冻结」** |
| **Q-03 全局账号 + 一人多租户**（与数据侧定稿一致），物理模型由 data-engineer 定稿 | §14.2 列【待确认·开工前冻结】；本卷只保留 `sub` / `switch` 逻辑依赖 |
| 人机边界红线 / AI 仅预留零实装 / AI 网关不得直连用户库 / 占位端点 | §13 + §4.3 占位端点 |
| **RabbitMQ 演进触发项**（非本期主选）；本期 = Outbox + 定时投递器 / 领域事件 + 线程池 / Redis Pub/Sub + `slo:retry` LIST·STREAM；重试/退避/死信/告警保留 | §1 #10 / §2.1 / §2.2 图注 / §12.1 / §12.2；**演进触发条件显式登记** |
| **Redis 故障 fail-open + 告警 + 本地落盘补偿（登录链路）与高危管理操作审计失败阻断自身并存**，分别进验收用例 | §6.5 / RK-B02 / **§11.5 分流表 + Given/When/Then 验收用例** |
| 数据库一律 **MySQL 8.0**；**禁止任何异构库残留痕迹**（PG 系语法/能力字样） | §1 #4/#6 已清零；全卷统一 MySQL 8.0 语境 |
| 纪律：数值【待确认】+ 选型含被否决备选 + 不越界写 DDL/前端/部署 + 不直连 + 冲突回传裁决 | 全卷 + §4.6 契约补充端点 + §14 + 本回传 |

---

## 附录 A · 端点替换清单（旧 → 新，**历史对照，非当前端点定义**）

> 用途：供 Phase 4 汇编 / 前端 Mock / 契约测试核对路径迁移。**当前端点一律以 §4 各表为准**；下表「旧」列仅为 v1.0 简写 / 自造路径的历史映射，**FINAL 卷正文不残留任何旧形态路径**。「鉴权 / 错误码 / 幂等 / 限流」列在迁移中**全部保留不变**（主理人裁决）。

| 分组 | 旧路径（v1.0 / 简写） | 新路径（FINAL 正式契约） | 说明 |
|---|---|---|---|
| **协议端点** | `GET /oauth2/userinfo` | **`GET /userinfo`** | OIDC 标准路径 |
| 协议端点 | `GET /oauth2/jwks` | **`GET /.well-known/jwks.json`（二选一并列）** | 选定后 `jwks_uri` 一致【待确认】 |
| 协议端点 | `GET /oauth2/authorize`、`POST /oauth2/token`、`POST /oauth2/revoke`、`GET /connect/logout`、`POST /connect/backchannel-logout`、`GET /.well-known/openid-configuration` | **不变** ✓ | 本就符合正式契约 |
| 协议端点 | `POST /oauth2/introspect` | **不变，但默认关闭、仅 INTERNAL + mTLS** | 论证见附录 B |
| **账户 / 会话 / 找回 / 切换** | `POST /auth/login` | **保留 `POST /auth/login`** | 显式标注「认证中心托管登录页表单提交端点」（认证中心域，非 `/api/v1/` 业务 API，前端不直接调用） |
| 账户 | `GET /auth/session` | **`GET /api/v1/auth/session`** | 补 `/api/v1/` |
| 账户 | `GET /api/v1/me` | **不变** ✓ | — |
| 账户 | `POST /password/forgot` | **`POST /api/v1/accounts/password/forgot`** | 统一 `/api/v1/accounts/` |
| 账户 | `POST /password/reset` | **`POST /api/v1/accounts/password/reset`** | 统一前缀 |
| 账户 | `POST /password/change` | **`POST /api/v1/accounts/password/change`**（契约补充·US-03） | 统一前缀 + 补端点 |
| 切换 | `POST /tenants/{tid}/switch` | **`POST /api/v1/tenants/{tid}/switch`** | 补 `/api/v1/` |
| **应用注册与凭据** | `POST /admin/clients` | **`POST /api/v1/clients`** | 去 `/admin`、补 `/api/v1/` |
| 应用注册 | `GET /admin/clients` | **`GET /api/v1/clients`** | 同上 |
| 应用注册 | `GET /admin/clients/{client_id}` | **`GET /api/v1/clients/{client_id}`**（契约补充） | 统一 `{client_id}` |
| 应用注册 | `PATCH /admin/clients/{client_id}` | **`PATCH /api/v1/clients/{client_id}`**（契约补充） | — |
| 应用注册 | `POST /admin/clients/{id}/secret/rotate` | **`POST /api/v1/clients/{client_id}/secret/rotate`**（契约补充） | `{id}` → `{client_id}` |
| 应用注册 | `POST /admin/clients/{id}/secret/{secret_id}/disable` | **`POST /api/v1/clients/{client_id}/secret/{secret_id}/disable`**（契约补充） | 同上 |
| 应用注册 | `POST /admin/clients/{id}/backchannel/register` | **`POST /api/v1/clients/{client_id}/backchannel/register`**（契约补充） | 同上 |
| **成员 / 授权** | `GET|POST /tenants/{tid}/members` | **`GET|POST /api/v1/tenants/{tid}/members`** | 全部加 `/api/v1/` 前缀 |
| 成员 | `PATCH /tenants/{tid}/members/{uid}/role` | **`PATCH /api/v1/tenants/{tid}/members/{uid}/role`**（契约补充·US-13） | 独立 PATCH 语义 |
| 成员 | `DELETE /tenants/{tid}/members/{uid}` | **`DELETE /api/v1/tenants/{tid}/members/{uid}`**（契约补充） | — |
| 成员 | `PUT /tenants/{tid}/members/{uid}/grants` | **`PUT /api/v1/tenants/{tid}/members/{uid}/grants`**（契约补充） | — |
| **风控** | （无，新增） | **`GET|PUT /api/v1/admin/risk-policies`**（契约补充·US-14） | R3 + 二次确认 |
| 风控 | （无，新增） | **`GET /api/v1/admin/risk-alerts`**、**`POST /api/v1/admin/risk-alerts/{id}/ack`**（契约补充） | 告警查询 / 闭环 |
| **审计 + 密钥** | `GET /tenants/{tid}/audit-events` | **`GET /api/v1/tenants/{tid}/audit-events`** | 补 `/api/v1/` |
| 审计 | `POST /tenants/{tid}/audit-events/export` | **`POST /api/v1/tenants/{tid}/audit-events/export`**（契约补充·US-30） | 统一前缀 |
| 密钥 | `POST /admin/keys/rotate` | **`POST /api/v1/admin/keys/rotate`**（契约补充·US-36） | 统一前缀 |
| 密钥 | `GET /admin/keys` | **`GET /api/v1/admin/keys`**（契约补充） | 统一前缀 |
| **指标** | `/actuator/*`、`/internal/metrics/slo` | **不变**（INTERNAL 运维端点，保留 ✓） | §4.7，不暴露公网 |
| **业务 / AI 占位** | `GET /api/v1/me`、`* /api/v1/{resource}`、`POST /api/v1/ai/invoke`、`GET /api/v1/ai/quota` | **不变** ✓ | 本就符合 §13.3 |

---

## 附录 B · 决策与权衡（Design Decisions & Trade-offs）

> 主理人裁决「主动补的 introspect 默认不启用论证采纳，写入最终方案『决策与权衡』」；本附录集中登记本卷关键取舍，供 Phase 4 汇编引用。

| # | 决策 | 备选 / 被否决 | 取舍理由 | 落点 |
|---|---|---|---|---|
| **D-1** | **`POST /oauth2/introspect` 默认关闭、仅 INTERNAL 服务（client_credentials + mTLS）**,按需开启；业务鉴权一律**网关/资源服务器本地验签 + 共享 Redis jti 黑名单** | 每请求回认证中心内省（**D-4 否决**）：2000 QPS【待确认】全打认证中心、抖动即全站 401 | AT 为自包含 JWT，本地验签无远程依赖；内省仅服务于 opaque 令牌（后续 AI 网关）与内部运维排障，不构成业务鉴权路径 | §4.1 / 附录 B 本行 |
| **D-2** | **本期不引入重型 MQ**，投递 = Outbox 表 + 定时投递器 / 领域事件 + 异步线程池 / Redis Pub/Sub + `slo:retry` LIST·STREAM | RabbitMQ / Kafka 独立 broker（**演进触发项**）；仅 `@Async` 内存线程池（**否决**：重启丢任务） | MVP 量级无需 broker；Outbox 满足「审计写入失败不得静默丢弃」+ RPO ≤5min【待确认】；重试/退避/死信/告警设计保留待演进复用 | §1 #10 / §12.1 |
| **D-3** | **B1 同站分支主选，B2 跨站为配置开关、不写死** | 直接锁死 B2（**否决**：免登指标待冻结、XSS 残余风险高） | Q-18 未冻结前两套都保留；B2 需安全评审 gate + 11 项补偿控制；按基线 §13.7 S-2/S-3 仍按原值判定 | §6.4 / §14.2 |
| **D-4** | **跨租户访问返回 404 而非 403** | 403（**否决**：泄露资源存在性） | 防资源存在性探测；同租户内权限不足才 403；用例层主动抛 `ResourceNotFoundException` | §4.4 / §9.3 |
| **D-5** | **Redis 故障 fail-open + 告警 + 本地落盘补偿（登录链路）** | fail-closed（**D-4 否决**：Redis 抖动即全站 401） | 登录可用性优先；靠 AT ≤15min 自然过期 + RT 家族已吊销 + 广播重试告警 + 全量审计兜底 | §6.5 / RK-B02 |
| **D-6** | **高危管理操作审计写入失败阻断操作本身**（与 D-5 并存、分流） | 所有操作统一 fail-open（**否决**：key_rotate / 角色变更 / 策略变更不可无痕） | 登录链路可用性优先 vs 管理类合规优先，`recordAsync` / `recordMandatory` 双 API，分别进验收用例 | **§11.5** |
| **D-7** | **AT 不放角色**，权限按 `tid+sub` 实时查 | 角色写进 AT（**否决**：角色变更滞后造成越权） | 即时生效；AT 只放粗粒度 `scope` + `tenant_tier` | §6.1 / §2.4④ |
| **D-8** | **RT = opaque 高熵随机串、服务端仅存哈希、家族轮换** | JWT 型 RT（**否决**：无法即时吊销） | 支持重放检测 + 按 `sid` 批量吊销全部家族 | §6.1 / §6.3 |
| **D-9** | **签名密钥 KMS/Vault 持久化 + M1 重启演练硬门槛** | SAS 默认内存生成 JWK（**否决**：重启即换密钥 → 全量 Token 失效） | 买下 SAS 协议正确性之后必须自研的部分 | §2.4① / §8.1 |
| **D-10** | **同一 RT 瞬时并发与事后真重放分开判定** | 见到 `USED` 即吊销整族（**否决**：正常用户被误强制登出） | 分布式锁 + `ISSUED→USED` CAS + `refresh_result` 短期快照 + 同设备判定 | §6.3 / RK-B05 |
| **D-11** | **Q-03 全局账号 + 一人多租户**，物理模型交 data-engineer | 每租户独立账号（**待冻结**，主键改动全量返工） | 与数据侧裁决一致；本卷只保留 `sub` / `switch` 逻辑依赖 | §14.2 |
| **D-12** | **`POST /auth/login` 保留但标注为托管登录页表单提交端点**（非业务 API） | 直接删除（**裁决改为保留**）；SPA 自建凭据表单直传密码（**定稿否决**） | 密码只在认证中心域提交；标注避免与 `/api/v1/` 业务契约混淆 | §2.3 #7 / §4.0 / §4.1 |

（本卷完 · **v1.1 定稿 FINAL · 已合并主理人 3 处硬冲突裁决 + 附带收敛小项** · 程不宕 / 后端服务工程师 · **v1.0 与中间稿 v1.1 作废，勿混用** · Phase 4 汇编唯一后端侧输入）
