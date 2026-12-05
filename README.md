# Personal Space · 智能体应用基础工程

> 面向公网外部客户的 SaaS「智能体应用」基础工程 Monorepo。
> 三步走：① 统一登录认证（SSO）→ ② 前端页面工程 → ③ 后端核心应用；预留 ④ 小程序扩展。
> 所有技术选型、模块边界、库表与接口契约均已冻结，来源见 [docs/adr/ADR-0001-tech-stack.md](./docs/adr/ADR-0001-tech-stack.md)。

## 模块一览（4 个子工程，可独立开发/编译/部署）

| # | 模块 | 目录 | 技术栈 | 端口 | 职责 |
|---|---|---|---|---|---|
| ① | 统一登录认证 | `sso/` | Java 17 · Spring Boot 3.3 · Spring Authorization Server 1.3 · Redis | 9000 | OIDC Provider，签发 AT/RT/ID Token，统一登录页，5 大自研扩展点 |
| ② | 前端页面工程 | `web/` | Vue 3 · Vite 4 · TypeScript · Pinia · Vue Router · Element Plus | 5173(dev)/80 | 认证中心托管登录页，AT 仅内存，业务门户与控制台 |
| ③ | 后端核心应用 | `server/` | Java 17 · Spring Boot 3.3 · SCG 4 · Spring Security 6 · MyBatis-Plus 3.5 · Flyway · MySQL 8 | 网关 8080 / core 8081 | API 网关（鉴权/限流/追踪）+ 业务资源服务器 + 多租户行级隔离 |
| ④ | 小程序扩展（预留） | `miniprogram/` | Taro（待确认） | — | 预留接入位与契约，本期不实现 |

## 工程结构

```
personal_space/
├── sso/                ① 统一登录认证中心（独立 Spring Boot 工程）
├── web/                ② 前端页面工程（独立 Vue 工程）
├── server/             ③ 后端核心（Maven 多模块：server-common / server-gateway / server-core）
├── miniprogram/        ④ 小程序扩展预留（仅契约与占位）
├── contracts/          OpenAPI 3.1 行为级契约（M0 冻结，Apifox 导入源）
├── sql/                MySQL 初始化脚本（建库 + 21 表 DDL + 演示数据 + 越权验证矩阵）
├── deploy/             部署编排（docker-compose 本地联调；生产 K8s 见交付方案）
├── docs/               架构与规范文档
│   ├── adr/            架构决策记录（技术选型冻结）
│   ├── git/            分支管理 + 约定式提交规范
│   ├── apifox/         接口管理规范
│   └── database/       库表设计规范
├── .gitignore / .gitattributes / .editorconfig
├── commitlint.config.cjs + .husky/commit-msg   约定式提交本地校验
├── ARCHITECTURE.md     完整工程架构说明
└── README.md           本文件
```

## 快速开始

### 环境要求
- JDK 17（本机：`D:\SoftWare\JDK17\jdk-17.0.16+8`）
- Maven 3.6+（本机：`D:\SoftWare\apache-maven-3.6.3`）
- Node ≥ 14.18（构建前端；生产建议 Node ≥ 18）
- MySQL 8.0.16+、Redis 7（联调用，见 `deploy/docker-compose.yml`）
- Git 2.20+

### 本地编译验证
```powershell
# Java 17
$env:JAVA_HOME = 'D:\SoftWare\JDK17\jdk-17.0.16+8'
$env:Path = "$env:JAVA_HOME\bin;" + $env:Path
$mvn = 'D:\SoftWare\apache-maven-3.6.3\bin\mvn.cmd'

# ① SSO
& $mvn -f sso\pom.xml -DskipTests compile
# ③ 后端（三模块）
& $mvn -f server\pom.xml -DskipTests compile

# ② 前端
cd web; npm.cmd install; npm.cmd run build; cd ..
```

### 一键联调（docker-compose）
见 [deploy/README.md](./deploy/README.md)。

## 规范速查
- 分支与提交：[docs/git/branch-strategy.md](./docs/git/branch-strategy.md) · [docs/git/conventional-commits.md](./docs/git/conventional-commits.md)
- 接口管理（Apifox）：[docs/apifox/management-spec.md](./docs/apifox/management-spec.md) · 契约源 [contracts/openapi.yaml](./contracts/openapi.yaml)
- 数据库设计：[docs/database/design-spec.md](./docs/database/design-spec.md) · 脚本 [sql/](./sql/)
- 技术选型冻结：[docs/adr/ADR-0001-tech-stack.md](./docs/adr/ADR-0001-tech-stack.md)
- 完整架构：[ARCHITECTURE.md](./ARCHITECTURE.md)

## 设计文档源（定稿，不在本仓库内）
本工程的设计基线与分卷定稿位于 `d:\SoftWare\workbuddy_spaces\2026-11-21-17-14-02\`：
`phase1-baseline.md`（基线）、`SSO-Delivery-Plan-FINAL.md`（主交付方案）、`SSO-Architecture-v1.2-FINAL.md`、`phase2-{backend,frontend,data-model,agent-boundary}-*-FINAL.md`、`phase3-{devops-delivery,qa-acceptance}.md`。
本仓库代码与文档是上述定稿的工程化落地，任何选型/边界变更须先更新定稿再改本仓库。
