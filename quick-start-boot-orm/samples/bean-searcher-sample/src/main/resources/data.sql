insert into t_customer(id, customer_name) values (1, '张三');
insert into t_customer(id, customer_name) values (2, '李四');

insert into t_order(id, customer_id, order_no, deleted) values (100, 1, 'SO-100', 0);
insert into t_order(id, customer_id, order_no, deleted) values (200, 2, 'SO-200', 0);

insert into t_order_item(id, order_id, total_amount) values (1001, 100, 88.50);
insert into t_order_item(id, order_id, total_amount) values (1002, 100, 12.50);
insert into t_order_item(id, order_id, total_amount) values (2001, 200, 50.00);
