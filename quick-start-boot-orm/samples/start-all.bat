@echo off
setlocal

start "orm-jpa-sample" cmd /c "cd /d %~dp0jpa-sample && mvn spring-boot:run"
start "orm-mybatis-plus-sample" cmd /c "cd /d %~dp0mybatis-plus-sample && mvn spring-boot:run"
start "orm-bean-searcher-sample" cmd /c "cd /d %~dp0bean-searcher-sample && mvn spring-boot:run"

echo Samples are starting:
echo - JPA sample: http://localhost:8081/orders/bootstrap
echo - MyBatis Plus sample: http://localhost:8082/tasks/bootstrap
echo - Bean Searcher sample: http://localhost:8083/reports/orders
