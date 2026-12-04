#Requires -Version 5.1
<#
.SYNOPSIS
  Install Eclipse Temurin JDK 21 LTS and configure JAVA_HOME / PATH for JobFlow.

.DESCRIPTION
  - Re-launches with administrator rights when needed.
  - Installs Eclipse Temurin 21 via winget; falls back to the Adoptium ZIP
    download with SHA-256 verification.
  - Backs up current JAVA_HOME and PATH values before changing them.
  - Sets JAVA_HOME and prepends the JDK 21 bin directory to PATH at both
    Machine and User scope (Machine scope requires administrator rights).
  - Preserves REG_EXPAND_SZ for PATH so entries such as %SystemRoot% keep working.
  - Verifies java -version, javac -version and where java.

.NOTES
  Run:
    powershell -NoProfile -ExecutionPolicy Bypass -File .\scripts\install-jdk21.ps1
#>

$ErrorActionPreference = 'Stop'
$ProgressPreference = 'SilentlyContinue'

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

# ------------------------------------------------------------
# 0. Administrator check / self-elevation
# ------------------------------------------------------------
$isAdmin = ([Security.Principal.WindowsPrincipal][Security.Principal.WindowsIdentity]::GetCurrent()).IsInRole([Security.Principal.WindowsBuiltInRole]::Administrator)

if (-not $isAdmin) {
    Write-Host "Administrator rights are required to update the machine PATH." -ForegroundColor Yellow
    Write-Host "Requesting elevation (UAC prompt)..." -ForegroundColor Yellow
    try {
        $argString = "-NoProfile -ExecutionPolicy Bypass -NoExit -File `"$PSCommandPath`""
        Start-Process -FilePath "powershell.exe" -ArgumentList $argString -Verb RunAs | Out-Null
        Write-Host "An elevated PowerShell window was opened. Continue there." -ForegroundColor Green
        exit 0
    }
    catch {
        Write-Warn "Elevation was cancelled. Continuing with user-level configuration only."
    }
}

# ------------------------------------------------------------
# 1. Registry helpers
# ------------------------------------------------------------
function Get-EnvironmentValue {
    param(
        [string]$Name,
        [ValidateSet('Machine', 'User')]
        [string]$Scope
    )

    if ($Scope -eq 'Machine') {
        $key = [Microsoft.Win32.Registry]::LocalMachine.OpenSubKey('SYSTEM\CurrentControlSet\Control\Session Manager\Environment')
    }
    else {
        $key = [Microsoft.Win32.Registry]::CurrentUser.OpenSubKey('Environment')
    }

    if (-not $key) { return $null }
    try {
        $value = $key.GetValue($Name, $null, [Microsoft.Win32.RegistryValueOptions]::DoNotExpandEnvironmentNames)
        return [string]$value
    }
    finally {
        $key.Close()
    }
}

function Set-EnvironmentValue {
    param(
        [string]$Name,
        [string]$Value,
        [ValidateSet('Machine', 'User')]
        [string]$Scope,
        [bool]$Expand
    )

    if ($Scope -eq 'Machine') {
        $key = [Microsoft.Win32.Registry]::LocalMachine.OpenSubKey('SYSTEM\CurrentControlSet\Control\Session Manager\Environment', $true)
    }
    else {
        $key = [Microsoft.Win32.Registry]::CurrentUser.OpenSubKey('Environment', $true)
    }

    if (-not $key) { throw "Cannot open the $Scope environment registry key." }
    try {
        $kind = if ($Expand) {
            [Microsoft.Win32.RegistryValueKind]::ExpandString
        }
        else {
            [Microsoft.Win32.RegistryValueKind]::String
        }
        $key.SetValue($Name, $Value, $kind)
    }
    finally {
        $key.Close()
    }
}

function Send-EnvironmentChanged {
    if (-not ('EnvBroadcast' -as [type])) {
        Add-Type -TypeDefinition @"
using System;
using System.Runtime.InteropServices;
public static class EnvBroadcast {
    [DllImport("user32.dll", SetLastError = true, CharSet = CharSet.Auto)]
    public static extern IntPtr SendMessageTimeout(IntPtr hWnd, uint Msg, UIntPtr wParam, string lParam, uint fuFlags, uint uTimeout, out UIntPtr lpdwResult);
}
"@
    }
    $result = [UIntPtr]::Zero
    [EnvBroadcast]::SendMessageTimeout([IntPtr]0xffff, 0x001A, [UIntPtr]::Zero, "Environment", 2, 5000, [ref]$result) | Out-Null
}

function Merge-JdkPath {
    param(
        [string]$OldPath,
        [string]$JdkBin
    )

    $entries = @()
    if ($OldPath) {
        $entries = @($OldPath -split ';' | ForEach-Object { $_.Trim() } | Where-Object { $_ })
    }

    $jdkBinNormalized = $JdkBin.TrimEnd('\')
    $entries = @($entries | Where-Object { $_.TrimEnd('\') -ne $jdkBinNormalized })
    return (@($JdkBin) + $entries) -join ';'
}

# ------------------------------------------------------------
# 2. Back up the current environment
# ------------------------------------------------------------
$stamp = Get-Date -Format 'yyyyMMdd-HHmmss'
$backupDir = Join-Path $env:USERPROFILE "jdk21-setup-backup-$stamp"
New-Item -ItemType Directory -Force -Path $backupDir | Out-Null

foreach ($scope in @('Machine', 'User')) {
    foreach ($name in @('JAVA_HOME', 'Path')) {
        $value = Get-EnvironmentValue -Name $name -Scope $scope
        if ($null -ne $value) {
            Set-Content -Path (Join-Path $backupDir "$name.$scope.txt") -Value $value -Encoding UTF8
        }
    }
}
Write-Ok "Environment backed up to: $backupDir"

# ------------------------------------------------------------
# 3. Locate an existing JDK 21, otherwise install one
# ------------------------------------------------------------
function Find-Jdk21 {
    $roots = @(
        'C:\Program Files\Eclipse Adoptium',
        'C:\Program Files\Microsoft',
        'C:\Program Files\Amazon Corretto',
        (Join-Path $env:LOCALAPPDATA 'Programs\Eclipse Adoptium'),
        (Join-Path $env:LOCALAPPDATA 'Programs\Microsoft')
    )

    $found = @()
    foreach ($root in $roots) {
        if (Test-Path $root) {
            $found += Get-ChildItem -Path $root -Directory -ErrorAction SilentlyContinue |
                Where-Object {
                    $_.Name -match 'jdk[-_]?21' -and (Test-Path (Join-Path $_.FullName 'bin\java.exe'))
                }
        }
    }

    if ($found.Count -eq 0) { return $null }
    return ($found | Sort-Object Name -Descending | Select-Object -First 1).FullName
}

$jdkHome = Find-Jdk21

if (-not $jdkHome) {
    Write-Step "Installing Eclipse Temurin 21 LTS via winget"
    $winget = Get-Command winget.exe -ErrorAction SilentlyContinue
    if ($winget) {
        & $winget.Source install --id EclipseAdoptium.Temurin.21.JDK -e --silent --accept-source-agreements --accept-package-agreements
        if ($LASTEXITCODE -ne 0) {
            Write-Warn "winget exited with code $LASTEXITCODE. Will try the direct download fallback."
        }
        $jdkHome = Find-Jdk21
    }
    else {
        Write-Warn "winget was not found. Will use the direct download fallback."
    }
}

if (-not $jdkHome) {
    Write-Step "Downloading Eclipse Temurin 21 LTS from Adoptium"
    $apiUrl = 'https://api.adoptium.net/v3/assets/latest/21/hotspot?architecture=x64&image_type=jdk&os=windows&vendor=eclipse'
    $assets = @(Invoke-RestMethod -Uri $apiUrl)
    if ($assets.Count -eq 0) { throw "No Adoptium JDK 21 asset was returned." }

    $pkg = $assets[0].binary.package
    if (-not $pkg -or -not $pkg.link) { throw "The Adoptium package link is missing." }

    $zipPath = Join-Path $env:TEMP $pkg.name
    $requestParams = @{
        Uri = $pkg.link
        OutFile = $zipPath
    }
    if ($PSVersionTable.PSVersion.Major -lt 6) {
        $requestParams['UseBasicParsing'] = $true
    }
    Invoke-WebRequest @requestParams

    $actualHash = (Get-FileHash -Path $zipPath -Algorithm SHA256).Hash.ToLowerInvariant()
    $expectedHash = [string]$pkg.checksum
    if ($expectedHash -and $actualHash -ne $expectedHash.ToLowerInvariant()) {
        throw "SHA-256 mismatch. Expected $expectedHash, got $actualHash."
    }
    Write-Ok "Download verified: $($pkg.name)"

    $destRoot = if ($isAdmin) {
        'C:\Program Files\Eclipse Adoptium'
    }
    else {
        Join-Path $env:LOCALAPPDATA 'Programs\Eclipse Adoptium'
    }
    New-Item -ItemType Directory -Force -Path $destRoot | Out-Null
    Expand-Archive -Path $zipPath -DestinationPath $destRoot -Force
    Remove-Item -Path $zipPath -Force -ErrorAction SilentlyContinue

    $extracted = Get-ChildItem -Path $destRoot -Directory -ErrorAction SilentlyContinue |
        Where-Object { Test-Path (Join-Path $_.FullName 'bin\java.exe') } |
        Sort-Object LastWriteTime -Descending |
        Select-Object -First 1

    if (-not $extracted) { throw "The JDK archive was extracted, but no JDK directory was found." }

    $stableRoot = Join-Path $destRoot 'jdk-21'
    if (-not (Test-Path $stableRoot)) {
        Move-Item -Path $extracted.FullName -Destination $stableRoot
        $jdkHome = $stableRoot
    }
    else {
        $jdkHome = $extracted.FullName
    }
}

if (-not $jdkHome) { throw "JDK 21 installation could not be completed." }
Write-Ok "JDK 21 home: $jdkHome"

# ------------------------------------------------------------
# 4. Verify the JDK before changing any environment variable
# ------------------------------------------------------------
$javaExe = Join-Path $jdkHome 'bin\java.exe'
$javacExe = Join-Path $jdkHome 'bin\javac.exe'

Write-Step "Verifying the installed JDK"
& $javaExe -version 2>&1 | ForEach-Object { Write-Host "  $_" }
if (Test-Path $javacExe) {
    & $javacExe -version 2>&1 | ForEach-Object { Write-Host "  $_" }
}
else {
    Write-Warn "javac.exe was not found. This may be a JRE, not a JDK."
}

# ------------------------------------------------------------
# 5. Update JAVA_HOME and PATH
# ------------------------------------------------------------
$jdkBin = Join-Path $jdkHome 'bin'

$userJavaHome = Get-EnvironmentValue -Name 'JAVA_HOME' -Scope 'User'
$userPath = Get-EnvironmentValue -Name 'Path' -Scope 'User'
Set-EnvironmentValue -Name 'JAVA_HOME' -Value $jdkHome -Scope 'User' -Expand $false
Set-EnvironmentValue -Name 'Path' -Value (Merge-JdkPath -OldPath $userPath -JdkBin $jdkBin) -Scope 'User' -Expand $true
Write-Ok "User JAVA_HOME and PATH updated"

if ($isAdmin) {
    $machinePath = Get-EnvironmentValue -Name 'Path' -Scope 'Machine'
    Set-EnvironmentValue -Name 'JAVA_HOME' -Value $jdkHome -Scope 'Machine' -Expand $false
    Set-EnvironmentValue -Name 'Path' -Value (Merge-JdkPath -OldPath $machinePath -JdkBin $jdkBin) -Scope 'Machine' -Expand $true
    Write-Ok "Machine JAVA_HOME and PATH updated"
}

try {
    Send-EnvironmentChanged
}
catch {
    Write-Warn "Could not broadcast the environment change. New terminals may need a sign-out or reboot."
}

# ------------------------------------------------------------
# 6. Update the current session and verify the result
# ------------------------------------------------------------
$env:JAVA_HOME = $jdkHome
$env:Path = Merge-JdkPath -OldPath $env:Path -JdkBin $jdkBin

Write-Step "Verification in the current session"
& java -version 2>&1 | ForEach-Object { Write-Host "  $_" }
Write-Host "  JAVA_HOME = $env:JAVA_HOME"
Write-Host "  where java:"
$whereJava = @(where.exe java 2>&1)
$whereJava | ForEach-Object { Write-Host "    $_" }

if ($whereJava.Count -gt 0 -and $whereJava[0] -notlike "$jdkBin*") {
    Write-Warn "The first java on PATH is not the new JDK 21."
    Write-Warn "Re-run this script as Administrator so the machine PATH can be updated."
}

Write-Host ""
Write-Host "Done." -ForegroundColor Green
Write-Host "Close and reopen all terminals and VS Code, then run:" -ForegroundColor Green
Write-Host "  java -version" -ForegroundColor Green
Write-Host "  javac -version" -ForegroundColor Green
Write-Host "  echo %JAVA_HOME%" -ForegroundColor Green
Write-Host ""
Write-Host "Environment backup: $backupDir" -ForegroundColor Gray
