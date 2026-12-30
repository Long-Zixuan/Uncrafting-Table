@echo off
setlocal
cd /d "%~dp0"

echo ==========================================
echo  Uncrafting Table 1.20.1 - build Forge + NeoForge
echo ==========================================
echo.
echo [1/4] Forge 1.20.1  : gradlew build
call gradlew.bat build --console=plain
if errorlevel 1 goto :fail

echo.
echo [2/4] NeoForge 1.20.1 : gradlew build
cd /d "%~dp0neoforge"
call gradlew.bat build --console=plain
if errorlevel 1 goto :fail

cd /d "%~dp0"
echo.
echo [3/4] Copy jars to dist\
if not exist "dist\forge" mkdir "dist\forge"
if not exist "dist\neoforge" mkdir "dist\neoforge"
copy /y "build\libs\uncrafting_table-*.jar" "dist\forge\" >nul
if errorlevel 1 goto :fail
copy /y "neoforge\build\libs\uncrafting_table-neoforge-*.jar" "dist\neoforge\" >nul
if errorlevel 1 goto :fail

echo.
echo [4/4] Result:
dir /b "dist\forge"
dir /b "dist\neoforge"
echo.
echo Done. Jars are in dist\forge and dist\neoforge
if /i not "%~1"=="nopause" pause
exit /b 0

:fail
echo.
echo BUILD FAILED - see the log above
if /i not "%~1"=="nopause" pause
exit /b 1
