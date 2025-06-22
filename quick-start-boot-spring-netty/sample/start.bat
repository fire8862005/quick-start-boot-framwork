@echo off
echo 启动 Netty Starter 示例服务...
echo.

REM 检查 Java 版本
java -version >nul 2>&1
if errorlevel 1 (
    echo 错误: 未找到 Java 环境，请确保已安装 Java 17 或更高版本
    pause
    exit /b 1
)

REM 检查 Maven
mvn -version >nul 2>&1
if errorlevel 1 (
    echo 错误: 未找到 Maven，请确保已安装 Maven
    pause
    exit /b 1
)

echo 正在编译项目...
call mvn clean compile -q
if errorlevel 1 (
    echo 编译失败，请检查错误信息
    pause
    exit /b 1
)

echo 启动服务...
echo 服务将在以下端口启动:
echo - HTTP API: http://localhost:8080
echo - Netty TCP: localhost:8999
echo.
echo 按 Ctrl+C 停止服务
echo.

call mvn spring-boot:run

pause 