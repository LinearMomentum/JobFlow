@echo off
setlocal
echo Installing Eclipse Temurin JDK 21 LTS for JobFlow...
echo.
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0install-jdk21.ps1"
if errorlevel 1 (
    echo.
    echo Installation failed. Review the messages above.
)
echo.
pause
