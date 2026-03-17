package quick.start.boot.orm.samples.jpa;

import org.springframework.data.jpa.repository.JpaRepository;

/**
 * 示例订单仓储。
 */
public interface OrderRepository extends JpaRepository<OrderEntity, Long> {
}
