<#
.SYNOPSIS
  Read-only diagnosis for the Windows local-port errors seen with Mitra/Antigravity:
    * 127.0.0.1:24180  - Antigravity + agy-byom gateway (NOT Mitra)
    * 127.0.0.1:11434  - Ollama, optional Mitra agent/embeddings (only if configured)
    * 127.0.0.1:31415  - FreeLLMAPI Windows desktop app (if installed that way)
    * 127.0.0.1:3001   - FreeLLMAPI self-hosted server (if installed that way)

  This script only READS: env vars (names + non-secret values), listening ports,
  processes, and health endpoints. It never sets/deletes env vars and never
  shows secret values (e.g. GEMINI_API_KEY is reported as set/unset only).

.EXAMPLE
  powershell -ExecutionPolicy Bypass -File scripts\diagnose-windows-ports.ps1
#>
$ErrorActionPreference = "SilentlyContinue"

function Show-Env([string]$Name, [switch]$Secret) {
    $userVal    = [Environment]::GetEnvironmentVariable($Name, "User")
    $machineVal = [Environment]::GetEnvironmentVariable($Name, "Machine")
    $value = if ($userVal) { $userVal } else { $machineVal }
    $scope = if ($userVal) { "User" } elseif ($machineVal) { "Machine" } else { "not set" }
    if ($Secret) {
        $shown = if ($value) { "<set, hidden>" } else { "<not set>" }
    } else {
        $shown = if ($value) { $value } else { "<not set>" }
    }
    Write-Host ("  {0,-24} [{1}] {2}" -f $Name, $scope, $shown)
}

function Test-Url([string]$Label, [string]$Url) {
    Write-Host ("  {0,-28} {1}" -f $Label, $Url)
    try {
        $r = Invoke-WebRequest -UseBasicParsing -Uri $Url -TimeoutSec 3
        Write-Host ("    -> HTTP {0} (reachable)" -f [int]$r.StatusCode)
        return $true
    } catch {
        # A 401 still proves the service route is alive and needs auth.
        if ($_.Exception.Response -and [int]$_.Exception.Response.StatusCode -eq 401) {
            Write-Host "    -> HTTP 401 (reachable - service is up, just needs auth)"
            return $true
        }
        Write-Host ("    -> FAILED: {0}" -f $_.Exception.Message)
        return $false
    }
}

Write-Host "== Mitra / Antigravity local-port diagnosis (read-only) ==" -ForegroundColor Cyan

Write-Host "`n[1] Environment variables"
Write-Host "  Antigravity -> agy-byom gateway (24180):"
Show-Env "CLOUD_CODE_URL"
Show-Env "GOOGLE_GEMINI_BASE_URL"
Show-Env "AICODE_ENDPOINT_URL"
Show-Env "GEMINI_API_KEY" -Secret
Write-Host "  Mitra -> Ollama (11434), optional:"
Show-Env "MITRA_OLLAMA_BASE_URL"
Show-Env "MITRA_AGENT_MODEL"
Show-Env "MITRA_EMBEDDING_MODEL"

Write-Host "`n[2] Listening ports"
foreach ($port in 24180, 11434, 31415, 3001) {
    $line = (netstat -ano -p TCP | Select-String ":$port\s") -join "`n"
    if ($line) { Write-Host "  PORT $port LISTENING:`n$line" }
    else       { Write-Host "  PORT $port : nothing listening" -ForegroundColor Yellow }
}

Write-Host "`n[3] Relevant processes"
$procs = Get-Process | Where-Object { $_.ProcessName -match "agy|antigravity|language_server|ollama|freellmapi" }
if ($procs) { $procs | Format-Table Id, ProcessName -AutoSize | Out-String | Write-Host }
else { Write-Host "  none found (agy-byom / Antigravity / Ollama / FreeLLMAPI not running)" }

Write-Host "`n[4] Health endpoints"
$gw = Test-Url "agy-byom gateway"        "http://127.0.0.1:24180/healthz"
$ol = Test-Url "Ollama (Mitra optional)" "http://127.0.0.1:11434/api/tags"
$fd = Test-Url "FreeLLMAPI desktop"      "http://127.0.0.1:31415/v1/models"
$fs = Test-Url "FreeLLMAPI server"       "http://127.0.0.1:3001/v1/models"

Write-Host "`n[5] Verdict"
if (-not $gw) {
    Write-Host "  24180 gateway DOWN -> this is the Antigravity 'actively refused' error." -ForegroundColor Red
    Write-Host "  Fix A (use BYOM):  npx.cmd -y agy-byom@latest install   (then fully restart Antigravity)"
    Write-Host "  Fix B (defaults):  remove CLOUD_CODE_URL / GOOGLE_GEMINI_BASE_URL / AICODE_ENDPOINT_URL"
    Write-Host "                     user env vars, then reopen terminal + Antigravity."
    Write-Host "  See docs/TROUBLESHOOTING.md"
} else {
    Write-Host "  24180 gateway UP. If Antigravity still errors, fully quit it (incl. language_server) and reopen."
}
if (-not $ol) {
    Write-Host "  11434 Ollama DOWN -> only matters if MITRA_AGENT_MODEL / MITRA_EMBEDDING_MODEL is set."
    Write-Host "  Mitra works without it in plain text mode. Uninstalling Ollama does not fix 24180."
} else {
    Write-Host "  11434 Ollama UP."
}
if ($fd) {
    Write-Host "  FreeLLMAPI desktop (31415) UP -> base URL http://127.0.0.1:31415/v1"
} elseif ($fs) {
    Write-Host "  FreeLLMAPI server (3001) UP -> base URL http://localhost:3001/v1"
} else {
    Write-Host "  FreeLLMAPI not reachable on 31415/3001 -> start the FreeLLMAPI app/server first."
    Write-Host "  Note: FreeLLMAPI alone does not fix 24180; Antigravity still needs the agy-byom gateway (Fix A) or defaults (Fix B)."
}
Write-Host "`nDone. Nothing was changed by this script."
