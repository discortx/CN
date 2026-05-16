@echo off
echo ================================================
echo  Compiling JavaFX Client
echo ================================================

SET JAVAFX_LIB=D:\P\Program Files\javafx-sdk-26.0.1\lib

if not exist "%JAVAFX_LIB%" (
    echo.
    echo [ERROR] JavaFX lib folder not found at:
    echo         %JAVAFX_LIB%
    echo.
    echo  Update the JAVAFX_LIB line in compile_client.bat
    echo.
    pause
    exit /b 1
)

cd /d "%~dp0Client"

javac --module-path "%JAVAFX_LIB%" --add-modules javafx.controls,javafx.fxml *.java

if %errorlevel% neq 0 (
    echo.
    echo [ERROR] Compilation failed. See errors above.
    pause
    exit /b 1
)

echo.
echo [OK] Client compiled successfully.
pause
