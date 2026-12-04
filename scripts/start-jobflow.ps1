param(
    [switch]$NoPause
)

$ErrorActionPreference = 'Stop'

$root = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
$backendDir = Join-Path $root 'backend'
$frontendDir = Join-Path $root 'frontend'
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

function Test-PortInUse {
    param([int]$Port)
    return $null -ne (Get-NetTCPConnection -LocalPort $Port -State Listen -ErrorAction SilentlyContinue)
}

try {
    Write-Host "JobFlow startup" -ForegroundColor Magenta
    Write-Host "Project root: $root"

    if (-not (Test-Path $backendDir)) { throw "Backend directory not found: $backendDir" }
    if (-not (Test-Path $frontendDir)) { throw "Frontend directory not found: $frontendDir" }
    if (-not (Test-Path $composeFile)) { throw "Compose file not found: $composeFile" }

    # ------------------------------------------------------------
    # 1. JDK 21
    # ------------------------------------------------------------
    Write-Step "Checking JDK 21"
    $jdk21 = Get-ChildItem 'C:\Program Files\Eclipse Adoptium' -Directory -ErrorAction SilentlyContinue |
        Where-Object { $_.Name -like 'jdk-21*' -and (Test-Path (Join-Path $_.FullName 'bin\java.exe')) } |
        Sort-Object Name -Descending |
        Select-Object -First 1

    if ($jdk21) {
        $env:JAVA_HOME = $jdk21.FullName
        $env:Path = "$($jdk21.FullName)\bin;$env:Path"
        Write-Ok "JAVA_HOME=$($jdk21.FullName)"
    }
    else {
        $javaVersion = (& java -version 2>&1 | Out-String)
        if ($javaVersion -match 'version "21\.') {
            Write-Ok "java is 21"
        }
        else {
            throw "JDK 21 not found. Install it or set JAVA_HOME."
        }
    }

    # ------------------------------------------------------------
    # 2. Tooling
    # ------------------------------------------------------------
    Write-Step "Checking tooling"

    $mvnCmd = Get-Command mvn.cmd -ErrorAction SilentlyContinue
    if ($mvnCmd) {
        $mvn = $mvnCmd.Source
    }
    elseif (Test-Path 'Z:\maven\apache-maven-3.10.1\bin\mvn.cmd') {
        $mvn = 'Z:\maven\apache-maven-3.10.1\bin\mvn.cmd'
    }
    else {
        throw "Maven not found. Install Maven or update this script."
    }
    Write-Ok "Maven: $mvn"

    $npmCmd = Get-Command npm.cmd -ErrorAction SilentlyContinue
    if ($npmCmd) {
        $npm = $npmCmd.Source
    }
    elseif (Test-Path 'Z:\nodejs\npm.cmd') {
        $npm = 'Z:\nodejs\npm.cmd'
    }
    else {
        throw "npm not found. Install Node.js or update this script."
    }
    Write-Ok "npm: $npm"

    $dockerCmd = Get-Command docker.exe -ErrorAction SilentlyContinue
    if (-not $dockerCmd) { throw "Docker CLI not found." }
    $docker = $dockerCmd.Source

    & $docker info --format '{{.ServerVersion}}' 2>$null | Out-Null
    if ($LASTEXITCODE -ne 0) {
        throw "Docker Desktop is not running. Start Docker Desktop and retry."
    }
    Write-Ok "Docker is running"

    # ------------------------------------------------------------
    # 3. Port checks
    # ------------------------------------------------------------
    Write-Step "Checking ports"
    if (Test-PortInUse 8080) {
        Write-Warn "Port 8080 is already in use. The backend may fail to start."
    }
    else {
        Write-Ok "Port 8080 is free"
    }

    if (Test-PortInUse 5173) {
        Write-Warn "Port 5173 is already in use. The frontend may fail to start."
    }
    else {
        Write-Ok "Port 5173 is free"
    }

    # ------------------------------------------------------------
    # 4. PostgreSQL
    # ------------------------------------------------------------
    Write-Step "Starting PostgreSQL"
    & $docker compose -f $composeFile up -d
    if ($LASTEXITCODE -ne 0) { throw "docker compose up failed." }

    $dbReady = $false
    for ($i = 0; $i -lt 30; $i++) {
        $status = (& $docker inspect --format '{{.State.Health.Status}}' jobflow-postgres 2>$null | Out-String).Trim()
        if ($status -eq 'healthy') {
            $dbReady = $true
            break
        }
        Start-Sleep -Seconds 2
    }

    if ($dbReady) {
        Write-Ok "PostgreSQL is healthy"
    }
    else {
        Write-Warn "PostgreSQL health check timed out; continuing anyway."
    }

    # ------------------------------------------------------------
    # 5. Frontend dependencies
    # ------------------------------------------------------------
    Write-Step "Checking frontend dependencies"
    $nodeModules = Join-Path $frontendDir 'node_modules'
    if (-not (Test-Path $nodeModules)) {
        Write-Host "  node_modules not found; running npm install..."
        Push-Location $frontendDir
        try {
            & $npm install
            if ($LASTEXITCODE -ne 0) { throw "npm install failed." }
        }
        finally {
            Pop-Location
        }
        Write-Ok "Frontend dependencies installed"
    }
    else {
        Write-Ok "node_modules already present"
    }

    # ------------------------------------------------------------
    # 6. Backend
    # ------------------------------------------------------------
    Write-Step "Starting backend"
    $backendCommand = "`"$mvn`" spring-boot:run"
    Start-Process -FilePath 'cmd.exe' -ArgumentList '/k', $backendCommand -WorkingDirectory $backendDir | Out-Null
    Write-Ok "Backend window started"

    # ------------------------------------------------------------
    # 7. Frontend
    # ------------------------------------------------------------
    Write-Step "Starting frontend"
    $frontendCommand = "`"$npm`" run dev -- --port 5173 --strictPort"
    Start-Process -FilePath 'cmd.exe' -ArgumentList '/k', $frontendCommand -WorkingDirectory $frontendDir | Out-Null
    Write-Ok "Frontend window started"

    # ------------------------------------------------------------
    # 8. Wait for backend
    # ------------------------------------------------------------
    Write-Step "Waiting for backend health"
    $backendReady = $false
    for ($i = 0; $i -lt 120; $i++) {
        try {
            $health = Invoke-RestMethod -Uri 'http://127.0.0.1:8080/actuator/health' -TimeoutSec 3
            if ($health.status -eq 'UP') {
                $backendReady = $true
                break
            }
        }
        catch {
            # backend is still starting
        }
        Start-Sleep -Seconds 2
    }

    if ($backendReady) {
        Write-Ok "Backend is UP"
    }
    else {
        Write-Warn "Backend health check timed out. Check the backend window for errors."
    }

    # ------------------------------------------------------------
    # 9. Wait for frontend
    # ------------------------------------------------------------
    Write-Step "Waiting for frontend"
    $frontendReady = $false
    for ($i = 0; $i -lt 30; $i++) {
        try {
            $response = Invoke-WebRequest -Uri 'http://localhost:5173' -TimeoutSec 2 -UseBasicParsing
            if ($response.StatusCode -eq 200) {
                $frontendReady = $true
                break
            }
        }
        catch {
            # frontend is still starting
        }
        Start-Sleep -Seconds 2
    }

    if ($frontendReady) {
        Write-Ok "Frontend is ready"
        try {
            Start-Process 'http://localhost:5173' | Out-Null
        }
        catch {
            Write-Warn "Could not open the browser automatically."
        }
    }
    else {
        Write-Warn "Frontend health check timed out. Check the frontend window for errors."
    }

    # ------------------------------------------------------------
    # 10. Summary
    # ------------------------------------------------------------
    Write-Host ""
    Write-Host "JobFlow is starting." -ForegroundColor Green
    Write-Host "  Frontend: http://localhost:5173"
    Write-Host "  Backend:  http://127.0.0.1:8080"
    Write-Host "  Swagger:  http://127.0.0.1:8080/swagger-ui.html"
    Write-Host "  Health:   http://127.0.0.1:8080/actuator/health"
    Write-Host ""
    Write-Host "To stop: close the backend/frontend windows, then run:"
    Write-Host "  docker compose -f deploy/docker-compose.yml down"
}
catch {
    Write-Host ""
    Write-Host "Startup failed: $($_.Exception.Message)" -ForegroundColor Red
    if (-not $NoPause) {
        Read-Host 'Press Enter to close'
    }
    exit 1
}

if (-not $NoPause) {
    Read-Host 'Press Enter to close this launcher'
}
