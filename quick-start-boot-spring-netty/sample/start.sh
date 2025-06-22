#!/bin/bash

echo "启动 Netty Starter 示例服务..."
echo

# 检查 Java 版本
if ! command -v java &> /dev/null; then
    echo "错误: 未找到 Java 环境，请确保已安装 Java 17 或更高版本"
    exit 1
fi

# 检查 Maven
if ! command -v mvn &> /dev/null; then
    echo "错误: 未找到 Maven，请确保已安装 Maven"
    exit 1
fi

echo "正在编译项目..."
mvn clean compile -q
if [ $? -ne 0 ]; then
    echo "编译失败，请检查错误信息"
    exit 1
fi

echo "启动服务..."
echo "服务将在以下端口启动:"
echo "- HTTP API: http://localhost:8080"
echo "- Netty TCP: localhost:8999"
echo
echo "按 Ctrl+C 停止服务"
echo

mvn spring-boot:run 