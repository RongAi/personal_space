﻿﻿﻿﻿﻿<#
.SYNOPSIS
  将 contracts/openapi.yaml（契约 SSOT）自动推送到 Apifox 项目。
.DESCRIPTION
  契约先行：以仓库 contracts/openapi.yaml 为唯一事实源，调用 apifox-cli 导入到指定 Apifox 项目，
  替代「在 Apifox 客户端手动导入」的手工步骤。凭据（APIFOX_ACCESS_TOKEN）走环境变量，不入仓。
.PARAMETER ProjectId
  Apifox 项目 ID。优先级：本参数 > 环境变量 APIFOX_PROJECT_ID > .apifox/settings.json。
.PARAMETER AccessToken
  Apifox API 访问令牌（afxp_... 或 APS-...）。优先级：本参数 > 环境变量 APIFOX_ACCESS_TOKEN。
.PARAMETER SpecFile
  OpenAPI 契约文件路径（相对仓库根），默认 contracts/openapi.yaml。
.EXAMPLE
  $env:APIFOX_ACCESS_TOKEN='afxp_xxxx'; .\scripts\sync-apifox.ps1 -ProjectId 123456
.EXAMPLE
  # 透传额外参数（如指定分支 / 覆盖模式），以 apifox import --help 为准：
  $env:APIFOX_EXTRA_ARGS='--branch main'; .\scripts\sync-apifox.ps1
#>
[CmdletBinding()]
param(
  [string]$ProjectId = $env:APIFOX_PROJECT_ID,
  [string]$AccessToken = $env:APIFOX_ACCESS_TOKEN,
  [string]$SpecFile = "contracts/openapi.yaml"
)
$ErrorActionPreference = 'Stop'

$RepoRoot = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
Set-Location $RepoRoot
$SpecAbs = Join-Path $RepoRoot $SpecFile

if (-not (Test-Path $SpecAbs)) { throw "契约文件不存在: $SpecAbs" }

# 解析 projectId：参数 > 环境变量 > .apifox/settings.json（0 视为未设置）
if (-not $ProjectId -or $ProjectId -eq '0') {
  $settingsPath = Join-Path $RepoRoot '.apifox/settings.json'
  if (Test-Path $settingsPath) {
    $cfg = Get-Content $settingsPath -Raw | ConvertFrom-Json
    if ($cfg.projectId -and $cfg.projectId -ne 0) { $ProjectId = [string]$cfg.projectId }
  }
}
if (-not $ProjectId -or $ProjectId -eq '0') {
  throw "缺少 Apifox 项目 ID：传 -ProjectId，或设环境变量 APIFOX_PROJECT_ID，或填入 .apifox/settings.json 的 projectId"
}
if (-not $AccessToken) {
  throw "缺少 Apifox 访问令牌：传 -AccessToken 或设环境变量 APIFOX_ACCESS_TOKEN（afxp_... 或 APS-...，严禁入库）"
}

$apifox = Get-Command apifox -ErrorAction SilentlyContinue
if (-not $apifox) {
  throw "未找到 apifox 命令。请先安装：npm i -g apifox-cli（需 node >=14.19.2，推荐 18+）"
}

Write-Host "==> [1/2] 登录 Apifox（token 仅用于本次会话，不写入仓库）" -ForegroundColor Cyan
# apifox-cli 会向 stderr 写 ExperimentalWarning，在 $ErrorActionPreference='Stop' 下会被误判为
# 终止错误而中断脚本；JSON 结果在 stdout，故调用期间临时切到 Continue，用退出码判断成败。
$prevEAP = $ErrorActionPreference
$ErrorActionPreference = 'Continue'
try {
  $null = & apifox login --with-token $AccessToken 2>$null
  $loginCode = $LASTEXITCODE
} finally { $ErrorActionPreference = $prevEAP }
if ($loginCode -ne 0) { throw "apifox login 失败（退出码 $loginCode）" }

Write-Host "==> [2/2] 推送契约 $SpecFile -> 项目 $ProjectId" -ForegroundColor Cyan
$extraArgs = @()
if ($env:APIFOX_EXTRA_ARGS) { $extraArgs = $env:APIFOX_EXTRA_ARGS -split '\s+' | Where-Object { $_ } }
$prevEAP = $ErrorActionPreference
$ErrorActionPreference = 'Continue'
try {
  $importOut = & apifox import --project $ProjectId --format openapi --file $SpecAbs @extraArgs 2>$null
  $importCode = $LASTEXITCODE
} finally { $ErrorActionPreference = $prevEAP }
if ($importCode -ne 0) { throw "apifox import 失败（退出码 $importCode）。可运行 apifox import --help 确认参数。" }
try {
  $j = $importOut | ConvertFrom-Json
  if ($j.success -eq $false) { throw "apifox import 返回失败：$($j.error.message)" }
  $api = $j.data.apiCollection.item
  $total = [int]$api.createCount + [int]$api.updateCount
  Write-Host ("==> 推送完成：接口 {0}（新增 {1} / 更新 {2}），分组 {3}，错误 {4}。可在 Apifox 客户端刷新查看；或用 apifox endpoint list --project {5} 核对。" -f $total, $api.createCount, $api.updateCount, $j.data.apiCollection.folder.createCount, $api.errorCount, $ProjectId) -ForegroundColor Green
} catch {
  Write-Host "==> 推送完成（退出码 0）。可在 Apifox 客户端刷新查看。" -ForegroundColor Green
}
