# 拉取仓库的oracle
ARG BASE_IMAGE_REPOSITORY
ARG BASE_IMAGE_TAG
FROM ${BASE_IMAGE_REPOSITORY}:${BASE_IMAGE_TAG}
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