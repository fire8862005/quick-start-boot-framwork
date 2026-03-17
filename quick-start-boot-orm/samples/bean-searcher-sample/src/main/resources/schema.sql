create table t_customer
(
    id bigint primary key,
    customer_name varchar(64)
);

create table t_order
(
    id bigint primary key,
    customer_id bigint,
    order_no varchar(64),
    deleted int default 0
);

create table t_order_item
(
    id bigint primary key,
    order_id bigint,
    total_amount decimal(18,2)
);
