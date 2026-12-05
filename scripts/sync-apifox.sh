#!/usr/bin/env bash
# 将 contracts/openapi.yaml（契约 SSOT）自动推送到 Apifox 项目。
# 适用于本地 Linux / macOS 与 CI（headless）。
# 凭据（APIFOX_ACCESS_TOKEN）走环境变量，不入仓。
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "$SCRIPT_DIR/.." && pwd)"
cd "$REPO_ROOT"

SPEC_FILE="${SPEC_FILE:-contracts/openapi.yaml}"
PROJECT_ID="${APIFOX_PROJECT_ID:-}"
ACCESS_TOKEN="${APIFOX_ACCESS_TOKEN:-}"

# 回退：从 .apifox/settings.json 读取 projectId（0 视为未设置）
if [ -z "$PROJECT_ID" ] || [ "$PROJECT_ID" = "0" ]; then
  if [ -f .apifox/settings.json ]; then
    pid="$(grep -o '"projectId"[[:space:]]*:[[:space:]]*[0-9]*' .apifox/settings.json | grep -o '[0-9]*$' || true)"
    [ -n "$pid" ] && [ "$pid" != "0" ] && PROJECT_ID="$pid"
  fi
fi

[ -f "$SPEC_FILE" ] || { echo "[sync-apifox] 契约文件不存在: $SPEC_FILE" >&2; exit 1; }
[ -n "$PROJECT_ID" ] && [ "$PROJECT_ID" != "0" ] || { echo "[sync-apifox] 缺少 APIFOX_PROJECT_ID（或 .apifox/settings.json 的 projectId）" >&2; exit 1; }
[ -n "$ACCESS_TOKEN" ] || { echo "[sync-apifox] 缺少 APIFOX_ACCESS_TOKEN" >&2; exit 1; }
command -v apifox >/dev/null 2>&1 || { echo "[sync-apifox] 未找到 apifox 命令，请 npm i -g apifox-cli" >&2; exit 1; }

echo "==> [1/2] 登录 Apifox"
apifox login --with-token "$ACCESS_TOKEN"

echo "==> [2/2] 推送 $SPEC_FILE -> project $PROJECT_ID"
# shellcheck disable=SC2086
apifox import --project "$PROJECT_ID" --format openapi --file "$SPEC_FILE" ${APIFOX_EXTRA_ARGS:-}

echo "==> 推送完成"
