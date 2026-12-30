@echo off
setlocal EnableExtensions
rem Start the Antigravity agy-byom gateway on http://127.0.0.1:24180 (Windows).
rem This is NOT Mitra and NOT Ollama. It is the local gateway Antigravity
rem expects when CLOUD_CODE_URL points at 127.0.0.1:24180.
rem Double-click this file, or run:  scripts\start-24180-gateway.cmd

echo == Starting agy-byom gateway on 127.0.0.1:24180 ...

where npx.cmd >nul 2>&1
if errorlevel 1 (
    echo ERROR: npx.cmd not found. Install Node.js 18+ first, then run this again.
    pause
    exit /b 1
)

echo Installing / updating agy-byom and starting its background service...
echo This can take a minute. Please wait...
call npx.cmd -y agy-byom@latest install
if errorlevel 1 (
    echo.
    echo ERROR: agy-byom install failed. Copy the error text above and share it.
    pause
    exit /b 1
)

echo.
echo Checking http://127.0.0.1:24180/healthz ...
set "OK="
for /L %%i in (1,1,10) do (
    if not defined OK (
        curl.exe -s -o nul -w "%%{http_code}" http://127.0.0.1:24180/healthz 2>nul | findstr /C:"200" >nul && set "OK=1"
        if not defined OK timeout /t 1 /nobreak >nul
    )
)

if defined OK (
    echo.
    echo SUCCESS: gateway is UP on 127.0.0.1:24180.
    echo Now fully close Antigravity and open it again ^(it reads the endpoint at startup^).
    echo If Antigravity still shows the old error, quit it completely ^(including tray^) and reopen.
) (
    echo.
    echo Gateway did not answer yet on 24180.
    echo Run this in PowerShell, one line, and share the output:
    echo   agy-byom doctor
)

pause
