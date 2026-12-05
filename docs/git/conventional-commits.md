# 约定式提交规范（Conventional Commits）

> 本仓库所有提交信息必须遵循 [Conventional Commits 1.0.0](https://www.conventionalcommits.org/)。
> 本地校验：根目录执行 `npm install` 后，`.husky/commit-msg` 会调用 `commitlint` 自动校验；CI 同步校验。

## 1. 格式

```text
<type>(<scope>): <subject>

[可选 body]

[可选 footer(s)]
```

- `type`：必填，枚举见下。
- `scope`：必填，取自本仓库模块枚举（见下）；跨模块改动用 `root`，纯文档用 `docs`。
- `subject`：必填，简明描述「做了什么」，祈使句；中文允许，结尾不加句号。
- `body`：可选，说明「为什么」与「怎么做」，与 subject 间空一行。
- `footer`：可选，用于关联 Issue / 声明破坏性变更。

## 2. type 枚举

| type | 用途 | 示例 |
|---|---|---|
| `feat` | 新功能 | `feat(web): 新增租户切换器视图` |
| `fix` | 缺陷修复 | `fix(sso): 修复 RT 重放未吊销整族` |
| `docs` | 仅文档 | `docs(root): 补充架构说明` |
| `style` | 代码格式（不影响逻辑） | `style(core): 统一 import 顺序` |
| `refactor` | 重构（非 feat / 非 fix） | `refactor(common): 提取统一错误体` |
| `perf` | 性能优化 | `perf(gateway): 优化 JWKS 本地缓存` |
| `test` | 测试 | `test(core): 补充越权矩阵用例` |
| `build` | 构建系统 / 依赖 | `build(sso): 升级 SAS 至 1.3.4` |
| `ci` | CI 配置 | `ci(root): 新增契约漂移校验门禁` |
| `chore` | 杂项（不改 src/test） | `chore(root): 调整 .gitignore` |
| `revert` | 回滚 | `revert: 回滚 feat(web) 租户切换器` |
| `release` | 发布 | `release: v0.2.0` |

## 3. scope 枚举

`sso` / `web` / `server` / `gateway` / `core` / `common` / `miniprogram` / `contracts` / `sql` / `deploy` / `docs` / `deps` / `root`

> 与 `commitlint.config.cjs` 的 `scope-enum` 保持一致；新增模块须同步更新该配置。

## 4. 破坏性变更

在 footer 用 `BREAKING CHANGE:` 声明，并在 type 后加 `!`：

```text
feat(server)!: 重构内部接口契约为 mTLS

BREAKING CHANGE: 认证中心与用户中心间调用由共享 DB 改为内部 HTTP + mTLS，
部署需新增客户端证书，详见 docs/adr/ADR-0002.md。
```

## 5. 关联任务

```text
feat(web): 新增租户切换器视图

Closes #1234
Refs: milestone-m2
```

## 6. 反例（会被 commitlint 拒绝）

- `修改登录` —— 缺 type/scope。
- `Feat(web): xxx` —— type 小写。
- `feature: xxx` —— type 应为 `feat`。
- `feat(web)` —— 缺 subject。
- header 超过 120 字符。

## 7. 首次提交示例

```text
chore(root): 初始化 personal_space monorepo 工程骨架

- 创建 sso / web / server / miniprogram 四子模块
- 初始化 Git 仓库与约定式提交配置
- 输出 OpenAPI 契约、MySQL 初始化脚本与架构文档
```
