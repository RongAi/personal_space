# SSO 统一认证中心骨架（Spring Authorization Server）

基于 **Spring Boot 3.3.6 + Spring Authorization Server（OIDC Provider）+ Spring Security 6 + Java 17** 的统一认证中心骨架，严格按冻结选型产出，目标是「可独立编译启动」的最小闭环。

> 本期为**骨架**：仅提供默认 OIDC Provider、一个内存 RegisteredClient（`rp-portal`）、SAS 自带默认登录页。生产所需的 5 大自研扩展点为接口桩，自 **M1** 起逐步实现。详见下文「五大扩展点实现路线图」。

## 技术栈（冻结选型）

| 项 | 选型 | 版本 |
|---|---|---|
| JDK | Java | 17 |
| 框架 | Spring Boot | 3.3.6 |
| 安全 | Spring Security | 6.x（随 Boot BOM） |
| 认证协议 | Spring Authorization Server（`spring-boot-starter-oauth2-authorization-server`） | 由 Boot BOM 管理（1.3.x） |
| 缓存 | Redis（`spring-boot-starter-data-redis`） | 骨架连本地 `localhost:6379`，无则降级 |
| 模板 | Thymeleaf | 仅预留，本期走 SAS 默认登录页 |
| 可观测 | Actuator | health / info / prometheus |
| DB 驱动 | mysql-connector-j | runtime（本期不连库） |

## 本地运行

### 前置条件
- JDK 17（`JAVA_HOME` 指向 JDK 17）
- Maven 3.6+
- （可选）本地 Redis 运行在 `localhost:6379`；不启动 Redis 也能起服务（Lettuce 懒加载，操作时才连接）

### 编译
```bash
mvn -q -DskipTests compile
```

### 启动
使用开发 profile（issuer 覆盖为 `http://localhost:9000`）：
```bash
mvn spring-boot:run -Dspring-boot.run.profiles=dev
```
或打 jar 后运行：
```bash
mvn -DskipTests package
java -jar target/sso-0.1.0.jar --spring.profiles.active=dev
```

服务端口：**9000**。

> 启动时日志会打印默认用户密码（Spring Boot 自动生成的内存用户 `user`），用于登录默认登录页。生产应替换为对接用户与租户中心的 `UserDetailsService`。

### 验证 OIDC 发现端点
启动后访问：
```
http://localhost:9000/.well-known/openid-configuration
```
应返回包含 `issuer`、`authorization_endpoint`、`token_endpoint`、`jwks_uri`、`userinfo_endpoint`、`end_session_endpoint` 等的 JSON 元数据。

JWKS 公钥端点：
```
http://localhost:9000/oauth2/jwks
```

### 已注册客户端（骨架内存占位）
| 项 | 值 |
|---|---|
| client_id | `rp-portal` |
| client_secret | `secret`（BCrypt 编码存储） |
| grant_type | `authorization_code`、`refresh_token` |
| PKCE | 强制开启（`requireProofKey=true`，默认 challenge 方法 S256） |
| redirect_uri | `https://portal.example.com/callback`（占位） |
| scope | `openid`、`profile` |

## 项目结构
```
sso/
├── pom.xml
├── Dockerfile
├── .gitignore
├── README.md
└── src/
    ├── main/
    │   ├── java/com/personalspace/sso/
    │   │   ├── SsoApplication.java              # 启动类
    │   │   ├── config/
    │   │   │   └── AuthorizationServerConfig.java # SAS 安全链 / 内存客户端 / JWK 占位
    │   │   └── extension/                        # 五大自研扩展点（接口桩，M1 起实现）
    │   │       ├── SigningKeyRepository.java
    │   │       ├── RefreshTokenRotationService.java
    │   │       ├── BackChannelLogoutService.java
    │   │       ├── TokenCustomizer.java
    │   │       └── MultiTenantLoginResolver.java
    │   └── resources/
    │       ├── application.yml
    │       ├── application-dev.yml
    │       └── templates/                        # 留空（SAS 默认登录页）
    └── test/
```

## 五大扩展点实现路线图

对应 SSO 架构卷 §2.3 五大自研扩展点，本期全部为接口桩（`com.personalspace.sso.extension`），**禁止使用 SAS 默认内存 JWK**。自 M1 起逐步实现：

| # | 扩展点 | 对应基线 | 里程碑 | 实现要点 |
|---|---|---|---|---|
| ① | `SigningKeyRepository` | 架构 §4.7 / 交付 §2.2.5 | **M1（硬门槛）** | 替换当前 `jwkSource()` 内存 JWK，从 KMS/Vault 加载固定签名密钥；支持版本化与常规/紧急轮换（重叠期双 kid 并存）。**M1 重启演练硬门槛**：重启前后 kid 不变、公钥一致、存量 Token 仍可验签、存量 RT 仍可刷新。 |
| ② | `RefreshTokenRotationService` | 架构 §4.3 | M1→M2 | RT opaque + 服务端存哈希；family_id 维系家族；每次刷新换发 + 旧 RT 复用吊销整族（reuse detection）；建 `sid → 家族集合` 二级索引，登出/改密按 sid 批量吊销。 |
| ③ | `BackChannelLogoutService` | 架构 §4.5 | M3 | 签发 `logout_token`（校验 iss/aud/exp/jti/sid），向已登记 RP Back-Channel 广播，失败重试 + 告警；Front-Channel 仅兜底。产出 `logout` + `slo_broadcast` 审计。 |
| ④ | `TokenCustomizer` | 架构 §4.2 / §5.2 | M2→M3 | 挂接 `OAuth2TokenCustomizer<JwtEncodingContext>`，注入签名保护的 `tid`（≡ tenant_id），按租户套餐收敛 scope；AT 与 id_token 分离定制，不放角色进 AT。 |
| ⑤ | `MultiTenantLoginResolver` | 架构 §5.2 / §5.4 | M3 | 登录时按子域/登录页/邀请码识别租户 → 绑定 SSO 会话与 Token.tid；客户端注册按租户维度；切换租户 = 重新授权换发新 Token，禁止静默跨租户；鉴权只认 Token.tid，拒绝客户端头覆盖。 |

里程碑退出条件（交付计划 §4.3）：
- **M1 认证中心可用**：授权码 + PKCE 全流程可登录、SSO 会话、托管登录页；KMS 持久化 JWK 重启演练通过（硬门槛）。
- **M2 Token 体系**：AT/RT 轮换、重放检测、sid 索引、JWKS 轮换、jti 黑名单。
- **M3 隔离与安全**：多租户四维隔离 + 越权矩阵 + 四级限流 + SLO + Redis 两级降级开关冻结。

## Docker
```bash
mvn -DskipTests package
docker build -t personalspace/sso:0.1.0 .
docker run -p 9000:9000 -e SPRING_PROFILES_ACTIVE=dev personalspace/sso:0.1.0
```

## 注意事项
- 当前 `jwkSource()` 为**启动时生成的内存 RSA JWK**，仅用于骨架可启动，**生产必须替换**（见 ①）。
- `RegisteredClient` 为内存占位，**生产必须落库**并按租户维度注册，redirect_uri 精确白名单。
- 未对接用户体系，登录使用 Spring Boot 自动生成的默认内存用户（生产替换为用户与租户中心）。
- 本骨架不碰 git、不依赖其它模块，可在 `sso/` 目录内独立构建运行。
