@echo off
echo ================================================
echo  Compiling Server
echo ================================================

cd /d "%~dp0Server"

javac *.java
if %errorlevel% neq 0 (
    echo.
    echo [ERROR] Compilation failed. Fix errors above.
    pause
    exit /b 1
)

echo.
echo [OK] Server compiled successfully.
pause
