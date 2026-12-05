# 《SSO 交付方案》· 架构设计卷 v1.2（正式定稿）

**作者**：梁承宇（系统架构师） | **阶段**：Phase 1 架构侧产出 | **状态**：正式定稿（替代此前 v1.0 原文与 v1.1 分次修订）
**适用**：Phase 2 专项设计、Phase 3 交付保障、Phase 4 汇编的统一输入

## 0. 元信息与边界

**本卷范围**：总体架构、技术选型、模块与服务边界、SSO 核心链路、多租户隔离、接口契约、安全架构、非功能性目标、成本与实施排期建议、决策权衡与演进。不含用户故事 / 测试用例（场景产品策略师）、详细数据建模（DBA）、详细 UI、AI 智能体深度编排（后续迭代）。

**主理人裁决已纳入（不再讨论）**：

| 编号 | 裁决 | 本卷落点 |
|---|---|---|
| Q-02 | 本次交付 = 三步全量【设计文档 / 交付方案】，非实现上线；排期为「实施排期建议」 | §9 标题与开篇声明 |
| D-1 | 容量与性能基线以架构侧为唯一口径，全部【待确认】；文档不得出现双基线 | §8.1、§8.2 |
| D-3 | 本期冻结不做独立 BFF；「演进到 BFF」写入演进路径触发条件，非开工前阻塞；删除自相矛盾表述 | §3.2、§10.1、§10.5 |
| Q-18 | SPA 与认证中心是否同站子域，列为开工前阻塞第一位【待确认】；免登成功率 ≥99.9% / 免登 P95 ≤2s 标「待域名同站方案确认后冻结」 | §4.6、§8.2、§10.5 |
| A-6 | 审计原子事件唯一最终枚举（附录 A） | §7.3、附录 A |
| D-4 | 全局登出生效率判定句（附录 A） | §4.5、附录 A |
| Q-01 | 架构侧给出倾向意见供裁决，不代替裁决（附录 A） | §9.4、附录 A |

**约束声明**：用户已拍板项视为不可推翻的既定约束；凡未给出的量化指标一律为「假设前提下的假设值」并标注【待确认】，不作为承诺。

### 0.1 输入校验：需求 → 架构强约束

| # | 强约束 / 既定决策 | 架构影响 | 本卷应答 |
|---|---|---|---|
| C1 | 面向公网外部客户的 SaaS、多租户 | 认证入口暴露公网，租户隔离是第一等公民 | 边缘 WAF/CDN + 独立认证中心安全域；四维隔离 §5 |
| C2 | OIDC + 自建账号中心 | 不接外部 IdP，账号体系与 IdP 一体化 | SAS 之上自建 Provider §2.2、§3 |
| C3 | 授权码 + PKCE，JWT AT + RT 轮换 | SPA 为 public client，无 client_secret；需自研轮换与重放检测 | §4.1、§4.2、§4.3 |
| C4 | 不做 SAML/CAS、不接外部企业 IdP | 协议面收敛，需留未来联邦扩展点 | 客户端注册与 issuer 抽象 §10.3 |
| C5 | 前端 Vue3 + Vite + TS + Pinia + Router | SPA 静态部署，OIDC 交互由浏览器发起 | CDN + CORS 白名单 §4.6 |
| C6 | 后端 Spring Boot + Java 17 + Spring Security / SAS 或同类 | 需论证认证实现取舍 | §2.2 专项论证 |
| C7 | 公网攻防 / 密钥轮换 / 审计日志 / 个保法 | 安全与合规为验收硬门槛 | §7、§4.7 |
| C8 | 手机号、社交登录后续迭代 | 账户模型须可插拔扩展 | credential / identity 抽象 §5.1 |
| C9 | AI/LLM 后续迭代，须预留接入边界 | 独立 AI 网关、租户级配额与审计、工具调用边界 | §1 虚线边界、§7.4 |
| C10 | 三步走：①SSO（本次）②前后端分离页面 ③后端代码 | 契约先冻结，避免二三步返工 | §6、§9.4、附录 A（Q-01） |

### 0.2 假设前提（全部【待确认】）

团队规模与技能熟练度；上线日期；预算；等保级别；信创要求；是否涉海外 GDPR / 数据出境；预估并发与注册用户量；租户规模；云厂商与商务折扣；是否开放公网自助注册；MFA 是否纳入首期；审计留存期；部署域名规划（同站/跨站）。

---

## 1. 总体架构

### 1.1 系统上下文

| 外部实体 | 交互 | 约束 |
|---|---|---|
| 终端用户 / 浏览器 | 访问 SPA，在**认证中心托管登录页**输入凭据 | 公网、不可信 |
| 租户管理员 / 平台运营 | 租户、成员、角色、客户端注册、审计查询 | 平台级/租户级权限分离 |
| 云厂商（CDN/WAF/KMS/对象存储/通知） | 加速、边界防护、密钥托管、通知（后续） | 厂商与商务【待确认】 |
| 模型供应商（后续） | 仅经 AI 网关出网 | 供应商密钥不下发前端 |
| 监管/审计（等保、个保法） | 审计留存、合规检查 | 等保级别【待确认】 |
| 未来外部 IdP（后续） | 联邦/社交登录 | 本期不接，仅留抽象 |

### 1.2 分层架构图

```mermaid
flowchart TB
    subgraph Client["客户端层"]
        Browser["浏览器 / 未来移动端"]
        SPA["Vue3 SPA<br/>Vite + TS + Pinia + Vue Router"]
    end
    subgraph Edge["边缘接入层"]
        CDN["CDN 静态资源加速"]
        WAF["WAF + DDoS 防护 + TLS 终止"]
    end
    subgraph GW["网关层"]
        APIGW["API Gateway<br/>路由 / 限流 / CORS / JWT 校验卸载"]
    end
    subgraph AuthSvc["认证中心（独立部署服务 · 安全边界）"]
        OIDC["OIDC Provider<br/>Spring Authorization Server"]
        Session["SSO 会话 / 托管登录页 / 风控"]
        JWKS["JWKS 与密钥轮换"]
        Revoke["RT 轮换 / 吊销 / SLO 广播"]
    end
    subgraph AppSvc["应用服务层（模块化单体，本期）"]
        UT["用户与租户中心<br/>user / tenant / membership / RBAC"]
        BIZ["业务后端（本期占位）<br/>资源服务器 / OpenAPI"]
    end
    subgraph AIEdge["AI 能力边界（预留 · 后续迭代）"]
        AIGW["AI 网关<br/>工具调用代理 / 租户配额 / 审计 / 供应商密钥托管"]
    end
    subgraph Data["数据层"]
        DB[("MySQL 8 关系库<br/>tenant_id 行级隔离")]
        Redis[("Redis 7 集群<br/>会话 / RT 家族 / 黑名单 / 限流")]
        OSS[("对象存储<br/>头像 / 导出 / 归档")]
        Audit[("审计日志库<br/>append-only 独立存储")]
        KMS[("KMS / Vault<br/>签名私钥")]
    end
    subgraph Obs["可观测性与基础设施"]
        OTel["日志 / 指标 / 链路追踪<br/>OTel + Prometheus + 日志平台"]
        CI["容器化 K8s / CI-CD / 配置中心"]
    end

    Browser --> SPA
    SPA --> CDN
    SPA -->|"OIDC 授权与业务 API"| WAF
    WAF --> APIGW
    APIGW -->|"登录与令牌"| OIDC
    APIGW -->|"业务 API + Bearer JWT"| BIZ
    OIDC --> Session
    OIDC --> JWKS
    OIDC --> Revoke
    OIDC -->|"内部接口"| UT
    BIZ -->|"身份上下文 / 权限"| UT
    APIGW -.-> AIGW
    OIDC -.-> AIGW
    UT --> DB
    OIDC --> DB
    Session --> Redis
    Revoke --> Redis
    JWKS --> KMS
    OIDC --> Audit
    BIZ --> Audit
    AIGW -.-> Audit
    UT --> OSS
    APIGW --> OTel
    OIDC --> OTel
    BIZ --> OTel
```

**分层原则**：上层依赖下层，禁止反向与循环依赖；认证中心是唯一签发身份的组件；网关只做校验与转发，不做身份裁决；AI 边界与认证/业务解耦，仅消费 Token 与配额。

### 1.3 模块清单与职责

| 模块 | 职责 | 依赖 | 技术栈 |
|---|---|---|---|
| Vue3 SPA | OIDC 授权发起、state/nonce/PKCE 生成与校验、AT 内存持有、静默刷新、登出、路由守卫 | → 网关/认证中心 | Vue3 + Vite + TS + Pinia + Vue Router + 组件库（自选） |
| CDN / WAF | 静态加速、TLS 终止、DDoS/机器人/注入防护 | → 网关 | 云 CDN + 云 WAF【待确认】 |
| API Gateway | 路由、CORS 统一、限流、JWT 本地校验卸载、jti 黑名单消费、trace_id 注入、租户上下文透传（**不接受客户端租户头覆盖**） | → 认证中心/业务后端 | Spring Cloud Gateway |
| **认证中心（独立服务）** | OIDC Provider：授权/令牌/JWKS/内省/吊销/UserInfo、SSO 会话、托管登录页、风控、SLO 广播、审计 | → 用户与租户中心、Redis、DB、KMS、审计 | Spring Boot 3 + Spring Security 6 + Spring Authorization Server |
| 用户与租户中心（逻辑模块） | 用户、租户、成员关系、角色权限、凭据校验、租户配置、客户端注册 | → DB / 缓存 | 同上（模块化单体内独立包） |
| 业务后端（占位） | 资源服务器，消费 JWT 身份上下文，冻结 OpenAPI 契约供二三步 | → 用户与租户中心 | Spring Boot 3（Resource Server） |
| AI 网关（预留） | 模型调用代理、工具白名单与出网管控、租户配额/计量/审计、供应商密钥托管 | → 认证中心（Token 校验/内省）、审计 | 后续迭代【待确认】 |
| 数据层 | 关系数据、缓存、对象存储、审计、密钥 | — | MySQL 8 / Redis 7 / 对象存储 / KMS |
| 可观测性 | 结构化日志、指标、链路追踪、告警 | 全链路旁路 | OTel + Prometheus + 日志平台 |

### 1.4 核心链路

| 链路 | 流转 | 同步/异步 |
|---|---|---|
| L1 登录 | SPA → WAF/网关 → /authorize → 托管登录页 → 用户与租户中心校验+风控 → 建 SSO 会话 → 302 带 code → SPA 用 PKCE 换 Token | 同步（风控/审计异步旁路） |
| L2 业务鉴权 | SPA 带 Bearer AT → 网关本地验签(JWKS 缓存)+aud/exp/tid → 透传身份上下文 → 资源服务器二次校验对象归属 → 响应 | 同步 |
| L3 刷新 | AT 临近过期 → /token(refresh_token) → 轮换 + 重放检测 → 新 AT/RT | 同步 |
| L4 登出 SLO | /connect/logout → 销毁 SSO 会话 + 按 sid 批量吊销 RT 家族 + jti 黑名单 → Back-Channel 广播 → 清 Cookie/内存态 | 主链路同步，广播异步可重试 |
| L5 审计 | 各模块领域事件 → 异步写审计库 | **异步**（不阻塞主链路） |
| L6 AI 调用（预留） | SPA → 网关 → AI 网关（校验 AT/配额/审计）→ 模型供应商；工具调用经白名单代理 | 同步请求 + 流式/异步任务 |

### 1.5 单体 vs 微服务结论

**结论：本期采用「模块化单体 + 认证中心独立部署」，不做微服务拆分。**
认证中心**物理独立**：唯一持签名私钥、独立安全域/审计域、登录峰值独立伸缩、故障隔离（其故障不影响已签发 AT 的业务访问）。用户与租户中心、业务后端为**同一部署单元内强边界模块**（包隔离 + 内部接口契约），避免分布式事务与服务治理成本。团队规模与运维能力未知【待确认】，过早微服务化属过度设计。拆分触发条件见 §10.3。

---

## 2. 技术选型

### 2.1 选型总表（每项含备选与被否决方案）

| 领域 | 主选 | 版本建议 | 理由 | 备选（可演进） | **被否决方案及理由** | 适用前提 |
|---|---|---|---|---|---|---|
| 前端框架 | Vue3 + Vite + TS + Pinia + Vue Router + 组件库（Element Plus / Naive UI / Ant Design Vue 自选） | Vue 3.4+ / Vite 5+ / TS 5+ | 用户已拍板；SPA+OIDC 无 SSR 刚需；组合式 API + TS 利于鉴权状态与路由守卫的类型安全 | Nuxt3（若后续要 SSR/同域 BFF） | **React + Next.js**：用户已定 Vue，Next 服务器能力在纯 SPA+OIDC 无用武之地，引入两套心智；**Vue2**：已 EOL、安全更新终止；**jQuery 多页**：无法管理 SPA Token 与会话 | 组件库按设计稿与团队熟悉度【待确认】 |
| 后端框架 | Spring Boot 3.x + Java 17 + Spring Security 6 | Boot 3.2/3.3+（发布时最新稳定版）【待确认】 | 用户已拍板 Java 17；Boot 3 / Security 6 是 SAS 运行基座，企业级安全能力完备 | — | **Spring Boot 2.7 + Spring Security OAuth2**（旧 AS 模块已停止维护、安全更新风险）；**Node/NestJS、.NET**：与既定 Java 栈不一致，双栈运维成本 | 团队具备 Java/Spring 能力【待确认】 |
| **认证协议实现** | **Spring Authorization Server（SAS）之上自建 OIDC Provider** | SAS 1.3+ 最新稳定版【待确认】 | 协议正确性由成熟实现兜底，同时保留多租户声明、RT 轮换、SLO、风控的深度定制；与自建账号中心一体化，单一用户体系 | Keycloak / 商业 IdP（若未来「快速接入外部 IdP」成刚需） | **① Keycloak / 商业 IdP**：引入独立组件与**第二套用户体系**，与「自建账号中心」冲突；多租户/风控/品牌定制受产品模型约束；额外学习与运维面。**② 从零自研 OIDC 全套**：PKCE、redirect_uri、iss/aud、注销令牌、mix-up 攻击等安全审计成本极高，重复造轮子。**③ 仅用 Spring Security OAuth2 Client / Resource Server**：只能做 RP，无法签发 | 详见 §2.2 |
| 网关 | Spring Cloud Gateway（应用网关）+ 云 WAF/CDN/Nginx Ingress（边缘） | SCG 4.x（与 Boot 3 对齐） | Java 栈一致；与 SAS / Resource Server 集成顺畅；过滤器链便于统一 CORS、JWT 校验卸载、黑名单消费、trace_id 注入 | 云托管 API 网关（若已有平台） | **Kong / APISIX 自建集群**：本期引入额外中间件与运维面、无异构治理需求，MVP 过重；**纯 Nginx/OpenResty 承担全部网关职责**：缺细粒度 JWT 声明校验与租户上下文透传 | 无异构语言治理需求 |
| 数据库 | MySQL 8.0（云 RDS 主备） | 8.0.x | 团队普适、云托管成熟、事务与关系模型契合用户/租户/成员；分库分表生态完善 | PostgreSQL 15+（若需 RLS 行级安全、JSONB 复杂查询） | **MongoDB / 文档库**：用户-租户-成员-角色是强关系模型且需跨行事务与租户一致性约束，文档模型不契合；**纯内存/嵌入式库**：不满足持久化与灾备 | 云厂商与规格【待确认】 |
| 缓存 | Redis 7（主从 / Cluster，云托管） | 7.x | 承载 SSO 会话、RT 家族哈希、jti 黑名单、验证码、四级限流计数、JWKS 缓存、SLO 广播；数据结构与 TTL 天然匹配 | Redis + Caffeine 本地多级缓存（后续优化） | **Memcached**：数据结构单一、无持久化，无法支撑 Token 状态/限流/分布式锁；**仅本地 Caffeine**：无法跨实例共享会话，认证中心无法水平扩展 | — |
| 对象存储 | 云对象存储（S3 兼容：COS / OSS / S3），私有化用 MinIO | — | 本期用途有限（头像、审计归档、导出）；需生命周期、加密、公网安全访问 | MinIO 自建（信创/私有化【待确认】） | **本地磁盘 / NFS**：不可水平扩展、无生命周期与加密审计，公网 SaaS 不合规 | 是否信创/私有化【待确认】 |
| 消息 / 搜索 | **本期不引入重型 MQ 与搜索引擎**；审计与风控事件用 Spring 领域事件 + 异步线程池，跨实例广播用 Redis Pub/Sub | — | 符合「不过度设计」；审计异步化不阻塞主链路 | 量增大后引入 RocketMQ/RabbitMQ；审计检索引入 OpenSearch/ES | **Kafka 集群**：MVP 吞吐需求不明确【待确认】，运维与分区治理成本过高；**Elasticsearch 集群**：本期无全文检索需求，独立集群成本与运维过高 | 并发与审计量假设成立【待确认】 |
| 部署形态 | Docker + Kubernetes（或云托管容器服务）+ 多可用区；ConfigMap/Secret + 云 KMS；CI/CD 灰度 | K8s 稳定版【待确认】 | 无状态化后水平扩展、滚动发布、密钥与配置外置、故障自愈 | 云托管容器 | **传统虚机裸部署**：扩缩容、密钥轮换、灰度与自愈弱；**全量 FaaS/Serverless**：Java 冷启动、SSO 有状态会话与 OAuth 交互不契合 | 运维具备容器能力【待确认】 |

### 2.2 认证协议实现专项论证（五维度）

| 维度 | 自研 OIDC 全套 | **SAS（主选）** | Keycloak / 商业 IdP |
|---|---|---|---|
| 团队能力要求 | 极高（需精通全部 OAuth2/OIDC RFC 与攻击面） | 中（Java/Spring 栈 + 协议基本概念） | 中（需额外学习产品模型与运维） |
| 生态成熟度 | 无（自己承担） | 高（Spring 官方、Security 6 同源） | 高（但为独立生态） |
| 定制上限 | 最高 | 高（TokenCustomizer / 端点扩展 / 会话管理均可插拔） | 中低（受产品 SPI 与数据模型约束） |
| 运维复杂度 | 中（安全审计负担重） | 低（与业务同栈、同一套可观测与发布） | **高**（独立集群、独立用户库、独立升级备份） |
| 成本 | 高（人力 + 长期安全审计） | 低（开源 + 复用现有栈） | 中高（组件 + 运维 + 可能商业授权） |
| 与「自建账号中心」一致性 | 高 | **高（单一用户体系）** | **低（双用户体系、需同步/联邦）** |
| 结论 | 否决 | **主选** | 否决（作为未来联邦备选） |

**核心判断**：选 SAS 而非自研全套 = 买下协议正确性，把自研预算投在业务差异化（多租户、RT 轮换、风控、SLO）；选 SAS 而非 Keycloak = 避免双用户体系与独立运维面。

### 2.3 SAS 之上的关键自研扩展点（避免「开箱即用」误判）

| 扩展点 | 说明 | 风险 |
|---|---|---|
| Token 声明注入 | `OAuth2TokenCustomizer<JwtEncodingContext>` 注入 `tid`、租户层级、scope 收敛；AT 与 id_token 分离定制 | 中 |
| 多租户登录识别 | 授权入口按子域/登录页选租户 → 绑定 SSO 会话与 Token.tid；客户端注册按租户维度 | 高（隔离正确性） |
| **RT 轮换 + 重放检测** | SAS 默认 RT 不轮换，需自研「RT 家族表 + 每次刷新换发 + 旧 RT 复用即吊销整族」，并建 `sid → 家族集合` 二级索引（§4.3） | 高（安全核心） |
| **SLO Back-Channel** | SAS 原生以 RP-Initiated Logout 为主，需自研 `logout_token` 签发、已登记 RP 广播与重试 | 中高 |
| **签名密钥持久化** | **SAS 默认启动时内存生成 JWK**，重启即换密钥 → 全量 Token 失效。生产必须替换为 KMS/Vault 托管固定密钥并纳入轮换 | **高（易踩坑）** |
| 风控/限流/验证码 | 登录失败四级限流、风险触发式验证码、设备指纹 | 中 |
| 审计事件 | 认证全生命周期结构化事件，异步落审计库（§7.3） | 中 |

---

## 3. 模块划分与服务边界

### 3.1 独立服务 vs 逻辑模块

| 单元 | 形态 | 判定依据 |
|---|---|---|
| API Gateway | **独立组件**（基础设施层） | 统一入口、独立伸缩、故障隔离 |
| **认证中心 auth-center** | **独立部署服务** | 唯一持签名私钥、独立安全域/审计域、登录峰值独立伸缩、故障不影响存量 AT |
| 用户与租户中心 | **逻辑模块**（模块化单体内独立包 + 内部接口契约） | 被认证中心与业务后端共同依赖；拆成服务会引入分布式一致性，本期无收益 |
| 业务后端 | **逻辑模块 / 本期占位**（后续可独立） | 二三步才实装，先冻结 OpenAPI 契约 |
| Vue3 SPA | **独立静态部署**（CDN） | 前后端分离既定 |
| AI 网关 | **后续迭代独立服务**（本期仅边界预留） | 出网管控、供应商密钥、计量与配额需独立安全域 |
| 前端 BFF | **本期不引入（已冻结）** | §3.2 |

### 3.2 前端 BFF 取舍（D-3 已冻结，无自相矛盾表述）

| 方案 | 描述 | 优点 | 缺点 | 结论 |
|---|---|---|---|---|
| A. SPA 直连（本期冻结） | 授权码+PKCE，AT 存内存、RT 走 HttpOnly Cookie（B1 分支），前端直调网关 | 贴合用户拍板的「Vue3 SPA + OIDC + PKCE + AT/RT」；无额外服务；前后端彻底解耦 | RT 部分暴露于浏览器侧，依赖 Cookie 策略与 XSS 防护 | **本期冻结采用** |
| B. BFF（Token 收敛服务端） | 浏览器只持 HttpOnly 会话 Cookie，AT/RT 全留服务端 | Token 不落浏览器，XSS 窃取风险最低 | 新增有状态 BFF 服务，**与「SPA 持 PKCE + AT/RT」既定模型语义互斥**；跨域/水平扩展更复杂 | **本期不做；仅作演进触发（§10.3），非阻塞** |

> **冻结说明**：用户已拍板 Vue3 SPA + 授权码 PKCE + AT/RT 模型，BFF（PKCE 由服务端执行、浏览器只持会话 Cookie）与该模型语义互斥，拍板时已排他。故「本期不做独立 BFF」为**既定决策，不是待确认项**；「是否演进到 BFF」仅写入 §10.3 演进路径触发条件，**不作为开工前阻塞项**。若后续要求 Token 完全收敛服务端，按**需求变更**流程处理，不视为本卷未定稿。此条已按主理人裁决 D-3 删除 v1.0 中「既冻结又列待确认阻塞」的自相矛盾表述。

### 3.3 依赖方向禁令
- 认证中心 → 用户与租户中心（内部接口）；业务后端 → 网关校验后的身份上下文 + 用户与租户中心（权限查询）。
- **禁止**：业务后端反向依赖认证中心内部实现；用户与租户中心依赖认证中心；任何模块循环依赖。
- **禁止**：网关/资源服务器信任任何客户端自定义租户标识头作为鉴权依据，一律以签名 Token 的 `tid` 为准（客户端头仅可用于展示层提示）。
- AI 网关只消费 Token 校验/内省与配额服务，**不得**直连用户库。

---

## 4. SSO 核心链路设计

### 4.1 OIDC 授权码 + PKCE 登录与令牌刷新时序

```mermaid
sequenceDiagram
    autonumber
    actor U as 用户与浏览器
    participant SPA as Vue3 SPA
    participant WAF as WAF 与网关
    participant AS as 认证中心 OIDC Provider
    participant UT as 用户与租户中心
    participant R as Redis
    participant RS as 业务后端 资源服务器

    U->>SPA: 访问应用，未登录
    SPA->>SPA: 生成 state / nonce / code_verifier<br/>计算 code_challenge S256
    SPA->>AS: GET /oauth2/authorize<br/>code_challenge + state + nonce + scope openid
    AS->>AS: 校验 client_id 与 redirect_uri 白名单<br/>检查 SSO Cookie
    AS-->>U: 无会话，返回认证中心托管登录页
    U->>AS: 提交凭据 HTTPS
    AS->>UT: 凭据校验 + 风控 + 租户识别
    UT-->>AS: 结果 + tid + 角色范围
    AS->>R: 建立 SSO 会话 + 初始化 RT 家族与 sid 索引
    AS-->>SPA: 302 redirect_uri 带 code 与 state
    SPA->>SPA: 校验 state 一致，防 CSRF 与 Mix-Up
    SPA->>AS: POST /oauth2/token<br/>code + code_verifier PKCE 校验
    AS->>R: 消费一次性授权码 + 绑定 tid
    AS-->>SPA: id_token + access_token JWT<br/>Set-Cookie RT HttpOnly Secure
    Note over SPA,AS: B1 分支：AT 仅存内存，RT 走 HttpOnly Cookie<br/>禁止 localStorage / sessionStorage
    SPA->>WAF: 业务请求 Authorization Bearer AT
    WAF->>RS: 本地验签 JWKS 缓存 + aud/exp/tid 后转发
    RS-->>SPA: 业务响应
    Note over SPA,AS: AT 临近过期，静默刷新
    SPA->>AS: POST /oauth2/token<br/>grant_type refresh_token 携带 RT Cookie
    AS->>R: RT 轮换校验 + 重放检测 reuse detection
    AS-->>SPA: 新 AT + 新 RT，旧 RT 立即失效
```

> 注：B2（跨站降级）分支下 RT 由 SPA 内存持有、以请求体/头传递，`/token` 不依赖凭据 Cookie；见 §4.6 分支 2。

### 4.2 Token 设计

| 属性 | id_token | access_token | refresh_token |
|---|---|---|---|
| 格式 | JWT（OIDC 标准） | JWT（RS256/ES256 非对称签名） | **不透明高熵随机串（opaque）**，服务端仅存哈希 |
| 用途 | 客户端解析身份声明，**不用于 API 鉴权** | 资源服务器鉴权唯一凭据 | 换取新 AT |
| 关键载荷 | iss / sub / aud / exp / iat / auth_time / nonce / acr / amr + `tid` + `sid` | iss / aud / sub / exp / iat / **jti** / **tid** / **sid** / scope / azp / client_id / tenant_tier | 服务端记录：token_hash / family_id / **sid** / sub / tid / client_id / issued_at / expires_at / device_fp / status |
| 有效期（假设值【待确认】） | 5 min | **15 min** | 7 天滑动 / 30 天绝对 |
| 存储 | 前端内存解析后丢弃 | 前端内存 | B1：HttpOnly+Secure+SameSite Cookie（认证中心域）；B2：前端内存（§4.6 分支 2） |
| 签发/校验 | 认证中心签发，前端校验 nonce/iss/aud/exp | 网关/资源服务器本地校验签名 + aud + exp + tid | 认证中心 /token 校验 |
| 轮换 | 不轮换 | 每次刷新换发 | **每次使用必轮换**，旧 RT 失效 |
| 吊销 | 靠短时效 | 短期黑名单（jti，TTL = AT 剩余寿命） | 立即失效（删哈希记录 / 按 sid 批量吊销家族） |

**设计说明**
1. AT 用非对称签名：资源服务器只需 JWKS 公钥即可本地校验，无远程调用、认证中心故障期间存量 AT 仍可用。
2. **RT 采用 opaque + 服务端状态**而非 JWT【被否决的无状态 JWT RT 方案】：JWT RT 无法即时吊销，而登出/改密/风控要求**即时吊销**；代价是引入 Redis/DB 状态，可控且必要。
3. **不放角色进 AT**：角色由资源服务器按 `tid + sub` 实时查权限，避免角色变更滞后造成越权；AT 只放粗粒度 scope。
4. `tid` 必须签名保护；`sub` 建议为租户内不透明唯一 ID（避免暴露手机号/邮箱等 PII）。

### 4.3 RT 轮换、重放检测与吊销

- **轮换**：每次 `refresh_token` 成功 → 生成新 RT（family 内序号递增）、新 AT、新 jti；旧 RT 标记 `USED` 并立即失效。
- **重放检测（Reuse Detection）**：已 `USED`/`REVOKED` 的 RT 被再次使用 → 判定为泄漏或重放 → **吊销整个 RT 家族** + 强制该用户会话重新认证 + 高优安全告警与审计事件（`token_refresh` 的 `result=risk_reuse_detected`）。
- **`sid → RT 家族集合` 二级索引（本期新增）**：一个 SSO 会话可派生多个 RP 的独立 RT 家族（B2 分支下尤甚）。认证中心以 `sid`（+ sub + tid）建立二级索引，登出/改密/风控时**按 sid 批量吊销该会话下全部 RT 家族**，而非仅单个家族。B1/B2 通用，也是多 RP 场景的正确做法。
- **状态存储**：Redis 存 `rt:{family_id}` 哈希与各 token_hash 状态（TTL = RT 绝对寿命）；DB 落关键持久化兜底【待确认是否需双写】。
- **吊销触发**：登出、改密、管理员强制下线、风控命中、租户停用、客户端注销。
- **jti / 黑名单**：AT 短时效，**默认不进黑名单**（靠 15min 自然过期，避免黑名单膨胀）；仅在登出/紧急吊销时写入短期黑名单（**共享 Redis**，TTL = AT 剩余寿命），**由 API 网关统一消费**；RP 侧用 Back-Channel `logout_token` 的 `sid/sub` 维护本地短期登出集合（TTL = AT 剩余寿命）。**不要求 RP 回连认证中心应用**，因此不破坏 §8.2 故障隔离目标。

### 4.4 单点登录（SSO）与会话

- 认证中心维护**统一 SSO 会话**（服务端，Spring Session + Redis 外置，实例无状态可水平扩展），浏览器持 SSO Cookie（认证中心域第一方）。
- 同一浏览器访问第二个 RP → `/oauth2/authorize` 携带 SSO Cookie → 免输密码直接签发该 RP 的 code（每 RP 独立 client_id 与 redirect_uri）→ 实现 SSO。
- 会话策略【待确认】：空闲 30min（滑动续期）、绝对 8h；SSO 会话与 RT 家族经 `sid` 关联，会话终止即按 sid 吊销全部家族。
- 支持静默认证（`prompt=none` / `/api/v1/auth/session`），失败返回 `login_required` / `interaction_required`。
- **认证中心托管登录页**：密码输入发生在认证中心域，**不由业务 SPA 自建登录表单直传密码**，避免凭据暴露给多个前端与账号枚举面扩散。
- **跨站语义澄清（重要）**：SSO Cookie 在 `/oauth2/authorize` 的**跨站顶级导航 GET** 下按 `SameSite=Lax` 仍可携带，故「跨应用免登」在跨站部署下依然成立；受第三方 Cookie 限制的是 **iframe 子请求**（`check_session_iframe`）与 **`/oauth2/token` 的 fetch 凭据请求**。详见 §4.6 与附录 B-2。

### 4.5 单点登出 SLO

```mermaid
sequenceDiagram
    autonumber
    actor U as 用户
    participant SPA as Vue3 SPA
    participant AS as 认证中心
    participant R as Redis
    participant RP1 as 业务后端 RP1
    participant RP2 as 其他 RP 后续

    U->>SPA: 点击退出
    SPA->>AS: GET /connect/logout<br/>id_token_hint + post_logout_redirect_uri
    AS->>AS: 校验 id_token_hint 与 CSRF
    AS->>R: 销毁 SSO 会话 + 按 sid 批量吊销全部 RT 家族<br/>+ 写 jti 短期黑名单
    AS-->>SPA: 清除 SSO Cookie 与 RT Cookie 并重定向
    AS->>RP1: Back-Channel Logout<br/>POST logout_token 含 sid sub iss jti
    AS->>RP2: Back-Channel Logout 同上
    RP1->>RP1: 验签后销毁本地会话与内存态 Token
    RP1-->>AS: 200 OK
    AS->>R: 记录 logout 与 slo_broadcast 审计事件
    Note over AS,RP2: Front-Channel iframe 仅作兜底<br/>第三方 Cookie 禁用下不可靠，故以 Back-Channel 为主
```

- 主选 **RP-Initiated Logout + Back-Channel Logout**；`logout_token` 必须校验 iss/aud/exp/jti/sid，防伪造与重放；广播失败需重试队列与告警。
- `post_logout_redirect_uri` 必须预注册精确匹配，防开放重定向。
- Front-Channel（iframe）因第三方 Cookie 禁用趋势**降级为兜底**。
- **D-4 全局登出生效率判定句（唯一口径）**：
  > 「全局登出生效 = 认证中心侧 SSO 会话与 RT 家族**即时失效**，且**所有经网关的新请求在下一次校验即被拒绝**（网关 jti 黑名单 + RP `logout_token` 登出集合双通道）；旧 AT 最坏存活窗口 ≤ 15min，由 AT 自然过期兜底。」
  - **判定视角**：主判定为「账号中心侧 SSO 会话与 RT 家族已失效 + 经网关的下一次校验即失败」；**不是**「所有 RP 原子即刻拒绝旧 AT」。
  - **Given** 用户执行全局登出且 Back-Channel 广播送达；**When** 任一 RP 收到携带旧 AT 的新请求；**Then** 网关或 RP 返回 401，且认证中心侧 SSO 会话 / 全部 RT 家族均不可用于换取新 AT；**And** 产生 `logout`（+ `slo_broadcast`）审计事件。
  - **不承诺（验收单排除项）**：① 离线 / 未收到广播的 RP 在 AT 剩余有效期内原子即刻拒绝；② 所有 RP 状态强一致。
  - **兜底四件套**：AT ≤15min 自然过期 + RT 家族已吊销无法续期 + 广播失败重试与告警 + 全量审计留痕。
  - **观测项**（不作通过判定）：「从登出到最后一个 RP 停止接受旧 AT 的时间」，目标 ≤ AT 剩余寿命、最坏 ≤15min。
  - **被否决的更强视角**：「每次业务请求回中心查黑名单」——2000 QPS 全打认证中心、其抖动即全站 401、违背 §8.2 故障隔离；若用户要求「所有 RP 零窗口即刻拒绝」，属变更 BFF 或引入有状态网关校验的新需求，需单列裁决。

### 4.6 会话 / Cookie / CORS / 跨域策略（三分支）

| 项 | B1 主选（同站）策略 |
|---|---|
| SSO Cookie | `HttpOnly + Secure + SameSite=Lax`（授权码重定向为顶级 GET 导航，Lax 可携带；同站可收紧 Strict）+ `__Host-` 前缀 + Domain 锁认证中心域 + Path=/ |
| RT Cookie | `HttpOnly + Secure + SameSite=Lax` + `__Host-` 前缀 + Path 收敛 `/oauth2/token` |
| AT | **仅浏览器内存**（Pinia），禁止 localStorage / sessionStorage / IndexedDB / 可读 Cookie / URL |
| CSRF | 授权码 `state` 绑定校验、`nonce` 绑定 id_token、PKCE（public client 无 secret）、SameSite、敏感端点自定义头 + Origin 校验、登出端点 CSRF Token |
| CORS | **网关统一处理**；精确 origin 白名单（来自客户端注册 allowed_origins），**禁止 `*`**；`Allow-Credentials: true` 时必须回显具体 origin；仅放行必要方法与头（Authorization / Content-Type / X-Request-Id）；预检缓存；后端不下放 CORS |
| 安全响应头 | HSTS（TLS 1.2+ 强制）、CSP、X-Content-Type-Options、Referrer-Policy: no-referrer、Permissions-Policy、框架默认转义 |

**Q-18 三分支决策（【待确认 · 开工前阻塞第一位】）**

- **分支 1（主选 · 同站子域部署）**：SPA 与认证中心同一 eTLD+1 子域 → SSO/RT Cookie 为第一方，`SameSite=Lax` 可行，静默认证与免登成立。这是唯一同时满足「RT 不出浏览器」与「免登体验」的方案，**建议主理人据此拍板**。
- **分支 2（降级 A · 跨站且域名不可改）**：RT 改由**前端内存持有** + 严格轮换/重放检测 + 设备绑定；`/token` 走 CORS 精确白名单、`Allow-Credentials: false`、不依赖凭据 Cookie。代价：RT 暴露给 JS，须齐备下列**必选补偿控制**并经安全评审批准：
  1. RT 仅存 JS 内存；**禁止** localStorage / sessionStorage / IndexedDB / 可读 Cookie / URL / 全局变量；页面刷新后不恢复 RT，改走重新授权或顶级导航静默认证。
  2. RT 每次使用必轮换 + 旧 RT 复用吊销整个家族（reuse detection），服务端记录 family_id / token_hash / **sid**。
  3. **设备/浏览器绑定**：RT 家族绑定设备指纹 + UA 粗粒度 + client_id，跨设备使用拒绝。
  4. `/oauth2/token` CORS 精确 origin 白名单、`Allow-Credentials: false`、`withCredentials=false`、禁止 `*`。
  5. **CSP 严格化**：`script-src 'self'` + nonce/strict-dynamic，禁 `unsafe-inline` / `unsafe-eval`；`object-src 'none'`；`base-uri 'none'`；`frame-ancestors` 限制；`connect-src` 仅网关/认证中心域；启用 Trusted Types。
  6. **禁止第三方脚本 / 外部 CDN 脚本**；全部前端依赖自托管 + **SRI** + 依赖锁定与 SCA 扫描。
  7. 框架默认转义、输出编码、DOM XSS 消毒（富文本用 DOMPurify 白名单）。
  8. **HSTS + HTTPS 强制 + Referrer-Policy: no-referrer**，防 URL/Referer 泄漏。
  9. 日志与前端 RUM 埋点**脱敏**：禁止打印/上报 Token、code、code_verifier、密码；只记事件与耗时。
  10. AT 15min 短时效不变；RT 家族可被服务端按 sid 即时吊销。
  11. **安全评审批准**为该分支准入门槛（gate），未批准不得启用；登记残余风险「XSS 可窃取内存态 RT」。
  - 可选增强（不进 AC 硬门槛）：DPoP（RFC 9449）绑定 Token 与密钥【待确认】。
- **分支 3（演进 · BFF）**：非本期，见 §10.3。
- **明确排除**：`check_session_iframe` / iframe 内 `prompt=none` **同样依赖认证中心域 Cookie 在 iframe 中可读，跨站下受第三方 Cookie 限制，不能作为跨站场景的解药**；但**不排除** `/oauth2/authorize` **跨站顶级导航**的 `prompt=none`（Lax Cookie 可携带），见 §4.4 与附录 B-2。
- **冻结标记**：Q-18 结论出来前，§4.1 刷新时序、§4.4 静默认证、§4.6 Cookie 策略一并标「待域名同站方案确认后冻结」；免登成功率 ≥99.9% / 免登 P95 ≤2s 同标待冻结。

### 4.7 密钥 / JWKS 轮换

- 签名算法 RS256（RSA-2048）或 ES256；`kid` 标识；AT / id_token / logout_token 可使用不同密钥隔离影响面。
- 私钥存 KMS/Vault，**禁止硬编码、禁止入代码库、禁止落业务库**；认证中心加载固定密钥（**替换 SAS 默认内存生成 JWK**）；资源服务器仅拉公钥。
- 标准端点：`/.well-known/openid-configuration`、`/.well-known/jwks.json`（或 `/oauth2/jwks`）。
- **常规轮换（零中断）**：① 生成新密钥并先把**新公钥**发布到 JWKS（双 kid 并存）→ ② 切换签发使用新 kid → ③ 旧公钥保留至「旧 AT 最长寿命 + 缓冲」后下线 → ④ 全程新旧 Token 均可校验。**重叠期内旧 kid 签发的、仍在有效期内的 AT 必须继续通过校验**，否则与「在线用户会话不中断」冲突；仅在重叠期结束、旧公钥移出 JWKS 后，该 kid 令牌才不再通过校验；全程产生 `key_rotate` 审计事件。
- **紧急轮换（密钥泄漏，允许中断）**：立即下线旧公钥 + 相关 AT 写入 jti 黑名单 + 吊销 RT 家族强制重认证 + 高优告警与审计，**明确允许在线会话中断**，与常规轮换区分。
- 轮换周期 90 天 + 泄漏时紧急轮换【待确认】；消费端缓存 JWKS，遇未知 kid 触发强制刷新，刷新失败沿用上一版缓存 + 告警。
- 敏感声明：HTTPS 已足够，JWE 加密列为可选增强【待确认】，本期不引入。

### 4.8 关键配置项骨架（仅结构，不含实现代码）

| 配置域 | 关键键（示意） |
|---|---|
| OIDC Provider | `issuer`、`client.{id}.redirect-uris`、`allowed-origins`、`post-logout-redirect-uris`、`scopes`（全部精确白名单，禁止通配） |
| Token | `at.ttl=15m`、`id-token.ttl=5m`、`rt.idle=7d`、`rt.absolute=30d`、`rt.rotation=true`、`rt.reuse-detection=true`（均【待确认】） |
| 会话 | `sso.idle=30m`、`sso.absolute=8h`、`cookie.same-site`、`cookie.prefix=__Host-`（均【待确认】） |
| 密钥 | `jwk.kms-key-id`、`jwk.rotation-days=90`、`jwk.overlap-window` |
| 风控 | `ratelimit.{account\|ip\|tenant\|global}`、`captcha.trigger=adaptive`、`lockout.policy`（阈值【待确认】） |
| 隔离 | `tenant.required-claim=tid`、`tenant.strict-object-ownership=true` |
| 审计 | `audit.retention-days>=180`、`audit.async=true`、`audit.sensitive-fields.mask`（留存期【待确认】） |

---

## 5. 多租户隔离方案

### 5.1 租户模型（概念）

`tenant（租户：状态/套餐/配置/品牌/密码与会话策略）` → `user（全局用户，PII 最小化）` → `membership（user × tenant × 角色，支持一人多租户）` → `credential（本期仅 password；为手机号/社交登录预留可插拔 identity 记录）` → `oidc_client（按租户或平台登记 RP）`。唯一约束必须带 `tenant_id`（如 `(tenant_id, username)` 唯一）。

### 5.2 四维隔离

| 维度 | 方案 | 关键控制点 |
|---|---|---|
| **数据** | 主选**共享库 + 共享表 + `tenant_id` 行级隔离** | ORM 拦截器/Hibernate Filter/MyBatis 拦截器**自动注入** `WHERE tenant_id = :current`，禁止裸 SQL 绕过；唯一索引、联合查询、分页、导出强制带 tid；CI 静态扫描检查漏加 tid；慢查询按 tid 打标 |
| **缓存** | Redis key 强制租户前缀 `tenant:{tid}:...` | 会话、RT 家族、jti 黑名单、限流计数、验证码按 tid 分；跨租户共享对象须显式白名单；禁止由客户端输入拼接 key |
| **Token 声明** | AT 携带签名保护的 `tid` | 网关/资源服务器强制校验 `Token.tid == 上下文 tid == 资源 owner tid`；**不接受请求头覆盖**；scope 按租户套餐裁剪 |
| **租户识别与切换** | 登录时按子域 / 登录页选择 / 邀请码识别 → 写入 SSO 会话与 Token.tid | 网关按 Host 做路由与品牌展示，**鉴权只认 Token.tid**；单用户多租户由 membership 决定可切换列表；**切换租户 = 重新授权换发新 Token**，不原地改声明，且需重新鉴权/风控，禁止静默跨租户 |

**隔离强度分级（演进）**：共享表 → 独立 schema → 独立库/专属实例（大客户、数据出境或强合规）【待确认是否有此类客户】。路由键统一 `tenant_id`。
**被否决方案**：**每租户独立数据库（本期全量采用）** —— 租户数未知【待确认】，连接数/备份/升级/迁移/跨租户运营成本随租户数线性爆炸，MVP 不可承受；仅作大客户专属演进。

### 5.3 越权防护
- 水平越权：每个对象访问做 `owner + tid` 双重归属校验；ID 用不可枚举 ID（UUID/雪花）降低 IDOR，但**不依赖不可枚举性作为唯一防线**。
- 垂直越权：RBAC + scope 双重校验；平台管理员与租户管理员权限严格分离，管理端接口单独鉴权。
- 跨租户访问返回 **404 而非 403**，防资源存在性探测。
- 租户停用/成员移除即时生效 → 依赖短 AT + RT 吊销 + 权限实时查询，不依赖长时效 Token 内角色。

### 5.4 数据存储分工概要（只给分工与方向，详细建模交数据建模/DBA）

| 数据 | 存储 | 隔离 | 保留 |
|---|---|---|---|
| 用户/租户/成员/凭据摘要/客户端注册 | MySQL 8（云 RDS 主备 + 只读副本） | `tenant_id` 行级 | 【待确认】 |
| SSO 会话 / RT 家族哈希 / sid 索引 / jti 黑名单 / 验证码 / 限流 / JWKS 缓存 / SLO 广播 | Redis 7 集群 | key 前缀 `tenant:{tid}:` | TTL 驱动 |
| 签名私钥 | KMS / Vault | 平台级，最小权限 | 版本化 + 轮换归档 |
| 审计日志 | **独立审计库 / 日志平台，append-only**（可选 WORM / 哈希链防篡改） | 带 tid 标记 | ≥180 天【待确认】 |
| 头像 / 导出 / 归档 | 对象存储（服务端加密 + 生命周期） | 按 tid 前缀 | 【待确认】 |
| 指标 / 链路 / 运维日志 | Prometheus / OTel Collector / 日志平台 | 平台级 | 【待确认】 |
| 业务数据（二三步） | 业务库（本期占位，同样按 tid 隔离） | 同上 | 【待确认】 |

---

## 6. 接口契约摘要（OpenAPI 风格）

> 契约原则：**先冻结契约再实装**，二三步直接复用；所有端点经网关统一 CORS / 限流 / trace_id；错误响应统一 `{code, message, trace_id, details?}`；OIDC 端点遵循 OAuth2/OIDC `error` 规范；写操作幂等键、审计旁路。

### 6.1 认证中心（OIDC Provider）

| 方法 | 路径 | 用途 | 鉴权要求 | 同步/异步 | 主要错误码 |
|---|---|---|---|---|---|
| GET | `/.well-known/openid-configuration` | OIDC 发现元数据 | 匿名 | 同步 | — |
| GET | `/.well-known/jwks.json`（或 `/oauth2/jwks`） | JWKS 公钥（含 kid） | 匿名 | 同步 | — |
| GET | `/oauth2/authorize` | 授权端点，授权码 + PKCE(S256)，携 SSO Cookie 免登 | 交互会话 / SSO Cookie | 同步（重定向） | `invalid_request` / `unauthorized_client` / `access_denied` / `login_required` / `interaction_required` |
| POST | `/oauth2/token` | 令牌端点：`authorization_code`（带 code_verifier）/ `refresh_token` | public client + PKCE；refresh 携 RT（B1 Cookie / B2 请求体） | 同步 | `invalid_grant`（含 PKCE 失败、code 复用、RT 重放）/ `invalid_client` / `invalid_request` |
| POST | `/oauth2/revoke` | 令牌吊销 | 客户端认证 | 同步 | `invalid_client` / `invalid_request` |
| POST | `/oauth2/introspect` | 令牌内省（供内部服务 / 后续 AI 网关校验 opaque 令牌） | 服务间 client_credentials + mTLS | 同步 | `invalid_client` |
| GET | `/userinfo` | OIDC UserInfo | Bearer AT（scope `openid profile`） | 同步 | 401 `invalid_token` |
| GET | `/connect/logout` | RP-Initiated Logout | `id_token_hint` + CSRF | 同步 | `invalid_request` |
| POST | `/connect/backchannel-logout` | 校验 `logout_token`（本期主要作为**发出方**） | logout_token 验签 | 同步 | 400 / 401 |
| GET | `/api/v1/auth/session` | SSO 会话状态查询 / 静默认证辅助 | SSO Cookie | 同步 | 401 |

### 6.2 账户与租户

| 方法 | 路径 | 用途 | 鉴权要求 | 同步/异步 | 主要错误码 |
|---|---|---|---|---|---|
| POST | `/api/v1/accounts/register` | 注册（**本期 Won't，Q-04 待确认**） | 匿名 + 风控令牌 | 同步 | 409 / 422 / 429 |
| POST | `/api/v1/accounts/password/forgot` / `/reset` | 找回/重置密码 | 匿名 + 一次性令牌（统一响应防枚举） | 同步 / 异步通知 | 429 / 422 |
| POST | `/api/v1/auth/logout` | 触发全局登出（SPA 侧兜底入口） | SSO Cookie + CSRF | 同步 + 异步广播 | 401 |
| GET/POST | `/api/v1/tenants` | 租户查询/开通 | **平台管理员** | 同步 | 403 |
| GET/POST/DELETE | `/api/v1/tenants/{tid}/members` | 成员与角色管理 | 租户管理员 | 同步 | 403 / 404 |
| POST | `/api/v1/tenants/{tid}/switch` | 切换当前租户（**换发新 Token**） | 已登录 + membership 校验 + 风控 | 同步 | 403 |
| GET | `/api/v1/tenants/{tid}/audit-events` | 审计事件检索 | 租户管理员 / 审计员 | 同步 | 403 |
| GET/POST | `/api/v1/clients` | OIDC 客户端注册（redirect_uri、allowed_origins、logout URI、scope） | 平台管理员 | 同步 | 403 |

### 6.3 业务后端与 AI 网关（占位 / 预留）

| 方法 | 路径 | 用途 | 鉴权要求 | 同步/异步 | 主要错误码 |
|---|---|---|---|---|---|
| GET | `/api/v1/me` | 当前用户档案与所属租户 | Bearer AT（scope `profile`）+ tid | 同步 | 401 / 403 |
| * | `/api/v1/{resource}` | 业务资源（二三步实装） | Bearer AT + tid + 对象归属 + RBAC | 同步 | 401 / 403 / 404 / 429 |
| POST | `/api/v1/ai/invoke` | 智能体调用（**预留，后续迭代**） | Bearer AT + 租户配额 + 审计 | 同步请求 / 流式响应 | 401 / 403 / **429 配额** / 504 |
| GET | `/api/v1/ai/quota` | 租户 AI 配额与用量 | 租户管理员 / 平台 | 同步 | 403 |

### 6.4 错误码与鉴权规范
- **OIDC 标准错误**：`invalid_request` / `invalid_client` / `invalid_grant` / `unauthorized_client` / `access_denied` / `unsupported_grant_type` / `invalid_scope` / `login_required` / `interaction_required`（附 `error_description`、`state` 原样回传）。
- **HTTP 语义**：400 参数、401 未认证/`invalid_token`、403 越权（含跨租户）、404 资源不存在（**跨租户访问返回 404 而非 403**）、409 冲突、422 校验失败、429 限流/配额、5xx 服务异常。
- **统一错误体**：`{code, message, trace_id, details?}`；`trace_id` 由网关注入并贯穿全链路与审计。
- **禁止**：错误信息回显账号是否存在、堆栈、Token、密码、内部主机名。

---

## 7. 安全架构

### 7.1 公网攻防逐项对策

| 威胁 | 对策 | 验证方式 |
|---|---|---|
| 撞库 / 暴力破解 / 凭据填充 | **四级限流**（账号 + IP + 租户 + 全局，阈值【待确认】）、指数退避与临时锁定、风险触发式验证码、Argon2id 或 bcrypt(cost≥10) 加盐哈希、密码长度优先 + 弱口令/泄密库校验【可选需合规评估】、设备指纹/异地/UA 异常检测、WAF 机器人识别、**统一错误文案与恒定响应时序防账号枚举**、注册/找回统一响应 | 压测 + 渗透（枚举/限流绕过/验证码绕过） |
| CSRF | 授权码 `state` 绑定校验、`nonce` 绑定 id_token、PKCE（public client 无 secret）、SameSite Cookie、Origin/自定义头校验、登出与管理端点 CSRF Token | 渗透（跨站授权请求、登出 CSRF） |
| XSS | 框架默认转义 + 输出编码、**CSP（script-src 'self' + nonce，禁 unsafe-inline）**、Token 全部 HttpOnly/内存不暴露给 JS、Trusted Types、富文本消毒、依赖 SRI、**禁止 Token 落 localStorage**、日志与页面不回显 Token | 前端安全扫描 + 渗透（窃取 Token） |
| Token 泄漏 | AT 15min + 内存存储、RT 轮换 + 重放检测、**禁止 URL 携带 Token**、Referrer-Policy、全链路日志脱敏、HTTPS + HSTS、内部服务 mTLS、紧急吊销与强制重认证；**DPoP 绑定列为可选增强**【待确认】 | 日志审计抽查 + 渗透 |
| 重放 | PKCE(S256)、一次性 authorization code、`state`/`nonce`/`jti`、RT reuse detection、注销令牌 jti 去重、时间戳与时钟容忍、写操作幂等键 | 重放测试（复用 code / 旧 RT / 旧 logout_token） |
| 越权（水平/垂直/IDOR/跨租户） | §5 全项：`tid` 强制注入与三重一致性校验、对象 `owner+tid` 归属校验、RBAC + scope、管理端权限分离、跨租户返回 404、网关拒绝客户端租户头覆盖 | 多租户越权用例矩阵 |
| 密钥管理 | KMS/Vault 托管、非对称签名、JWKS 重叠期轮换（§4.7）、最小权限与访问审计、私钥不出 KMS/不入库/不入代码库、静态数据加密（DB TDE + PII 字段级加密【待确认】）、紧急轮换预案与演练 | 密钥轮换演练 + 配置审计 |
| 审计日志 | 结构化 JSON、append-only 独立存储（可选 WORM/哈希链）、覆盖 §7.3 L1 全部 10 类；字段 `ts, actor, tid, action, result, ip, ua, trace_id, risk_flags`；**脱敏**（不记密码、完整 Token、完整手机号/证件号）、留存 ≥180 天【待确认】 | 审计完整性与不可篡改抽查 |
| 隐私合规（个人信息保护法） | 最小必要收集、登录/注册页告知同意与隐私政策、数据分类分级（PII 加密/掩码）、用户权利（查询/更正/删除/注销/导出）、默认脱敏展示、数据保留与删除策略、第三方 SDK 合规审查、数据出境与 GDPR【待确认】、DPIA【待确认】、等保测评【待确认级别】 | 合规 Checklist + 法务评审 |
| 注入 / SSRF / 供应链 | 参数化查询与 ORM、输入校验、依赖 SCA/SAST/DAST、镜像扫描；**SSRF 主要面向后续 AI 工具调用，本期在边界层预留出网白名单要求** | CI 安全门禁 |

### 7.2 OAuth / OIDC 专项防攻击
- `redirect_uri` **精确注册、精确匹配**，禁止通配、禁止 fragment、禁止开放重定向；`post_logout_redirect_uri` 同理。
- **强制 PKCE(S256)**，禁用 `implicit` 与 `password(ROPC)` 模式；public client 不下发 client_secret。
- authorization code **一次性 + 短时效（建议 ≤60s【待确认】）+ 绑定 client_id/redirect_uri/tid/code_challenge**。
- 防 **Mix-Up 攻击**：校验 `iss` 与 `state` 与 client 的绑定关系。
- `id_token` 校验 `iss/aud/exp/nonce/auth_time`；`logout_token` 校验 `iss/aud/exp/jti/sid`。
- 客户端注册需审核，scope 最小化；内省端点仅对内部服务开放（mTLS + client_credentials）。

### 7.3 审计与合规落地（A-6 最终枚举）

**L1 关键安全审计事件（本期 Must，验收分母 = 10，唯一最终枚举）**
`login_success` / `login_fail` / `logout` / `token_issue` / **`token_refresh`** / `token_revoke` / `password_change` / `tenant_switch` / `member_role_change` / `key_rotate`

- **分母唯一性规则**：分母只数**事件类型**；成功 / 失败 / 限流 / 重放命中统一由字段 `result` 表达（`success|fail|rate_limited|risk_reuse_detected`），**不再把结果拆成新事件类型**。`rt_reuse_detected` 作为 `token_refresh` 的 `result` 值，不独立成事件。
- **验收判定口径**：「L1 共 10 类原子事件，每类至少产生一条；字段 `ts/actor/tid/action/result/ip/ua/trace_id` 完整、敏感字段已脱敏、可按 `tid + trace_id` 在审计库检索；10 类全覆盖即覆盖率 100%。」
- **L2 扩展事件（不进 L1 分母，但须落审计库可检索）**：`slo_broadcast`、`client_register_change`、`password_reset`、`force_logout`、`tenant_config_change`、`account_register`（若 Q-04 改判）、`mfa_*`（后续迭代）。
- **补 `token_refresh` 的理由**：RT 轮换 + 重放检测是本期核心安全机制（US-06/US-11 的验收对象），若无此事件，「旧 RT 复用吊销整个 RT 家族」无法举证，覆盖率 100% 不可判定。故最终枚举为 **10 类而非 9 类**，此为唯一分母，不留二选一。
- 审计写入**异步旁路**，失败不阻塞登录主链路但需重试与告警；审计库与业务库权限分离、业务账号无删除权限；账户注销需联动 PII 删除/匿名化与审计留痕（平衡需法务确认【待确认】）。
- **埋点分两层**：前端 RUM 体验埋点（算成功率与 P95）与服务端结构化安全审计事件（算覆盖率与合规举证）分通道，不重复采集。

### 7.4 AI 能力接入边界（预留）与大模型调用治理原则

| 项 | 边界设计 |
|---|---|
| 形态 | **独立 AI 网关服务**，与认证中心/业务解耦；供应商密钥仅在其内部托管，**绝不下发前端** |
| 身份 | 复用 OIDC AT（`aud` 含 ai-gateway 或走 Token Exchange【后续】）；用 `tid` 做租户归属与计费归集；不直连用户库 |
| 工具调用 | 统一 Tool/Function 代理，工具白名单 + 参数校验 + 出网白名单（SSRF 防护）+ 最小权限凭据；禁止模型直接触达内网 |
| 配额与审计 | 租户级 QPS/并发/Token 预算配额；每次调用记录 tid、模型、用量、成本、耗时、结果、脱敏后的 prompt/响应摘要；按 tid 计量与告警 |
| **超时** | 分级超时：连接超时 / 首 Token 超时 / 总时长上限（建议值【待确认】）；流式响应心跳与断连检测；网关硬超时兜底，禁止无限等待 |
| **重试** | 仅对幂等且可重试错误（429 / 5xx / 网络抖动）重试；指数退避 + 抖动、最大次数上限、熔断；**不得对已产生副作用或已计费的部分盲目重试**；重试须带同一 `trace_id` 与幂等键 |
| **降级** | 配额超限 → 明确 429 + 排队上限；供应商故障 → 备用模型/供应商降级、热点结果缓存、兜底话术；熔断打开时快速失败；认证中心故障时 AI 调用一并熔断（不绕过鉴权） |
| **成本控制** | 单请求 `max_tokens` 上限、模型分级路由、租户日/月预算与硬熔断、用量实时计量与超额告警、按 tid 成本归集与报表、缓存复用与批量合并 |

---

## 8. 非功能性目标（假设值，全部【待确认】）

### 8.1 容量与性能基线（D-1 唯一口径，文档不出现双基线）

| 指标 | 假设值 |
|---|---|
| 注册用户 / 租户数 | 10 万 / 500 |
| DAU / 日登录次数 | 1 万 / 3~5 万 |
| 登录峰值 / 业务 API 峰值 | 200 QPS / 2000 QPS |
| 认证服务月度可用率 | ≥ 99.95% |
| RPO / RTO | ≤ 5min / ≤ 30min |
| 服务端认证 P95 / `/oauth2/token` P95 / 本地 JWT 校验 P99 | ≤ 800ms / ≤ 200ms / ≤ 20ms |
| 端到端登录 P95 / SSO 免登 P95 | ≤ 1.5s / ≤ 2s（含公网 RTT 与前端渲染；**免登两项待 Q-18 域名方案确认后冻结**） |
| SSO 免登成功率 | ≥ 99.9%（**待 Q-18 域名方案确认后冻结**） |

### 8.2 非功能性目标表

| 维度 | 目标（假设值） | 实现手段 | 验证方式 |
|---|---|---|---|
| **性能** | §8.1 各 P95/P99；JWKS 缓存命中率 ≥99% | AT 本地验签免远程调用、Redis 承载会话/RT/黑名单、DB 索引按 `(tenant_id, ...)`、密码哈希成本参数压测校准、审计异步化、静态资源 CDN | 全链路压测、P95/P99 报表、慢查询与哈希成本基准 |
| **可用性** | 月度可用率 ≥99.95%【待确认】；**认证中心故障期间已签发 AT 的业务访问不受影响**（直至 AT 过期） | 认证中心无状态化（会话外置 Redis）、多可用区多副本、网关/DB/Redis 高可用、限流熔断、**优雅降级**（风控/验证码降级为宽松但不关闭认证、审计异步不阻塞主链路、JWKS 刷新失败沿用缓存 + 告警）、故障隔离 | 故障注入、降级演练、SLA 月度统计 |
| **扩展性** | 认证中心/网关/业务服务均可水平扩展；10× 用户量无需重构核心链路 | 无状态服务 + Redis Cluster 分片 + DB 只读副本 → 后续按 `tenant_id` 分库分表；AI 网关独立伸缩 | 水平扩容演练、10× 容量模型推演 |
| **可观测性** | 三大支柱全覆盖；关键事件 100% 埋点；trace_id 贯穿网关→认证中心→业务→审计 | 结构化 JSON 日志、Prometheus 指标、OTel 链路追踪；关键指标：登录成功率/失败率、限流触发量、Token 颁发/刷新/吊销量、**RT 重放检测命中数**、JWKS 刷新与未知 kid、P95/P99、风控拦截、审计事件量、SLO 广播失败数；告警：失败尖峰、密钥临近过期、Redis/DB 异常、注销广播失败 | 监控大盘 + 告警演练 + 日志检索抽检 |
| **灾备 / 安全** | RPO ≤5min、RTO ≤30min【待确认】；见 §7 | DB 每日全量 + binlog 增量 / 云 RDS PITR；Redis 持久化 + 主从；密钥版本化备份与恢复演练；跨可用区部署；备份加密；**降级预案**：认证中心不可用 → 存量 AT 继续服务、新建会话暂停、SLO 广播排队重试 | 备份恢复演练（季度）、灾备切换演练、预案评审 |

---

## 9. 成本与实施排期建议（Q-02：非本次交付承诺）

> **Q-02 裁决**：本次交付 = 三步全量【设计文档 / 交付方案】，**不是三步实现上线**。本节全部为「若进入实施阶段」的**实施排期建议与成本估算框架**，不构成上线承诺；所有数字均为「带假设前提的区间量级」，用户确认 §0.2 假设后必须重算。

### 9.1 假设前提清单
人力假设（用于估算，非事实）：后端 2、前端 1、测试 1、DevOps 0.5、产品/架构兼职；团队熟悉 Spring Boot 但对 OIDC/SAS 有学习曲线【待确认】。上线日期、预算、云厂商与商务折扣、等保级别、GDPR/数据出境、并发与注册用户量、租户规模均未给出【待确认】。**不纳入本节估算**：等保测评与整改、商业渗透测试、MFA/通知服务采购、AI 网关实装、二三步实现。

### 9.2 人力 WBS 估算框架（单位：人日区间）

| WBS | 交付物 | 相对工作量 | 主要浮动因子 |
|---|---|---|---|
| W1 架构与契约冻结 | 本卷 + OpenAPI 契约 + 威胁建模 | 5~8 | 【待确认】回收速度、Q-18 结论 |
| W2 基础设施 | 容器/K8s、CI/CD、网关、CORS、WAF 联动、配置与密钥托管 | 5~10 | 是否已有云平台、运维能力 |
| W3 用户与租户中心 | 领域模型、凭据校验、成员/角色、租户配置、客户端注册、tid 强制隔离 | 10~16 | 是否开放自助注册、隔离分级 |
| W4 认证中心基础 | SAS 集成、持久化 JWK、OIDC 端点、托管登录页、SSO 会话 | 10~16 | SAS 学习曲线、登录页定制 |
| W5 Token 体系 | 声明定制、RT 轮换 + 重放检测、sid 索引、jti 黑名单、JWKS 轮换 | 8~13 | §2.3 自研扩展点复杂度 |
| W6 SLO | RP-Initiated + Back-Channel 广播、logout_token、重试与兜底 | 5~8 | RP 数量【待确认】 |
| W7 前端 | SPA 授权发起、state/nonce/PKCE、AT 内存、静默刷新、路由守卫、登出、错误态 | 8~13 | 组件库与设计稿、Q-18 分支 |
| W8 安全加固与风控 | 四级限流、验证码、密码策略、账号枚举防护、安全响应头、CSP | 6~10 | 设备指纹/泄密库校验 |
| W9 审计与合规 | 事件模型（L1 10 类）、异步落库、脱敏、留存、隐私同意与用户权利接口 | 6~10 | 等保级别、留存期、DPIA |
| W10 可观测性 | 日志/指标/链路埋点、大盘、告警 | 4~7 | 是否已有监控平台 |
| W11 联调 / 压测 / 渗透 / 验收 | 全链路压测、越权矩阵、重放与轮换测试、安全加固整改 | 8~15 | 压测轮次、渗透整改轮次 |
| **关键路径量级** | M0→M5 | **约 6~10 周**（基于上述人力假设与并行度）【待确认】 | 强依赖【待确认】项回收与人力到位；不含等保测评/第三方渗透周期 |

### 9.3 云资源成本框架（分档，不给金额）

| 资源项 | MVP 起步形态 | 扩容触发 | 成本驱动因子 |
|---|---|---|---|
| 计算（K8s / 容器） | 认证中心 2~3 副本 + 网关 2 副本 + 应用 2 副本，多可用区 | 登录峰值 > 假设值 / P95 超标 | 副本数、规格、多可用区冗余 |
| 数据库 | 云 RDS 主备 + 1 只读副本 | 读放大 / 数据量 / 租户数 | 规格、存储、备份与 PITR 保留期 |
| 缓存 | Redis 主从（或单分片 Cluster） | 会话量 / 限流计数增长 | 内存容量、分片数 |
| 对象存储 / CDN | 按量（本期量极小） | 头像/归档量 | 存储量 + 出网流量 |
| WAF / KMS / 日志平台 | 云托管基础版 | 攻击量 / 审计留存期 | **审计留存 ≥180 天是日志成本主因**【待确认】 |
| 带宽 / 出网 | 按量 | DAU / 静态资源 | 出网流量 |
| AI 网关 / 模型调用 | **本期 0** | 后续迭代启用 | 按 tid 的 Token 用量，受 §7.4 成本控制约束 |

单价与折扣取决于云厂商与商务【待确认】；成本非线性增长主要来自日志存储、DB 规格、WAF 与出网带宽。建议「MVP 最小档 → 增长档 → 规模化档」三档滚动预算，每档以压测结果为扩容依据，不预先超配。

### 9.4 里程碑与三步走衔接

| 里程碑 | 退出条件 | 与三步走关系 |
|---|---|---|
| M0 架构与契约冻结 | 本卷评审通过 + OpenAPI 契约冻结 + A 类【待确认】回收（Q-18 优先） | ①SSO 起点；同时锁定②③步接口，避免返工 |
| M1 认证中心可用 | 授权码+PKCE 全流程可登录、SSO 会话、托管登录页 | ① |
| M2 Token 体系 | AT/RT 轮换、重放检测、sid 索引、JWKS 轮换、黑名单 | ① |
| M3 隔离与安全 | 多租户四维隔离 + 越权矩阵通过 + 四级限流 + SLO | ① |
| M4 审计与可观测 | L1 10 类事件全覆盖 + 大盘告警 + 合规基线 | ① |
| M5 联调压测验收 | 压测达标 + 渗透整改关闭 + 验收标准通过 | ①交付，②③步可基于已冻结契约开工 |

**②③步衔接要点**：SPA 与 API 通过网关解耦；业务后端先以资源服务器占位并冻结 `/api/v1/*` 契约；前端页面重构不触碰认证中心；AI 边界以虚线模块预留，启用时不改动认证核心。Q-01 切分对契约冻结与 ② 页面并行的影响见附录 A。

---

## 10. 决策与权衡、演进路径、风险与待确认

### 10.1 被否决方案汇总（明确写出，供裁决引用）

| # | 被否决方案 | 否决原因 |
|---|---|---|
| 1 | **Keycloak / 商业 IdP 产品** | 与「自建账号中心」形成双用户体系；多租户/风控/品牌定制受限；独立组件与运维面；与 Java 单栈不一致 |
| 2 | **从零自研 OIDC 全套** | 协议正确性与攻击面安全审计成本极高，重复造轮子 |
| 3 | **Spring Boot 2.x + Spring Security OAuth2（旧 AS）** | 已停止维护/不再演进，安全更新风险 |
| 4 | **React + Next.js / Vue2 / jQuery 多页** | 用户已定 Vue3；SSR 在纯 SPA+OIDC 无收益；Vue2 已 EOL |
| 5 | **本期引入独立 BFF** | 与既定「SPA + PKCE + AT/RT」模型语义互斥，新增有状态服务与运维成本；**已冻结不做，仅作演进触发（§10.3），非阻塞** |
| 6 | **本期全量微服务拆分** | 团队规模/运维能力未知【待确认】，分布式事务与治理成本远超收益（仅认证中心独立） |
| 7 | **Kafka / Elasticsearch 集群** | 本期无对应量级与检索需求；以领域事件 + Redis Pub/Sub + DB 检索替代 |
| 8 | **每租户独立数据库（全量）** | 连接/备份/升级/迁移成本随租户数线性爆炸；仅作大客户专属演进 |
| 9 | **全量 Serverless / FaaS** | Java 冷启动、SSO 有状态会话与 OAuth 交互不契合 |
| 10 | **JWT 型 Refresh Token（无状态）** | 无法即时吊销，与登出/改密/风控要求冲突 |
| 11 | **AT 长期有效 + 全量 jti 黑名单** | 黑名单膨胀；改用短 AT + 按需短期黑名单 |
| 12 | **implicit / ROPC 密码模式** | 已被 OIDC 最佳实践废弃，Token 暴露与凭据直传风险 |
| 13 | **AT/RT 落 localStorage** | XSS 可批量窃取；改内存 + HttpOnly Cookie |
| 14 | **Front-Channel iframe 作为 SLO 主机制** | 第三方 Cookie 禁用趋势下不可靠；改以 Back-Channel 为主 |
| 15 | **MongoDB / Memcached / 本地磁盘存储** | 分别不契关系模型 / 数据结构单一 / 不可扩展不合规 |
| 16 | **Kong / APISIX 自建网关集群（本期）** | 无异构治理需求，MVP 过重；SCG 与 Java 栈一致 |
| 17 | **每次业务请求回中心查黑名单（登出零窗口强视角）** | 2000 QPS 全打中心、抖动即全站 401、违背 §8.2 故障隔离 |
| 18 | **iframe 内 `prompt=none` / `check_session_iframe` 作为跨站静默认证解** | 跨站受第三方 Cookie 限制；但**跨站顶级导航**的 `prompt=none` 仍可用（§4.4） |

### 10.2 关键权衡说明
1. **买协议 vs 买产品**：SAS 买下 OIDC 协议正确性，把自研预算投在业务差异化；Keycloak 买开箱功能但失去定制与单用户体系。
2. **安全性 vs 交付复杂度**：BFF 更安全但与用户拍板模型冲突；本期选 SPA 直连 + 强 Token 防护，BFF 作为触发式演进。
3. **隔离强度 vs 成本**：共享表 + `tenant_id` 强制注入成本最低、隔离依赖工程纪律；独立库隔离最强但成本爆炸。
4. **即时吊销 vs 无状态扩展**：opaque RT + 服务端状态牺牲部分无状态性，换取登出/风控确定性。
5. **本期不做 vs 预留边界**：AI 网关、MFA、社交登录、外部 IdP 均不实装但留抽象，避免二三步推倒重来。

### 10.3 演进路径与触发条件

| 触发条件 | 演进动作 | 成本估计（相对量级） |
|---|---|---|
| 用户/并发达假设值 10×，登录 P95 超标 | 认证中心/网关水平扩容、Redis 分片、DB 只读副本 → 按 `tid` 分库分表 | 中 |
| 强合规/大客户专属隔离诉求 | 租户分级路由：独立 schema → 独立库/专属实例 | 高（数据迁移 + 多套运维） |
| **安全评审要求 Token 不出浏览器** | **引入 BFF，重做 §4 链路与 Cookie 策略（非本期阻塞项）** | **高（核心链路重构）** |
| 业务模块变多、团队扩张到多组并行 | 模块化单体 → 按边界拆服务（用户与租户中心优先独立） | 中高 |
| 审计事件量/SLO 广播量显著增长 | 引入 RocketMQ/RabbitMQ + OpenSearch 审计检索 | 中 |
| 启用智能体能力 | 实装 AI 网关（§7.4），接入模型供应商、配额与计费 | 中高 |
| 客户要求接入其企业 IdP / 社交登录 | 引入联邦/身份绑定抽象（仍以自建账号中心为主身份源） | 中 |
| 需要更高 Token 防窃强度 | DPoP（RFC 9449）/ 设备绑定 / MFA / 风险自适应认证 | 中 |
| 跨地域/全球化（含 GDPR） | 多地域部署、数据驻留分区、区域化密钥与审计 | 高 |

### 10.4 风险登记

| 风险 | 影响 | 概率 | 缓解 |
|---|---|---|---|
| **R1 Q-18 部署域名跨站** | 静默刷新路径失效、免登指标待冻结 | 中高 | 阻塞级【待确认】；优先同站子域；跨站走 §4.6 分支 2 + 必选补偿控制 + 安全评审 |
| **R2 变更要求 Token 收敛服务端（BFF）** | 高成本核心链路重构 | 中 | **非阻塞**：按需求变更走 §10.3 演进；本期冻结 SPA 直连 |
| **R3 SAS 默认内存 JWK 未替换** | 重启导致全量 Token 失效 | 中 | M1 验收硬门槛：KMS 持久化密钥 + 重启演练 |
| **R4 `tenant_id` 漏加导致跨租户越权** | 数据泄漏（最严重） | 中 | ORM 强制注入 + CI 静态扫描 + 越权测试矩阵 + 跨租户返回 404 |
| **R5 RT 轮换/重放检测自研缺陷** | Token 被盗用或大面积误踢 | 中 | 专项用例（并发刷新、旧 RT 复用、按 sid 批量吊销）+ 灰度 |
| **R6 SLO 跨站 / 第三方 Cookie 失效** | 登出不彻底 | 中 | Back-Channel 为主 + 广播重试告警 + 前端清理兜底 + AT 过期兜底 |
| **R7 容量/并发假设偏差** | 容量不足或过度超配 | 高 | 全部标注【待确认】，M0 回收真实数据后重算 + 压测校准 |
| **R8 等保/GDPR/数据出境未明确** | 合规整改返工 | 中高 | 阻塞级【待确认】，M0 前法务/合规确认 |
| **R9 团队 OIDC/SAS 学习曲线** | 工期偏差 | 中 | W1 契约冻结期安排技术预研与 Spike |
| **R10 密钥轮换兼容窗口处理不当** | 轮换期间 401 抖动 | 低中 | 双 kid 重叠期 + 未知 kid 强制刷新 + 刷新失败降级告警 |
| **R11 AI 边界预留不足** | 后续迭代侵入认证核心 | 低 | 边界与配额/审计契约本期冻结，AI 网关只消费 Token |
| **R12 云成本（日志/DB/WAF）失控** | 预算超支 | 中 | 三档滚动预算 + 按 tid 计量 + 留存期【待确认】 + 成本告警 |
| **R13 B2 分支 RT 暴露给 JS 的残余风险** | XSS 可窃取内存态 RT | 中 | §4.6 必选补偿控制 1~11 + 安全评审准入门槛；**架构侧不推荐 B2** |

### 10.5 【待确认】清单

**A 类 · 开工前阻塞（5 条）**
1. **Q-18 部署域名同站规划（阻塞第一位）**：SPA 与认证中心是否同一主域下子域？是否接受同站部署？结论出来前 §4.1 刷新时序 / §4.4 静默认证 / §4.6 Cookie 策略及免登两项指标标「待域名同站方案确认后冻结」。
2. 真实并发、注册用户量、日登录量、租户规模与峰值系数（决定容量与成本）。
3. 上线日期与人力配置（决定实施排期建议）。
4. 等保级别、是否涉数据出境 / 海外 GDPR、DPIA 要求（决定合规与审计设计）。
5. 是否开放公网自助注册（Q-04，决定账户中心与风控范围；**未确认前按 Won't 推进**）。

**B 类 · 影响设计参数（M1 前确认）**
6. MFA 是否纳入首期；密码策略与弱口令/泄密库校验。
7. 审计留存期（默认建议 ≥180 天）。
8. 云厂商、预算档位、商务折扣、是否信创/私有化。
9. 租户规模与是否存在需专属库隔离的大客户。
10. OIDC 客户端（RP）数量、`redirect_uri` / `allowed_origins` 白名单清单。
11. 各项有效期与阈值（AT/id_token/RT、SSO 会话、四级限流、密钥轮换周期、RPO/RTO）。
12. 组件库选型、登录页品牌化与多语言、是否需多租户自定义登录域。
13. AT 是否需要 DPoP / JWE 增强；是否需要 DB 双写 RT 状态。
14. 是否需要手机号/邮箱验证码服务（找回密码链路依赖）。
15. **Q-20 安全评审是否要求 Token 完全不出浏览器（非阻塞，触发 §10.3 演进路径）**。

**仅由主理人裁决（架构卷不给结论）**：Q-01（①/③ 范围切分，架构侧倾向见附录 A）、Q-02（已裁决：设计文档交付）。

---

## 附录 A · 主理人指定 4 项定稿

### A-6 审计原子事件唯一最终枚举

**最终分母 = 10 类**：`login_success` / `login_fail` / `logout` / `token_issue` / **`token_refresh`** / `token_revoke` / `password_change` / `tenant_switch` / `member_role_change` / `key_rotate`。

- 与许可研建议的 9 类相比，**唯一差异是补入 `token_refresh`**，且为**必补**：RT 轮换 + 重放检测是本期核心安全机制与 US-06/US-11 验收对象，无此事件则「旧 RT 复用吊销整个 RT 家族」无法举证。
- 分母唯一性规则：只数事件类型，结果由 `result` 字段表达；`rt_reuse_detected` 作为 `token_refresh` 的 `result` 值，**不独立成事件、不留二选一**。
- 判定口径：10 类每类至少一条、字段完整、脱敏、可按 `tid+trace_id` 检索 → 覆盖率 100%。
- L2 扩展事件不进分母（见 §7.3）。此枚举为**唯一最终枚举**，供 Phase 3 判定使用。

### D-4 全局登出生效率判定句（唯一口径）

> 「全局登出生效 = 认证中心侧 SSO 会话与 RT 家族**即时失效**，且**所有经网关的新请求在下一次校验即被拒绝**（网关 jti 黑名单 + RP `logout_token` 登出集合双通道）；旧 AT 最坏存活窗口 ≤ 15min，由 AT 自然过期兜底。」

- **判定视角明确为**：「账号中心侧 SSO 会话与 RT 家族已失效」+「经网关的下一次校验即失败」；**不是**「所有 RP 原子即刻拒绝旧 AT」。
- **允许 ≤15min 的 AT 剩余窗口**（由 AT 短时效兜底），**兜底**为：AT ≤15min 自然过期 + RT 家族已吊销无法续期 + 广播失败重试与告警 + 全量审计留痕。
- **Given/When/Then**：Given 用户执行全局登出且 Back-Channel 广播送达；When 任一 RP 收到携带旧 AT 的新请求；Then 网关或 RP 返回 401，且认证中心侧 SSO 会话 / 全部 RT 家族不可用于换取新 AT；And 产生 `logout`（+ `slo_broadcast`）审计事件。
- **验收单排除项**：不承诺离线/未收到广播的 RP 原子即刻拒绝；不承诺所有 RP 状态强一致。
- 详见 §4.5。

### Q-01 架构侧倾向意见（供主理人裁决，不代替裁决）

**倾向：选项 A**（① = 协议契约 + 可运行最小闭环；③ = 生产级工程化），且须结合 Q-02 裁决校正表述。

- **校正前提**：Q-02 已裁决「交付 = 设计文档 / 交付方案，非实现上线」。因此选项 A 中的「可运行最小闭环」在本期应表述为「**足以验证协议正确性的最小闭环设计规格 + 行为级可验证契约桩规格**」，而非交付可运行代码；③ 的「生产级工程化」指工程化设计（多租户隔离落地、密钥托管与轮换运维、审计合规、可观测性、容量与灾备、灰度与迁移），亦非实现。
- **选 A 的理由**：
  1. SSO 的验收标准是**行为可判定**的（PKCE S256、code 一次性、AT/RT 轮换与重放检测、SLO 广播、JWKS 重叠期轮换、跨租户越权）。纯契约桩（选项 B）无法表达状态转换、错误码语义与时序，协议正确性与攻击面无法在设计阶段自检，问题会推迟到 ③ 一次性爆发。
  2. ② 前后端分离页面需要一个**可自检的认证契约**才能并行；选 A 时 ② 可基于 M0 冻结的行为级契约 + 参考桩并行开工，不依赖 ③ 的工程化设计完成。
  3. 三步走的价值在于并行。选 B 会把 ② 变成对 ③ 的串行等待，且 ① 的验收标准失去可验证载体。
  4. 与 §9.4 里程碑一致：M0 契约冻结 → M1/M2 协议闭环设计 → M3/M4 工程化与合规设计，天然对应 A。
- **对接口契约冻结的影响**：选 A 要求 M0 冻结的是**行为级契约**（端点 + 错误码 + Token 声明 + 状态转换 + SLO 广播格式 + 时序），而非仅路径清单；选 B 则契约可先粗后细，但前端无法自检、返工风险高。
- **对 ② 页面并行的影响**：选 A → ② 与 ③ 可并行；选 B → 顺序化，② 需等 ③ 一次性定义全部认证后端契约。
- **代价与风险**：选 A 要求 ① 阶段把协议行为定义到可测试粒度，W1/W4/W5 工作量前置；但一次到位，避免二三步返工。
- **若主理人裁决选 B，架构卷需调整**：§6 契约降级为「路径清单 + 后续细化」、§9.4 M0 退出条件放宽、② 页面并行改为顺序依赖、Phase 2/3 输入相应变化 —— 我可出 v1.3 定点修订。

### 安全硬约束逐条确认（对照许可研 v1.1 B 段）

| # | 硬约束 | 架构卷条目 | 与 v1.1 B 段一致性 | 备注 / 分歧 |
|---|---|---|---|---|
| 1 | PKCE S256 强制 | §4.1、§7.2、§10.1#12 | **一致** | 禁 implicit / ROPC、code 一次性、redirect_uri 精确白名单 |
| 2 | AT 仅内存、不落持久化存储 | §4.2、§4.6、§7.1 | **一致** | 禁 localStorage / sessionStorage / IndexedDB / 可读 Cookie / URL |
| 3 | RT HttpOnly+Secure+SameSite Cookie | §4.2、§4.6 分支 1 | **条件性差异（唯一分歧）** | **仅 B1 同站主选成立**；Q-18 结论为跨站且走 §4.6 分支 2 时，RT 改前端内存持有，「HttpOnly Cookie」与「脚本读取不到认证令牌」不再成立，须改按「认证令牌不得落持久化/可读存储 + §4.6 必选补偿控制 1~11 + 安全评审批准」验收。主理人已收到的许可研 v1.2 已自行改为 B1/B2/B3 条件式三分支，与架构卷一致；此处列出仅为**逐条如实标注**，未与之协商 |
| 4 | 旧 RT 复用吊销整个 RT 家族 | §4.3、§7.3 | **一致** | 补充「按 sid 批量吊销该会话下全部 RT 家族」为增强，非分歧 |
| 5 | Token 内签名 tid 为唯一租户凭据 | §5.2、§7.1、§3.3 | **一致** | 拒绝客户端自定义租户头覆盖；跨租户返回 404 |
| 6 | 四级限流（账号+IP+租户+全局） | §7.1、§4.8 | **一致** | 阈值【待确认】；统一错误文案防账号枚举 |
| 7 | Back-Channel Logout | §4.5、§10.1#14 | **一致** | Front-Channel iframe 仅兜底；logout_token 校验 iss/aud/exp/jti/sid |
| 8 | JWKS 轮换 | §4.7、§10.1#18 关联 | **一致** | 常规轮换零中断（重叠期旧 kid 仍可校验）/ 紧急轮换允许中断，两者须区分 |

**结论**：8 项中 7 项完全一致；第 3 项为**由 Q-18 未决导出的条件性差异**，不是两份卷子的口径冲突，且已由条件式三分支收敛。按流程纠正，我未就此项与其他成员协商，仅如实列出供主理人裁决。

---

## 附录 B · 经主理人中转的判定（流程纠正后不再直连）

> 按主理人流程纠正，以下判定**不由我直连回复**，请主理人中转给场景产品策略师许可研。内容已同步纳入本卷 §4.4 / §4.5 / §4.6，即使中转延迟亦不影响定稿。

### B-1 B2 分支补偿控制清单确认
**确认：许可研 v1.2 的 B2 补偿控制清单与 §4.6 一致，无需删减；架构侧补充以下必选项，请一并并入 AC**：
① RT 仅存 JS 内存、页面刷新后不恢复 RT（改走重新授权或顶级导航静默认证）；② 设备/浏览器绑定（RT 家族绑定设备指纹 + UA 粗粒度 + client_id，跨设备拒绝）；③ `/token` 必须 `Allow-Credentials: false` 且 `withCredentials=false`；④ CSP 需含 `object-src 'none'`、`base-uri 'none'`、`frame-ancestors` 限制、`connect-src` 白名单与 Trusted Types（不仅是 script-src）；⑤ 禁止外部 CDN 脚本 + 依赖自托管 + SRI + 依赖锁定与 SCA 扫描；⑥ 日志与前端 RUM 埋点脱敏（不记 Token / code / code_verifier / 密码）；⑦ HSTS + Referrer-Policy: no-referrer；⑧ **安全评审批准为准入门槛（gate）**，未批准不得启用 B2；⑨ 登记残余风险「XSS 可窃取内存态 RT」。DPoP 为可选增强，不进 AC 硬门槛。
**同时确认**：B2 下「脚本读取不到认证令牌」这条 AC **必须撤回**，改为「认证令牌不得落持久化/可读存储 + 补偿控制齐备 + 安全评审批准」。B2 是降级方案，架构侧不推荐，优先 B1 同站子域。

### B-2 B2 分支下 S-2 / S-3（会话内跨应用免登）业务判定句
**结论：S-2 / S-3 在 B2 分支下仍按原值判定（≥99.9% / P95 ≤2s）【待 Q-18 冻结】，不必标「待重新定义」。**

先纠正一处技术推论：许可研指出「降级 A 讲的是刷新（J-4）不是免登（J-3）」是对的，但由此推出「跨站下 J-3 失效」属于**过度推论**。受第三方 Cookie 限制的是 **iframe 子请求**（`check_session_iframe`）与 **`/oauth2/token` 的 fetch 凭据请求**；而 `/oauth2/authorize` 是**跨站顶级导航 GET**，`SameSite=Lax` 的 SSO Cookie（认证中心域第一方）在该导航下**仍会携带**，故**认证中心侧静默认证在跨站下依然成立**。降级 A 解决的是 J-4 静默刷新（fetch 凭据），二者互补，J-3 与 J-4 在 B2 下均有解。

> **判定句（只看用户是否需重新输入凭据，不看机制）**：
> 「Given 用户已在同一浏览器会话内登录任一已注册 RP；When 在同一浏览器会话内访问第二个已注册 RP；Then 用户**无需重新输入账号与密码**即进入已登录态，成功率 ≥99.9%、P95 ≤2s【待确认，随 Q-18 冻结】。判定只依据『是否提交凭据』与端到端耗时，**不限制实现机制**（认证中心 SSO 会话顶级导航静默认证 / 各 RP 自有 RT 续期均可），**不要求** iframe check_session_iframe、不要求共享凭据 Cookie。」

附加验证要求：Phase 3 增加一条真实浏览器验证（跨站顶级导航携带 SSO Cookie、无 iframe），并在主流浏览器隐私模式下复核【待确认】。若浏览器策略进一步收紧导致 Lax 亦不可用，则该指标在 B2 下重新评估并报主理人。

### B-3 B2 分支下 US-07 登出四要件与抽检口径
B2 下 RT 分散在各 RP 前端内存，但**服务端仍持有每个 RT 家族的 hash 记录**（opaque RT 设计），故吊销能力不变；关键是补充 **`sid → RT 家族集合` 二级索引**（已纳入 §4.3），一个 SSO 会话可派生多个 RP 家族，登出必须按 sid 批量吊销而非单家族。

> **判定句**：
> 「B2 分支下 US-07 四要件为：① 认证中心销毁 SSO 会话；② **按 sid（+ sub + tid）批量吊销该会话下全部 RT 家族**（含各 RP 独立持有的 RT）并作废全部 `family_id`；③ AT 短期黑名单写入共享 Redis、由网关统一消费（TTL = AT 剩余寿命）；④ Back-Channel Logout 广播 `logout_token` 到全部已登记 RP，RP 侧清理本地内存态 AT/RT 与 sid 登出集合。
> **『全局登出生效率 100%』抽检口径**：对**每一个**已登记 RP 各抽取一条登出后携带旧 AT 的请求，断言下一次校验返回 401；并断言认证中心侧该 sid 下**任一** RT 家族均不可再换发新 AT。前提为 RP 在线且广播送达；兜底与不承诺项同 B1（AT ≤15min 自然过期、广播失败重试告警、不承诺离线 RP 原子即刻、不承诺强一致）。」

补充：B2 下前端内存态 Token 的本地清理依赖 RP 收到广播或下次页面交互；若 RP 离线，仍由网关黑名单 + AT 过期兜底，故抽检须覆盖「在线 RP + 广播送达」前提。

---

## 附录 C · 流程与版本说明

- **流程**：按主理人纠正，所有产出仅回传 team-lead，跨成员对齐一律经主理人中转；本卷发出后我不再与其他成员直连。
- **版本**：v1.2 为**正式定稿**，吸收 Q-02 / D-1 / D-3 / Q-18 / A-6 / D-4 / Q-01 全部裁决与 v1.1 六处修订，替代此前 v1.0 原文与 v1.1 分次增量；Phase 4 汇编请以本卷为唯一架构侧输入。
- **落盘**：`SSO-Architecture-v1.2-FINAL.md`（当前工作目录）。
- **若 Q-18 结论为「跨站且不可改域名」**：架构侧将输出 §4.6 分支 2 的完整降级方案（含 CSP 与 Token 存储细则）；若 Q-01 裁决为选项 B，将出 v1.3 定点修订（见附录 A）。

—— 梁承宇（系统架构师）
