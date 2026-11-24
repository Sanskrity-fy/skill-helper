*************************** 1. row ***************************
t_stat_daily
CREATE TABLE `t_stat_daily` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `stat_date` date NOT NULL,
  `dim_type` varchar(20) NOT NULL COMMENT 'ALL/CATEGORY/SELLER',
  `dim_id` bigint NOT NULL DEFAULT '0',
  `new_user_count` int NOT NULL DEFAULT '0',
  `order_count` int NOT NULL DEFAULT '0',
  `paid_order_count` int NOT NULL DEFAULT '0',
  `finish_order_count` int NOT NULL DEFAULT '0',
  `gmv` decimal(14,2) NOT NULL DEFAULT '0.00' COMMENT '成交金额',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_date_dim` (`stat_date`,`dim_type`,`dim_id`),
  KEY `idx_dim_date` (`dim_type`,`dim_id`,`stat_date`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='日维度统计（定时任务写入）'
