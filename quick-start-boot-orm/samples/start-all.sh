#!/usr/bin/env sh
set -e

(
  cd "$(dirname "$0")/jpa-sample"
  mvn spring-boot:run
) &

(
  cd "$(dirname "$0")/mybatis-plus-sample"
  mvn spring-boot:run
) &

(
  cd "$(dirname "$0")/bean-searcher-sample"
  mvn spring-boot:run
) &

echo "Samples are starting:"
echo "- JPA sample: http://localhost:8081/orders/bootstrap"
echo "- MyBatis Plus sample: http://localhost:8082/tasks/bootstrap"
echo "- Bean Searcher sample: http://localhost:8083/reports/orders"
wait
