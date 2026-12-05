# Git 分支管理规范

> 适用范围：`personal_space` Monorepo（sso / web / server / miniprogram）。
> 配套：`commitlint.config.cjs`（根目录）、`docs/git/conventional-commits.md`。

## 1. 分支模型（基于 Git Flow 简化）

| 分支 | 用途 | 命名规则 | 生命周期 | 合并去向 |
|---|---|---|---|---|
| `main` | 生产就绪主线，**只读**，只接受来自 `release/*` / `hotfix/*` 的合并 | `main` | 永久 | — |
| `develop` | 集成分支，所有功能开发的目标分支 | `develop` | 永久 | → `release/*` |
| `feature/*` | 功能开发（含 M0~M5 各里程碑子任务） | `feature/<里程碑>-<简短描述>`，例 `feature/m1-kms-jwk`、`feature/web-tenant-switcher` | 开发完成即删 | → `develop`（PR） |
| `release/*` | 发布准备，仅允许修复与文档 | `release/v<主.次.修订>`，例 `release/v0.2.0` | 发布后删 | → `main` + → `develop` |
| `hotfix/*` | 生产紧急修复 | `hotfix/v<主.次.修订>-<简短描述>` | 修复后删 | → `main` + → `develop` |

**分支前缀强制**：`feature/`、`release/`、`hotfix/` 之外不得直接向 `main` / `develop` 推送。

## 2. 分支保护（仓库托管后配置）

- `main` / `develop`：禁止直接 push，必须 PR；至少 1 人评审通过方可合并。
- `main`：要求状态检查全绿（构建、单测、契约漂移校验、静态扫描，见 CI 7 阶段串行链）。
- 合并策略：`develop` 用 **Squash and merge**（保持历史线性）；`release→main` 用 **Merge commit**（保留发布节点）。
- 删除已合并的源分支。

## 3. 提交信息（约定式提交）

格式：`<type>(<scope>): <subject>`，完整规则见 [conventional-commits.md](./conventional-commits.md)。
提交信息由根目录 `commitlint.config.cjs` 与 `.husky/commit-msg` 本地校验（`npm install` 后启用）。

## 4. 开发工作流

```text
git checkout develop
git pull origin develop
git checkout -b feature/m2-rt-rotation
# ... 开发、频繁小步提交 ...
git push origin feature/m2-rt-rotation
# 发起 PR: feature/m2-rt-rotation → develop，关联里程碑 M2
# 评审通过 → Squash and merge → 删除源分支
```

## 5. 发布工作流

```text
git checkout develop
git checkout -b release/v0.2.0
# 仅修复缺陷 / 更新版本号 / 更新文档
git push origin release/v0.2.0
# 验收通过 → PR 合入 main（Merge commit）→ 打 tag v0.2.0
# 同步回 develop：PR release/v0.2.0 → develop
```

## 6. 紧急修复

```text
git checkout main
git checkout -b hotfix/v0.2.1-sso-jwks
# 修复 → PR 合入 main → 打 tag → 同步回 develop
```

## 7. 标签规范

- 版本标签：`v<主.次.修订>`，例 `v0.2.0`（语义化版本）。
- 里程碑标签：`milestone-m0` … `milestone-m5`（用于契约冻结/准出节点标记）。
- 仅在 `main` 上打标签，带注释：`git tag -a v0.2.0 -m "release: v0.2.0"`。

## 8. 纪律

1. **不提交密钥/凭据**：私钥、数据库密码、KMS 引用值、`.env` 一律不入仓（`.gitignore` 已覆盖；红线见基线 §4.4.2）。
2. **不提交构建产物**：`target/`、`node_modules/`、`dist/` 已忽略。
3. **大文件**：二进制依赖与制品不入仓，走制品库 / 镜像仓库。
4. **契约先行**：接口变更先改 `contracts/openapi.yaml` 并同步 Apifox，再改实现（见 `docs/apifox/management-spec.md`）。
5. 一次提交只做一件事；WIP 不得合入 `develop`。
