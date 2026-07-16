# 拉取仓库的redis
ARG BASE_IMAGE_REPOSITORY
ARG BASE_IMAGE_TAG
FROM ${BASE_IMAGE_REPOSITORY}:${BASE_IMAGE_TAG}
LABEL maintainer="roggie"
# 将本地redis配置文件替换到镜像里
#COPY redis.conf /usr/local/etc/redis/redis.conf
# 暴漏端口
EXPOSE 6379
# 启动命令
CMD [ "redis-server", "/usr/local/etc/redis/redis.conf" ]

#requirepass 你的密码
##daemonize yes  #是否开启守护
#bind 0.0.0.0
#appendonly no  #开启aof缓存，但是要频繁I/O，建议关掉
#maxmemory 1024MB  #最大内存限制，否则可能内存撑爆
##maxmemory 3GB
#maxmemory-policy volatile-ttl #淘汰策略，如果内存撑爆了不会拒绝插入数据

