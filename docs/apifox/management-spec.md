# Apifox 接口管理规范

> 依据：基线 §13.3 正式端点契约、交付方案 §2.2.2、API 文档选型「OpenAPI 3.1 契约先行冻结（M0）」。
> 所有前后端交互、服务间调用接口**统一在 Apifox 平台维护、定义、调试与文档管理**；接口变更必须同步更新 Apifox 对应文档。

## 1. 单一事实来源

- **契约源（SSOT）**：仓库根 `contracts/openapi.yaml` —— M0 冻结的 OpenAPI 3.1 行为级契约（端点 + 错误码 + Token 声明 + 状态转换 + SLO 广播格式）。
- **平台**：Apifox 项目「personal_space」由该 OpenAPI 文件导入生成，并作为团队调试 / Mock / 文档的协作面。
- **一致性**：`spec（openapi.yaml）↔ Apifox ↔ 前端 Mock ↔ 后端实现 ↔ 契约测试` 五方必须一致；CI 设「契约漂移校验」硬门禁（见 `docs/git/branch-strategy.md` §2）。

## 2. 端点分类（基线 §13.3 唯一口径）

| 类别 | 端点 |
|---|---|
| OIDC | `/.well-known/openid-configuration`、`/.well-known/jwks.json`（或 `/oauth2/jwks`）、`GET /oauth2/authorize`、`POST /oauth2/token`、`POST /oauth2/revoke`、`POST /oauth2/introspect`、`GET /userinfo`、`GET /connect/logout`、`POST /connect/backchannel-logout`、`GET /api/v1/auth/session` |
| 账户与租户 | `POST /api/v1/accounts/register`（本期 Won't，Q-04 待确认）、`POST /api/v1/accounts/password/forgot`、`/api/v1/accounts/password/reset`、`POST /api/v1/auth/logout`、`GET/POST /api/v1/tenants`、`GET/POST/DELETE /api/v1/tenants/{tid}/members`、`POST /api/v1/tenants/{tid}/switch`、`GET /api/v1/tenants/{tid}/audit-events`、`GET/POST /api/v1/clients` |
| 管理 / 运维 | `POST /api/v1/admin/keys/rotate`（US-36，`INTERNAL` + R3 + 二次确认 + `reason_code` 区分 `ROUTINE`/`EMERGENCY`）；`/actuator/*`、`/internal/*`（纯运维面，网关拒绝公网，不进 M0 业务契约） |
| 业务与 AI 占位 | `GET /api/v1/me`、`* /api/v1/{resource}`、`POST /api/v1/ai/invoke`（预留）、`GET /api/v1/ai/quota`（预留） |

> **不擅自造新路径**（基线 §15.3）：能并入既有端点就并入；新增端点必须走 M0 契约冻结评审。

## 3. 统一错误规范

- 统一错误体：`{ "code": string, "message": string, "trace_id": string, "details": object? }`。
- OIDC 端点遵循 OAuth2/OIDC `error` 规范。
- HTTP 语义：400 / 401 / 403 / 404 / 409 / 422 / 429 / 5xx。
- **跨租户访问返回 404 而非 403**（防资源存在性探测）。
- 禁止回显：账号是否存在、堆栈、Token、密码、内部主机名。
- AI 端点错误码三分（基线 §14.1 C-1）：`401` 未认证；`403` 仅限本租户内 scope/权限不足；`404` 伪造/越权指向他租户；`429` 配额超限；`504` 网关超时。

## 4. 变更流程（契约先行）

1. **改契约**：先修改 `contracts/openapi.yaml`（端点 / 参数 / 错误码 / 声明）。
2. **同步 Apifox（自动推送）**：以 `contracts/openapi.yaml` 为源推送到 Apifox 项目——本地运行 `scripts/sync-apifox.ps1`（Windows）/ `scripts/sync-apifox.sh`（Linux/CI）；或由 CI（`.github/workflows/sync-apifox.yml`）在 `openapi.yaml` 合并到 `main` 时自动推送。若在 Apifox 侧修改，则导出覆盖 `openapi.yaml` 再提交——二选一并以 Git 中的 `openapi.yaml` 为准（操作见 §8）。
3. **提 PR**：`feat(contracts): ...`，PR 描述注明 Apifox 文档链接与变更点。
4. **CI 校验**：契约漂移校验通过（spec ↔ mock ↔ 实现）方可合并；`sync-apifox` 工作流同步推送。
5. **通知**：在「接口变更同步」群/看板通知前后端与测试，更新 Mock 与联调环境。

> 未走契约冻结流程的变更一律拒绝合并（RK-07）。

## 5. Apifox 项目配置

- **项目名**：`personal_space`
- **环境**：`dev` / `test` / `staging` / `prod` 四套，各环境独立 `baseUrl` 与密钥；**禁止跨环境复用密钥**（基线 §4.4.2）。
- **公共脚本**：全局后置脚本注入 / 透传 `X-Trace-Id`；登录态用例统一走 OIDC 授权码 + PKCE 获取 AT。
- **Mock**：前端 Mock 基于冻结契约生成，契约变更自动触发 Mock 校验。
- **目录分组**：按 `OIDC` / `账户与租户` / `管理运维` / `业务` / `AI 预留` 分组，与 §2 端点分类一致。

## 6. 与仓库的同步操作（Apifox 插件）

本环境已接入 Apifox MCP 插件（`mcp_plugin_apifox_apifox`），可读取项目 OAS。提供 Apifox 项目 ID 后，可执行：

- `read_project_oas`：拉取项目 OpenAPI 与 `contracts/openapi.yaml` 做差异比对。
- 接口变更后导出最新 OAS 回写仓库，保持契约源一致。

> 连接信息（项目 ID / Token）属敏感配置，由维护人通过环境变量或 Apifox 客户端登录提供，不入仓。

## 7. 本期边界

- AI 端点 `POST /api/v1/ai/invoke`、`GET /api/v1/ai/quota` **仅占位，不实现、不联调**（基线 §14.3 C-5）；本期零模型调用。
- `POST /api/v1/accounts/register` 本期 Won't（Q-04 待确认），契约中标 `x-status: deprecated-or-wont`。
- RUM 上报走独立 RUM 采集通道（非 `/api/v1/**`），不进业务 API 契约。

## 8. 自动推送操作指南（脚本 / CI）

> 目标：把「在 Apifox 客户端手动导入 OpenAPI」改为**以 `contracts/openapi.yaml` 为源的一键自动推送**，保证 spec ↔ Apifox 一致。

### 8.1 前置准备（一次性）

1. **安装 Apifox CLI**（需 Node.js ≥ 14.19.2，推荐 18+）：
   ```bash
   npm install -g apifox-cli@latest
   apifox --version
   ```
2. **获取 API 访问令牌**：Apifox 客户端 → 右上角头像 →「账号设置」→「API 访问令牌」→ 新建并复制（形如 `afxp_xxxxxxxxxxxx`，旧版为 `APS-...`）。**令牌属敏感信息，仅存环境变量，严禁入库**。
3. **获取项目 ID**：在客户端打开 `personal_space` 项目，URL 中的数字即项目 ID；或登录后运行 `apifox project list` 查看。
4. **填入项目 ID**：把项目 ID 写入仓库根 `.apifox/settings.json` 的 `projectId`（把占位的 `0` 改成真实数字）。该文件可入仓；令牌不入仓。
5. **（必读）AI 写入权限**：Apifox 2.8.32+ 对 CLI/自动化写入有保护，默认项目主分支（`main`）不允许 AI 写入，直接推送会被拦截并报错 `Automation caller branch required`。二选一：
   - **模式 A（推荐，日常 & CI 用）**：在 Apifox 客户端打开项目 →「项目设置 → 功能设置 → 外部 AI 编辑权限」，开启 `main` 分支的 AI 直接编辑。开启后脚本/CI 可直接推送到 `main`，无需手动合并。
   - **模式 B（隔离 review）**：推送到 AI 分支，在客户端 review 后手动合并回 `main`（见 §8.2 末）。适合需要人工复核的变更。

### 8.2 本地手动推送（改完契约后）

```powershell
# Windows（PowerShell）
$env:APIFOX_ACCESS_TOKEN = 'afxp_xxxxxxxxxxxx'
.\scripts\sync-apifox.ps1            # 项目 ID 已在 .apifox/settings.json，也可 -ProjectId 覆盖
```
```bash
# Linux / macOS
export APIFOX_ACCESS_TOKEN='afxp_xxxxxxxxxxxx'
./scripts/sync-apifox.sh
```
> 首次运行会执行 `apifox login --with-token`，令牌持久化到当前用户目录（`~/.apifox`），不写入仓库。后续推送只需保证令牌有效。
> 需透传额外参数（如 `--branch <分支>`、覆盖模式）时设环境变量 `APIFOX_EXTRA_ARGS`，以 `apifox import --help` 为准。

**推送到 AI 分支（模式 B，隔离 review）**：先创建 AI 分支（命名须符合 `ai/年月日-from-来源分支-功能名`），再用 `APIFOX_EXTRA_ARGS` 透传 `--branch`：

```powershell
# 1. 创建 AI 分支（从 main fork，每个 review 周期一次）
apifox branch create --project 9073875 --type ai --name ai/20261122-from-main-sync --from main
# 2. 推送到该分支
$env:APIFOX_EXTRA_ARGS = '--branch ai/20261122-from-main-sync'
.\scripts\sync-apifox.ps1
# 3. 在 Apifox 客户端 review 该分支差异后，手动合并回 main
```

> AI 分支的修改不会自动写回 `main`，需在客户端发起 merge；若 24 小时内与源头分支无差异会自动归档。日常推送建议用模式 A（开启 `main` 直接编辑）免去合并步骤。

### 8.3 CI 自动推送（合并到 main 时）

工作流 `.github/workflows/sync-apifox.yml` 在 `contracts/openapi.yaml` 变更合并到 `main` 时自动触发。需在仓库 **Settings → Secrets and variables → Actions** 配置：

| 名称 | 类型 | 说明 |
|---|---|---|
| `APIFOX_ACCESS_TOKEN` | Secret | Apifox API 访问令牌 |
| `APIFOX_PROJECT_ID` | Secret | Apifox 项目数字 ID |
| `APIFOX_EXTRA_ARGS` | Variable（可选） | 透传给 `apifox import` 的额外参数 |

也可在 Actions 页面手动 **Run workflow** 触发一次推送。

### 8.4 推送后校验

- 客户端刷新 `personal_space` 项目，确认接口目录（OIDC / 账户与租户 / 管理运维 / 业务）已更新。
- 命令行核对：`apifox endpoint list --project <项目ID>`，与 `contracts/openapi.yaml` 的 path 数量比对。
- 本环境 Apifox MCP 插件可回读项目 OAS 与仓库契约做差异比对（`read_project_oas`），用于漂移校验。

### 8.5 注意事项

- **契约单向为准**：推送方向是 `openapi.yaml → Apifox`；若在 Apifox 侧直接改了接口，必须导出覆盖回 `openapi.yaml` 并提交，否则下次推送会被覆盖。
- **推送是合并/更新语义**：按 `method + path` 匹配更新已有接口，不会清空 Apifox 中契约外的手工内容（如用例、Mock 期望）；但删除契约中的端点不会自动删除 Apifox 对应接口，需手动清理。
- 令牌过期或权限不足时 `apifox login` / `import` 会非零退出，脚本据此失败，CI 工作流标记失败。
- **AI 分支需手动合并**：模式 B 下推送只写入 AI 分支，不会自动合并到 `main`；需在客户端发起 merge。开启 `main` 的 AI 直接编辑权限（模式 A）可免去此步骤。CI 场景强烈建议使用模式 A，否则每次自动推送都会停在待合并的 AI 分支上。
