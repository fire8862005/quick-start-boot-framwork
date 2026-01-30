# 拉取仓库的oracle
FROM registry.cn-hangzhou.aliyuncs.com/zhuyijun/oracle:19c
LABEL maintainer="roggie"
# 暴漏端口
EXPOSE 1521
# 启动命令

#docker exec -it -u oracle oracle19c bash \
#  sqlplus sys/myCIM401 as sysdba <<EOF
#ALTER USER system IDENTIFIED BY MyNewSystemPassword123;
#ALTER PROFILE DEFAULT LIMIT PASSWORD_LIFE_TIME UNLIMITED;
#EXIT;
#EOF

#docker exec -it -u oracle oracle19c bash
#sqlplus mes_test/myCIM401@//localhost:1521/ORCLPDB1