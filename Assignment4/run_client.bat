@echo off
echo ================================================
echo  Launching JavaFX Chat Client
echo ================================================

SET JAVAFX_LIB=D:\P\Program Files\javafx-sdk-26.0.1\lib

if not exist "%JAVAFX_LIB%" (
    echo.
    echo [ERROR] JavaFX lib folder not found at:
    echo         %JAVAFX_LIB%
    echo.
    echo  Update the JAVAFX_LIB line in run_client.bat
    echo.
    pause
    exit /b 1
)

cd /d "%~dp0Client"

if not exist "Main.class" (
    echo [ERROR] Main.class not found. Run compile_client.bat first.
    pause
    exit /b 1
)

java --module-path "%JAVAFX_LIB%" --add-modules javafx.controls,javafx.fxml Main

pause
