@echo off
chcp 65001 >nul
cd /d "%~dp0"

where javaw >nul 2>&1
if %errorlevel%==0 (
    start "" javaw -Dfile.encoding=UTF-8 -Dsun.stdout.encoding=UTF-8 -Dsun.stderr.encoding=UTF-8 -jar HybridFileXfer.jar
    exit /b 0
)

where java >nul 2>&1
if %errorlevel%==0 (
    java -Dfile.encoding=UTF-8 -Dsun.stdout.encoding=UTF-8 -Dsun.stderr.encoding=UTF-8 -jar HybridFileXfer.jar
    if errorlevel 1 pause
    exit /b %errorlevel%
)

echo 未检测到 Java 运行环境，请先安装 Java (JRE/JDK 8 及以上) 并配置到 PATH。
pause
exit /b 1
