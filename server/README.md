# server — 后端核心多模块骨架

可独立编译的 Maven 多模块后端核心工程。技术栈严格按冻结选型：
**Java 17 · Spring Boot 3.3.6 · Spring Cloud 2023.0.3（Gateway 4.x）· Spring Security 6 Resource Server · MyBatis-Plus 3.5.7 · Flyway · MySQL 8**。

## 模块结构

```
server/
├── pom.xml              # 父工程（packaging=pom），管理版本与插件
├── server-common/       # 共享 jar 库（无启动类）
├── server-gateway/      # Spring Cloud Gateway 4.x（reactive），端口 8080
└── server-core/         # Spring Boot 资源服务器 + 模块化单体，端口 8081
```

| 模块 | 职责 | 关键产出 |
|---|---|---|
| `server-common` | 跨模块共享的 Web / 异常 / 租户上下文抽象 | `ApiResponse<T>`、`ErrorCode`、`BusinessException`、`GlobalExceptionHandler`、`TenantContext` |
| `server-gateway` | 统一入口：路由分发、`X-Trace-Id` 注入/透传、JWT 鉴权占位 | `GatewayApplication`、`application.yml`、`TraceIdFilter`、`JwtAuthFilter` |
| `server-core` | 资源服务器 + 业务单体：JWT 本地验签、MyBatis-Plus 多租户行级隔离、Flyway 迁移 | `CoreApplication`、`MybatisPlusConfig`、`SecurityConfig`、`MeController`、`db/migration/core/V1__placeholder.sql` |

> 注意：`server-gateway` 为 reactive 栈，**不得**引入 `spring-boot-starter-web`（Servlet），否则与 WebFlux 冲突；因此 gateway 不依赖 `server-common`（后者传递了 web 起步依赖）。

## 端口分配

| 服务 | 端口 | 说明 |
|---|---|---|
| `server-gateway` | 8080 | 对外统一入口 |
| `server-core` | 8081 | 业务资源服务器，经网关路由 `/api/v1/**` |
| `sso` | 9000 | 认证中心（独立工程），网关路由 `/oauth2/**`、`/.well-known/**`、`/userinfo`、`/connect/**` |

## 独立编译

前置：`JAVA_HOME` 指向 JDK 17（本工程用 `D:\SoftWare\JDK17\jdk-17.0.16+8`），Maven 用 `D:\SoftWare\apache-maven-3.6.3\bin\mvn.cmd`。

在 `server` 根目录一次性编译全部模块（reactor 会按依赖顺序先编 `server-common`）：

```bash
mvn -q -DskipTests compile
```

单独编译某个模块（需先把 `server-common` 安装到本地仓库，或在根目录用 `-pl` + `-am`）：

```bash
# 仅编译 server-core（同时构建其依赖 server-common）
mvn -q -DskipTests -pl server-core -am compile
```

> 编译期**不会**触发 Flyway 迁移（Flyway 仅在应用启动 `run` 时执行）；数据库与 Redis 在编译期均无需可用。

## 多租户隔离实现点（基线 §13.6 / 数据卷六项强制控制）

1. **`tid` 唯一凭据**：租户上下文 `TenantContext`（`ThreadLocal`）只接受**已验签 JWT 的 `tid` claim**，客户端自定义 `X-Tenant-Id` 头被排除出上下文构造链（防伪造）。
2. **fail-closed**：`TenantContext` 为空时 `MybatisPlusConfig` 的 `TenantLineHandler.getTenantId()` 抛 `BusinessException(TENANT_CONTEXT_INVALID)`，**绝不降级为通配/默认租户**；跨租户访问归入 `404` 语义（见 `ErrorCode` 注释）。
3. **行级隔离自动注入**：`MybatisPlusConfig` 注册 `TenantLineInnerInterceptor`，对所有 SELECT/INSERT/UPDATE/DELETE 自动追加 `WHERE tenant_id = :current`，禁裸 SQL 绕过。
4. **平台级表白名单**：`ignoreTable` 列出 7 张无 `tenant_id` 的平台级表（`tenant` / `app_user` / `user_credential` / `role_policy` / `signing_key` / `risk_policy` / `risk_lock`），不注入租户条件；它们靠账号权限 + L1/L2 审计管控。
5. **上下文生命周期**：`SecurityConfig` 的 `JwtAuthenticationConverter` 在验签通过后从 JWT 提取 `tid` 写入 `TenantContext`；请求结束由清理过滤器清除 `ThreadLocal`，防止线程池复用导致跨请求租户泄漏。
6. **纵深**：用例层仍需做对象级归属（`owner + tid` 双重校验）+ `@PreAuthorize`，隔离判据见后端卷 §9。
