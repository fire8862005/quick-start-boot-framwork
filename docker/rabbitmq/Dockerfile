# NOTE: THIS DOCKERFILE IS GENERATED VIA "apply-templates.sh"
# PLEASE DO NOT EDIT IT DIRECTLY.

FROM rabbitmq:4.0-alpine

# 安装依赖工具并启用管理插件
RUN set -eux; \
    # 启用管理插件
    rabbitmq-plugins enable --offline rabbitmq_management; \
    # 启用旧式指标收集器（如果被禁用）
    rm -f /etc/rabbitmq/conf.d/20-management_agent.disable_metrics_collector.conf; \
    # 复制 rabbitmqadmin 工具
    cp /plugins/rabbitmq_management-*/priv/www/cli/rabbitmqadmin /usr/local/bin/rabbitmqadmin; \
    [ -s /usr/local/bin/rabbitmqadmin ]; \
    chmod +x /usr/local/bin/rabbitmqadmin; \
    # 安装 Python3 和 wget/curl 用于下载插件
    apk add --no-cache python3 wget; \
    # 验证 rabbitmqadmin 是否正常
    rabbitmqadmin --version

# 下载并安装延时消息插件 (请根据 RabbitMQ 版本选择正确的插件版本)
# 注意：rabbitmq_delayed_message_exchange v3.12.0 支持 RabbitMQ 3.9 - 3.13
# 您使用的是 4.0，建议确认兼容性或使用最新版
# 查看最新发布：https://github.com/rabbitmq/rabbitmq-delayed-message-exchange/releases
ENV DELAYED_PLUGIN_VERSION=3.12.0
RUN set -eux; \
    cd /tmp; \
    wget -O rabbitmq_delayed_message_exchange-${DELAYED_PLUGIN_VERSION}.ez \
        https://github.com/rabbitmq/rabbitmq-delayed-message-exchange/releases/download/v${DELAYED_PLUGIN_VERSION}/rabbitmq_delayed_message_exchange-${DELAYED_PLUGIN_VERSION}.ez; \
    # 将插件移动到 RabbitMQ 插件目录
    mv rabbitmq_delayed_message_exchange-${DELAYED_PLUGIN_VERSION}.ez /plugins/; \
    # 启用插件
    rabbitmq-plugins enable --offline rabbitmq_delayed_message_exchange; \
    # 清理临时文件
    rm -f /tmp/rabbitmq_delayed_message_exchange-${DELAYED_PLUGIN_VERSION}.ez

# 暴露端口：5672 (AMQP), 15672 (Management UI), 15671 (Management HTTPS)
EXPOSE 5672 15671 15672

# 可选：设置默认用户和密码（生产环境请通过环境变量配置）
# ENV RABBITMQ_DEFAULT_USER=admin
# ENV RABBITMQ_DEFAULT_PASS=secret