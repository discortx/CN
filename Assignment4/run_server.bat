@echo off
echo ================================================
echo  Starting Server on port 9090
echo ================================================

cd /d "%~dp0Server"

if not exist "Server.class" (
    echo [ERROR] Server.class not found. Run compile_server.bat first.
    pause
    exit /b 1
)

echo Server is running. Press Ctrl+C to stop.
echo.
java Server
pause
