param(
    [switch]$IncludeDatabase,
    [switch]$Force,
    [switch]$NoPause
)

$ErrorActionPreference = 'Stop'

$root = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
$composeFile = Join-Path $root 'deploy\docker-compose.yml'

function Write-Step {
    param([string]$Message)
    Write-Host ""
    Write-Host "==> $Message" -ForegroundColor Cyan
}

function Write-Ok {
    param([string]$Message)
    Write-Host "  [OK] $Message" -ForegroundColor Green
}

function Write-Warn {
    param([string]$Message)
    Write-Host "  [WARN] $Message" -ForegroundColor Yellow
}

function Stop-ListeningProcess {
    param(
        [int]$Port,
        [string]$ExpectedName,
        [string]$Label
    )

    $connections = @(Get-NetTCPConnection -LocalPort $Port -State Listen -ErrorAction SilentlyContinue)
    if ($connections.Count -eq 0) {
        Write-Ok "$Label 未在端口 $Port 监听"
        return
    }

    $ownerPids = $connections |
        Select-Object -ExpandProperty OwningProcess -Unique

    foreach ($ownerPid in $ownerPids) {
        $process = Get-Process -Id $ownerPid -ErrorAction SilentlyContinue
        if (-not $process) {
            continue
        }

        if ($process.ProcessName -ne $ExpectedName -and -not $Force) {
            Write-Warn "$Label 端口 $Port 被 $($process.ProcessName) (PID $ownerPid) 占用，不是预期的 $ExpectedName；已跳过。使用 -Force 可强制停止。"
            continue
        }

        $commandLine = $null
        try {
            $commandLine = (Get-CimInstance Win32_Process -Filter "ProcessId = $ownerPid" -ErrorAction SilentlyContinue).CommandLine
        }
        catch {
            $commandLine = $null
        }
        $expectedSignature = if ($Label -like '前端*') {
            'vite'
        }
        else {
            'jobflow|spring-boot|JobFlowApplication'
        }
        if ($commandLine -and $commandLine -notmatch $expectedSignature -and -not $Force) {
            Write-Warn "$Label 端口 $Port 的进程命令行不包含 '$expectedSignature'；已跳过。使用 -Force 可强制停止。"
            continue
        }

        Write-Step "停止 $Label (PID $ownerPid, $($process.ProcessName))"
        Stop-Process -Id $ownerPid -Force -ErrorAction SilentlyContinue
        Start-Sleep -Milliseconds 500

        if (Get-NetTCPConnection -LocalPort $Port -State Listen -ErrorAction SilentlyContinue) {
            Write-Warn "$Label 端口 $Port 仍被占用"
        }
        else {
            Write-Ok "$Label 已停止"
        }
    }
}

try {
    Write-Host "JobFlow shutdown" -ForegroundColor Magenta
    Write-Host "Project root: $root"

    Write-Step "Stopping frontend and backend"
    Stop-ListeningProcess -Port 5173 -ExpectedName 'node' -Label '前端 (Vite)'
    Stop-ListeningProcess -Port 8080 -ExpectedName 'java' -Label '后端 (Spring Boot)'

    if ($IncludeDatabase) {
        Write-Step "Stopping PostgreSQL"
        $docker = Get-Command docker.exe -ErrorAction SilentlyContinue
        if (-not $docker) {
            Write-Warn "未找到 docker，跳过 PostgreSQL"
        }
        else {
            & $docker.Source compose -f $composeFile down
            if ($LASTEXITCODE -eq 0) {
                Write-Ok "PostgreSQL 已停止（数据卷保留）"
            }
            else {
                Write-Warn "docker compose down 失败，请检查 Docker"
            }
        }
    }
    else {
        Write-Ok "PostgreSQL 未处理（默认保留）；需要停止时加 -IncludeDatabase"
    }

    Write-Host ""
    Write-Host "JobFlow 前后端已关闭。" -ForegroundColor Green
}
catch {
    Write-Host ""
    Write-Host "关闭失败: $($_.Exception.Message)" -ForegroundColor Red
    if (-not $NoPause) {
        Read-Host 'Press Enter to close'
    }
    exit 1
}

if (-not $NoPause) {
    Read-Host 'Press Enter to close this window'
}
