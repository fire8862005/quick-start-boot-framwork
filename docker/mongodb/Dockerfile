# 拉取仓库的redis
FROM mongo:5.0.16-focal
LABEL maintainer="roggie"
# 将本地mongo配置文件替换到镜像里
COPY mongoInit.sh /docker-entrypoint-initdb.d/mongoInit.sh
# 暴漏端口
EXPOSE 27017
# 启动命令