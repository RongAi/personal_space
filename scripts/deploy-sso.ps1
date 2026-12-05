<#
.SYNOPSIS
  One-click deploy: build-free upload of the sso jar to the target host,
  atomically swap it, restart the sso service, and verify the new login page.

.DESCRIPTION
  Uses the deploy key ~/.ssh/ps_deploy_ed25519 for passwordless ssh/scp.
  No build step here - point -JarPath at an already-built jar.

.PARAMETER JarPath
  Path to the local sso jar. Defaults to sso/target/sso-0.1.0.jar under repo root.
#>
param(
    [string]$JarPath,
    [string]$HostName = "<DEPLOY_HOST>",
    [string]$User = "root",
    [string]$RemoteDir = "/data/personal/app/sso",
    [string]$Service = "ps-sso",
    [string]$VerifyText = [char]0x6B22 + [char]0x8FCE + [char]0x56DE + [char]0x6765  # "欢迎回来"
)

$ErrorActionPreference = "Stop"

$repoRoot = Split-Path -Parent $PSScriptRoot
if (-not $JarPath) { $JarPath = Join-Path $repoRoot "sso\target\sso-0.1.0.jar" }
if (-not (Test-Path $JarPath)) { throw "Jar not found: $JarPath" }

$key = Join-Path $env:USERPROFILE ".ssh\ps_deploy_ed25519"
if (-not (Test-Path $key)) { throw "Deploy key not found: $key" }

$knownHosts = Join-Path $env:TEMP "ps_deploy_known_hosts"
$sshOpts = @(
    "-i", $key,
    "-o", "BatchMode=yes",
    "-o", "StrictHostKeyChecking=accept-new",
    "-o", "UserKnownHostsFile=$knownHosts",
    "-o", "ConnectTimeout=15"
)
$target = "$User@$HostName"
$remoteJar = "$RemoteDir/sso.jar"
$remoteNew = "$RemoteDir/sso.jar.new"
$remoteBak = "$RemoteDir/sso.jar.bak"

function Invoke-Remote([string]$cmd) {
    & ssh @sshOpts $target $cmd
    if ($LASTEXITCODE -ne 0) { throw "Remote command failed (exit $LASTEXITCODE): $cmd" }
}

Write-Host "==> [1/5] Preflight ssh to $target" -ForegroundColor Cyan
Invoke-Remote "echo SSH_OK && hostname && systemctl is-active $Service"

Write-Host "==> [2/5] Upload $JarPath -> $target`:$remoteNew" -ForegroundColor Cyan
& scp @sshOpts $JarPath "${target}:$remoteNew"
if ($LASTEXITCODE -ne 0) { throw "scp upload failed (exit $LASTEXITCODE)" }
$localSize = (Get-Item $JarPath).Length
$remoteSize = [int64](& ssh @sshOpts $target "stat -c %s $remoteNew" 2>$null)
if ($remoteSize -ne $localSize) { throw "upload integrity check failed: local=$localSize remote=$remoteSize" }
Write-Host "    upload integrity OK ($localSize bytes)"

Write-Host "==> [3/5] Atomic swap + chown + restart $Service" -ForegroundColor Cyan
$swap = "set -e; " +
        "cp -f $remoteJar $remoteBak 2>/dev/null || true; " +
        "mv -f $remoteNew $remoteJar; " +
        "chown psapp:psapp $remoteJar; " +
        "chmod 644 $remoteJar; " +
        "systemctl restart $Service; " +
        "echo SWAP_OK"
Invoke-Remote $swap

Write-Host "==> [4/5] Wait for service + verify login page" -ForegroundColor Cyan
$ok = $false
for ($i = 0; $i -lt 30; $i++) {
    Start-Sleep -Seconds 3
    $active = (& ssh @sshOpts $target "systemctl is-active $Service" 2>$null)
    if ($active -eq "active") {
        $body = (& ssh @sshOpts $target "curl -s http://localhost:9000/login" 2>$null)
        if ($body -match $VerifyText) { $ok = $true; break }
    }
}

if ($ok) {
    Write-Host "==> [5/5] DEPLOY SUCCESS: $Service active, login page renders '$VerifyText'" -ForegroundColor Green
    Write-Host "    Open: http://$HostName/login"
    exit 0
} else {
    Write-Host "==> [5/5] DEPLOY FAILED: service not ready or login page mismatch" -ForegroundColor Red
    Write-Host "---- last remote status/log ----"
    & ssh @sshOpts $target "systemctl is-active $Service; systemctl status $Service --no-pager -n 20; echo '---LOGIN BODY---'; curl -s http://localhost:9000/login | head -c 400"
    Write-Host "---- auto-rollback to $remoteBak ----" -ForegroundColor Yellow
    $rb = "set -e; if [ -f $remoteBak ]; then cp -f $remoteBak $remoteJar; chown psapp:psapp $remoteJar; systemctl restart $Service; echo ROLLBACK_OK; else echo NO_BACKUP; fi"
    & ssh @sshOpts $target $rb
    Write-Host "rollback triggered; verify manually: http://$HostName/login"
    exit 1
}
