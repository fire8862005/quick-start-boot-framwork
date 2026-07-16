# 基于仓库统一版本的 RocketMQ 5.3.3，保持 docker-compose 继续使用 build + image: rocketmq:5.3.3 的风格。
ARG BASE_IMAGE_REPOSITORY
ARG BASE_IMAGE_TAG
FROM ${BASE_IMAGE_REPOSITORY}:${BASE_IMAGE_TAG}

LABEL maintainer="roggie"

# 将单 broker 开发配置直接烘焙进镜像，避免 compose 每次再额外挂载版本路径相关文件。
COPY conf/broker.conf /home/rocketmq/broker.conf
