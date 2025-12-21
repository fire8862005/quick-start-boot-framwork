# Docker 环境重建工具（Bind Mount 场景）

## 🎯 适用场景
- 你的 `docker-compose.yml` 使用 **Windows 路径绑定挂载**（如 `D:/wslDistroStorage/...`）
- `docker_data.vhdx` 膨胀到数百 GB，但真实数据在 Windows 磁盘上
- 你希望 **一键释放磁盘空间**，同时 **不丢失任何业务数据**

## 🔧 使用步骤

1. **确保你的数据目录存在**  
   例如：
    - `D:\wslDistroStorage\Docker\Data\oracle19c\data`
    - `D:\wslDistroStorage\Docker\Data\nacos\io`

2. **双击运行 `run.bat`**
    - 脚本会自动请求管理员权限
    - 按提示按回车确认操作

3. **等待 Docker Desktop 重启**
    - 系统托盘图标变为常亮即表示就绪

4. **重新启动你的服务**  
   在每个项目目录执行：
   ```bash
   docker-compose up -d