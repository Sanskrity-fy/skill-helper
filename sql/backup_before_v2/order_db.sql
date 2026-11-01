-- MySQL dump 10.13  Distrib 8.0.45, for Win64 (x86_64)
--
-- Host: localhost    Database: order_db
-- ------------------------------------------------------
-- Server version	8.0.45

/*!40101 SET @OLD_CHARACTER_SET_CLIENT=@@CHARACTER_SET_CLIENT */;
/*!40101 SET @OLD_CHARACTER_SET_RESULTS=@@CHARACTER_SET_RESULTS */;
/*!40101 SET @OLD_COLLATION_CONNECTION=@@COLLATION_CONNECTION */;
/*!50503 SET NAMES utf8mb4 */;
/*!40103 SET @OLD_TIME_ZONE=@@TIME_ZONE */;
/*!40103 SET TIME_ZONE='+00:00' */;
/*!40014 SET @OLD_UNIQUE_CHECKS=@@UNIQUE_CHECKS, UNIQUE_CHECKS=0 */;
/*!40014 SET @OLD_FOREIGN_KEY_CHECKS=@@FOREIGN_KEY_CHECKS, FOREIGN_KEY_CHECKS=0 */;
/*!40101 SET @OLD_SQL_MODE=@@SQL_MODE, SQL_MODE='NO_AUTO_VALUE_ON_ZERO' */;
/*!40111 SET @OLD_SQL_NOTES=@@SQL_NOTES, SQL_NOTES=0 */;

--
-- Current Database: `order_db`
--

CREATE DATABASE /*!32312 IF NOT EXISTS*/ `order_db` /*!40100 DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci */ /*!80016 DEFAULT ENCRYPTION='N' */;

USE `order_db`;

--
-- Table structure for table `t_order`
--

DROP TABLE IF EXISTS `t_order`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `t_order` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `order_no` varchar(64) NOT NULL COMMENT '业务订单号，唯一',
  `buyer_user_id` bigint NOT NULL COMMENT '购买人id',
  `seller_count` int NOT NULL DEFAULT '1' COMMENT '本单涉及的服务商数量',
  `seller_user_id` bigint DEFAULT NULL COMMENT '已废弃：卖家下沉到 t_order_item.seller_user_id，保留仅为回滚兼容',
  `total_amount` decimal(10,2) NOT NULL COMMENT '订单总金额',
  `pay_amount` decimal(10,2) NOT NULL COMMENT '实付金额',
  `seller_distance_m` int DEFAULT NULL COMMENT '最近的卖家地址到买家地址的距离(米)，下单时快照',
  `order_status` varchar(20) DEFAULT NULL COMMENT '订单支付状态(枚举名)',
  `pay_time` datetime DEFAULT NULL COMMENT '支付时间',
  `finish_time` datetime DEFAULT NULL COMMENT '完成时间',
  `cancel_time` datetime DEFAULT NULL COMMENT '取消时间',
  `remark` varchar(500) DEFAULT NULL COMMENT '买家备注',
  `is_deleted` tinyint DEFAULT '0',
  `create_time` datetime DEFAULT CURRENT_TIMESTAMP,
  `update_time` datetime DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_order_no` (`order_no`),
  KEY `idx_buyer` (`buyer_user_id`),
  KEY `idx_seller` (`seller_user_id`),
  KEY `idx_status` (`order_status`)
) ENGINE=InnoDB AUTO_INCREMENT=4 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='订单主表';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `t_order`
--

LOCK TABLES `t_order` WRITE;
/*!40000 ALTER TABLE `t_order` DISABLE KEYS */;
INSERT INTO `t_order` VALUES (2,'20261021155252062384',5,1,3,41.00,41.00,NULL,'PAYING',NULL,NULL,NULL,NULL,0,'2026-10-21 15:52:53','2026-10-27 00:38:30'),(3,'20261027000520684969',5,1,NULL,82.00,82.00,NULL,'FINISHED','2026-10-27 00:05:30','2026-10-27 00:05:30',NULL,'支付链路联调',0,'2026-10-27 00:05:21','2026-10-27 00:05:30');
/*!40000 ALTER TABLE `t_order` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `t_order_address`
--

DROP TABLE IF EXISTS `t_order_address`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `t_order_address` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `order_id` bigint NOT NULL COMMENT '订单id(t_order.id)',
  `order_no` varchar(64) NOT NULL COMMENT '订单号',
  `addr_type` tinyint NOT NULL COMMENT '1买家收货地址 2卖家服务地址',
  `seller_user_id` bigint DEFAULT NULL COMMENT '仅 addr_type=2：该地址属于哪个卖家',
  `sub_order_no` varchar(64) DEFAULT NULL COMMENT '仅 addr_type=2：对应子订单号',
  `contact_name` varchar(30) NOT NULL COMMENT '联系人姓名(买家为收件人，卖家为发货/服务人)',
  `contact_phone` varchar(20) NOT NULL COMMENT '联系电话',
  `province` varchar(20) NOT NULL COMMENT '省',
  `city` varchar(20) NOT NULL COMMENT '市',
  `district` varchar(20) NOT NULL COMMENT '区/县',
  `detail_address` varchar(255) NOT NULL COMMENT '详细地址',
  `lng` decimal(10,7) DEFAULT NULL COMMENT '快照经度(GCJ-02)',
  `lat` decimal(10,7) DEFAULT NULL COMMENT '快照纬度(GCJ-02)',
  `distance_m` int DEFAULT NULL COMMENT '与买家地址的距离(米)；仅 addr_type=2',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_order` (`order_id`,`addr_type`),
  KEY `idx_seller` (`seller_user_id`)
) ENGINE=InnoDB AUTO_INCREMENT=3 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='订单地址快照(下单后不可变)';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `t_order_address`
--

LOCK TABLES `t_order_address` WRITE;
/*!40000 ALTER TABLE `t_order_address` DISABLE KEYS */;
INSERT INTO `t_order_address` VALUES (1,3,'20261027000520684969',1,NULL,NULL,'余航','17784717416','湖南省','长沙市','芙蓉区','亚信科技',NULL,NULL,NULL,'2026-10-27 00:05:21'),(2,3,'20261027000520684969',2,3,'20261027000520684969-S1','FanYi','17784717416','重庆市','重庆市','南川区','daad',NULL,NULL,NULL,'2026-10-27 00:05:21');
/*!40000 ALTER TABLE `t_order_address` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `t_order_item`
--

DROP TABLE IF EXISTS `t_order_item`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `t_order_item` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `order_id` bigint NOT NULL,
  `order_no` varchar(64) NOT NULL,
  `seller_user_id` bigint DEFAULT NULL COMMENT '服务商id(明细级，一单可多卖家)',
  `sub_order_no` varchar(64) DEFAULT NULL COMMENT '子订单号：同一卖家的明细共享一个',
  `skill_id` bigint NOT NULL COMMENT '技能id',
  `skill_title` varchar(200) DEFAULT NULL,
  `skill_price` decimal(10,2) DEFAULT NULL,
  `num` int DEFAULT '1',
  `subtotal` decimal(10,2) DEFAULT NULL COMMENT '小计 = skill_price * num，落库避免每次重算',
  `discount_amount` decimal(10,2) NOT NULL DEFAULT '0.00' COMMENT '该明细的优惠金额(预留给优惠券)',
  `fulfill_status` varchar(20) NOT NULL DEFAULT 'WAIT_ACCEPT' COMMENT '履约状态: WAIT_ACCEPT/ACCEPTED/DELIVERED/FINISHED/REFUNDED',
  `is_deleted` tinyint DEFAULT '0',
  `create_time` datetime DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_order_id` (`order_id`),
  KEY `idx_order_no` (`order_no`),
  KEY `idx_order` (`order_id`),
  KEY `idx_seller` (`seller_user_id`,`fulfill_status`),
  KEY `idx_sub_order` (`sub_order_no`)
) ENGINE=InnoDB AUTO_INCREMENT=5 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='订单明细表';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `t_order_item`
--

LOCK TABLES `t_order_item` WRITE;
/*!40000 ALTER TABLE `t_order_item` DISABLE KEYS */;
INSERT INTO `t_order_item` VALUES (3,2,'20261021155252062384',3,'20261021155252062384-S1',2,'Java后端项目开发',41.00,1,41.00,0.00,'WAIT_ACCEPT',0,'2026-10-21 15:52:53'),(4,3,'20261027000520684969',3,'20261027000520684969-S1',2,'Java后端项目开发',41.00,2,82.00,0.00,'FINISHED',0,'2026-10-27 00:05:21');
/*!40000 ALTER TABLE `t_order_item` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `t_order_log`
--

DROP TABLE IF EXISTS `t_order_log`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `t_order_log` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `order_id` bigint NOT NULL,
  `order_no` varchar(64) DEFAULT NULL,
  `before_status` varchar(20) DEFAULT NULL,
  `after_status` varchar(20) DEFAULT NULL,
  `operate_desc` varchar(255) DEFAULT NULL COMMENT '操作描述',
  `operator` varchar(100) DEFAULT NULL,
  `create_time` datetime DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_order_id` (`order_id`)
) ENGINE=InnoDB AUTO_INCREMENT=14 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='订单状态流水日志';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `t_order_log`
--

LOCK TABLES `t_order_log` WRITE;
/*!40000 ALTER TABLE `t_order_log` DISABLE KEYS */;
INSERT INTO `t_order_log` VALUES (3,2,'20261021155252062384',NULL,'WAIT_PAY','创建订单，共 1 项，合计 ¥41.00','5','2026-10-21 15:52:53'),(4,2,'20261021155252062384','WAIT_PAY','PAYING','发起支付宝支付','5','2026-10-27 00:03:54'),(5,2,'20261021155252062384','PAYING','PAYING','发起支付宝支付','5','2026-10-27 00:04:02'),(6,3,'20261027000520684969',NULL,'WAIT_PAY','创建订单：共 1 项，1 个服务商，合计 ¥82.00','5','2026-10-27 00:05:21'),(7,3,'20261027000520684969','WAIT_PAY','PAYING','发起支付宝支付','5','2026-10-27 00:05:29'),(8,3,'20261027000520684969','PAYING','PAID','支付宝支付成功，交易号=20261027220019293290000000001','alipay-mq','2026-10-27 00:05:30'),(9,3,'20261027000520684969','PAID','PAID','买家确认子单 20261027000520684969-S1 完成（1 项）','5','2026-10-27 00:05:30'),(10,3,'20261027000520684969','PAID','FINISHED','所有子单已完成，整单交易完成','system','2026-10-27 00:05:30'),(11,2,'20261021155252062384','PAYING','PAYING','发起支付宝支付','5','2026-10-27 00:12:14'),(12,2,'20261021155252062384','PAYING','PAYING','发起支付宝支付','5','2026-10-27 00:24:07'),(13,2,'20261021155252062384','PAYING','PAYING','发起支付宝支付','5','2026-10-27 00:38:30');
/*!40000 ALTER TABLE `t_order_log` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `t_order_pdf_record`
--

DROP TABLE IF EXISTS `t_order_pdf_record`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `t_order_pdf_record` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `order_id` bigint NOT NULL,
  `order_no` varchar(64) NOT NULL,
  `pdf_url` varchar(255) DEFAULT NULL COMMENT 'pdf文件访问地址',
  `generate_status` tinyint DEFAULT '0' COMMENT '0待生成 1生成成功 2生成失败',
  `fail_reason` varchar(500) DEFAULT NULL COMMENT '失败原因',
  `is_deleted` tinyint DEFAULT '0',
  `create_time` datetime DEFAULT CURRENT_TIMESTAMP,
  `update_time` datetime DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_order_id` (`order_id`),
  KEY `idx_gen_status` (`generate_status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='订单PDF生成记录';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `t_order_pdf_record`
--

LOCK TABLES `t_order_pdf_record` WRITE;
/*!40000 ALTER TABLE `t_order_pdf_record` DISABLE KEYS */;
/*!40000 ALTER TABLE `t_order_pdf_record` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Dumping routines for database 'order_db'
--
/*!50003 DROP PROCEDURE IF EXISTS `sh_backfill_status` */;
/*!50003 SET @saved_cs_client      = @@character_set_client */ ;
/*!50003 SET @saved_cs_results     = @@character_set_results */ ;
/*!50003 SET @saved_col_connection = @@collation_connection */ ;
/*!50003 SET character_set_client  = utf8mb4 */ ;
/*!50003 SET character_set_results = utf8mb4 */ ;
/*!50003 SET collation_connection  = utf8mb4_0900_ai_ci */ ;
/*!50003 SET @saved_sql_mode       = @@sql_mode */ ;
/*!50003 SET sql_mode              = 'ONLY_FULL_GROUP_BY,STRICT_TRANS_TABLES,NO_ZERO_IN_DATE,NO_ZERO_DATE,ERROR_FOR_DIVISION_BY_ZERO,NO_ENGINE_SUBSTITUTION' */ ;
DELIMITER ;;
CREATE DEFINER=`root`@`localhost` PROCEDURE `sh_backfill_status`(IN p_schema VARCHAR(64), IN p_table VARCHAR(64),
                                    IN p_col VARCHAR(64), IN p_else VARCHAR(20))
BEGIN
    IF EXISTS (SELECT 1 FROM information_schema.columns
               WHERE table_schema = p_schema AND table_name = p_table
                 AND column_name = CONCAT(p_col, '_code')) THEN
        SET @s = CONCAT(
            'UPDATE `', p_schema, '`.`', p_table, '` SET `', p_col, '_code` = CASE `', p_col, '` ',
            'WHEN 1 THEN ''WAIT_PAY'' ',
            'WHEN 2 THEN ''PAYING'' ',
            'WHEN 3 THEN ''PAID'' ',
            'WHEN 4 THEN ''PAY_FAIL'' ',
            'WHEN 5 THEN ''FINISHED'' ',
            'ELSE ', IF(p_else IS NULL, 'NULL', CONCAT('''', p_else, '''')), ' END ',
            'WHERE `', p_col, '_code` IS NULL');
        PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;
    END IF;
END ;;
DELIMITER ;
/*!50003 SET sql_mode              = @saved_sql_mode */ ;
/*!50003 SET character_set_client  = @saved_cs_client */ ;
/*!50003 SET character_set_results = @saved_cs_results */ ;
/*!50003 SET collation_connection  = @saved_col_connection */ ;
/*!50003 DROP PROCEDURE IF EXISTS `sh_replace_status_column` */;
/*!50003 SET @saved_cs_client      = @@character_set_client */ ;
/*!50003 SET @saved_cs_results     = @@character_set_results */ ;
/*!50003 SET @saved_col_connection = @@collation_connection */ ;
/*!50003 SET character_set_client  = utf8mb4 */ ;
/*!50003 SET character_set_results = utf8mb4 */ ;
/*!50003 SET collation_connection  = utf8mb4_0900_ai_ci */ ;
/*!50003 SET @saved_sql_mode       = @@sql_mode */ ;
/*!50003 SET sql_mode              = 'ONLY_FULL_GROUP_BY,STRICT_TRANS_TABLES,NO_ZERO_IN_DATE,NO_ZERO_DATE,ERROR_FOR_DIVISION_BY_ZERO,NO_ENGINE_SUBSTITUTION' */ ;
DELIMITER ;;
CREATE DEFINER=`root`@`localhost` PROCEDURE `sh_replace_status_column`(IN p_schema VARCHAR(64), IN p_table VARCHAR(64), IN p_col VARCHAR(64))
BEGIN
    DECLARE v_old_numeric INT DEFAULT 0;
    DECLARE v_new_exists  INT DEFAULT 0;

    SELECT COUNT(*) INTO v_old_numeric FROM information_schema.columns
     WHERE table_schema = p_schema AND table_name = p_table AND column_name = p_col
       AND data_type IN ('tinyint', 'smallint', 'mediumint', 'int', 'bigint');

    SELECT COUNT(*) INTO v_new_exists FROM information_schema.columns
     WHERE table_schema = p_schema AND table_name = p_table AND column_name = CONCAT(p_col, '_code');

    IF v_old_numeric > 0 AND v_new_exists > 0 THEN
        SET @s = CONCAT('ALTER TABLE `', p_schema, '`.`', p_table, '` DROP COLUMN `', p_col, '`');
        PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;

        SET @s = CONCAT('ALTER TABLE `', p_schema, '`.`', p_table,
                        '` RENAME COLUMN `', p_col, '_code` TO `', p_col, '`');
        PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;
    END IF;
END ;;
DELIMITER ;
/*!50003 SET sql_mode              = @saved_sql_mode */ ;
/*!50003 SET character_set_client  = @saved_cs_client */ ;
/*!50003 SET character_set_results = @saved_cs_results */ ;
/*!50003 SET collation_connection  = @saved_col_connection */ ;
/*!40103 SET TIME_ZONE=@OLD_TIME_ZONE */;

/*!40101 SET SQL_MODE=@OLD_SQL_MODE */;
/*!40014 SET FOREIGN_KEY_CHECKS=@OLD_FOREIGN_KEY_CHECKS */;
/*!40014 SET UNIQUE_CHECKS=@OLD_UNIQUE_CHECKS */;
/*!40101 SET CHARACTER_SET_CLIENT=@OLD_CHARACTER_SET_CLIENT */;
/*!40101 SET CHARACTER_SET_RESULTS=@OLD_CHARACTER_SET_RESULTS */;
/*!40101 SET COLLATION_CONNECTION=@OLD_COLLATION_CONNECTION */;
/*!40111 SET SQL_NOTES=@OLD_SQL_NOTES */;

-- Dump completed on 2026-11-01 21:51:31
