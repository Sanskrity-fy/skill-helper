-- MySQL dump 10.13  Distrib 8.0.45, for Win64 (x86_64)
--
-- Host: localhost    Database: pay_db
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
-- Current Database: `pay_db`
--

CREATE DATABASE /*!32312 IF NOT EXISTS*/ `pay_db` /*!40100 DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci */ /*!80016 DEFAULT ENCRYPTION='N' */;

USE `pay_db`;

--
-- Table structure for table `t_pay_record`
--

DROP TABLE IF EXISTS `t_pay_record`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `t_pay_record` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `order_no` varchar(64) DEFAULT NULL COMMENT '我方订单号(t_order.order_no)',
  `out_trade_no` varchar(64) NOT NULL COMMENT '我方业务订单号',
  `trade_no` varchar(128) DEFAULT NULL COMMENT '支付宝交易号',
  `pay_amount` decimal(10,2) NOT NULL,
  `pay_status` tinyint DEFAULT NULL COMMENT '0待支付 1支付成功 2支付失败',
  `pay_type` tinyint DEFAULT '1' COMMENT '1支付宝沙箱',
  `callback_content` text COMMENT '回调原始报文',
  `is_deleted` tinyint DEFAULT '0',
  `create_time` datetime DEFAULT CURRENT_TIMESTAMP,
  `update_time` datetime DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_out_trade_no` (`out_trade_no`),
  KEY `idx_trade_no` (`trade_no`),
  KEY `idx_order_no` (`order_no`)
) ENGINE=InnoDB AUTO_INCREMENT=8 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='支付流水表';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `t_pay_record`
--

LOCK TABLES `t_pay_record` WRITE;
/*!40000 ALTER TABLE `t_pay_record` DISABLE KEYS */;
INSERT INTO `t_pay_record` VALUES (2,'20261021155252062384','20261021155252062384_1793030634071',NULL,41.00,0,1,NULL,0,'2026-10-27 00:03:54','2026-10-27 00:03:54'),(3,'20261021155252062384','20261021155252062384_1793030642424',NULL,41.00,0,1,NULL,0,'2026-10-27 00:04:02','2026-10-27 00:04:02'),(4,'20261027000520684969','20261027000520684969_1793030729192',NULL,82.00,0,1,NULL,0,'2026-10-27 00:05:29','2026-10-27 00:05:29'),(5,'20261021155252062384','20261021155252062384_1793031133941',NULL,41.00,0,1,NULL,0,'2026-10-27 00:12:14','2026-10-27 00:12:14'),(6,'20261021155252062384','20261021155252062384_1793031846917',NULL,41.00,0,1,NULL,0,'2026-10-27 00:24:07','2026-10-27 00:24:07'),(7,'20261021155252062384','20261021155252062384_1793032710090',NULL,41.00,0,1,NULL,0,'2026-10-27 00:38:30','2026-10-27 00:38:30');
/*!40000 ALTER TABLE `t_pay_record` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `t_refund_record`
--

DROP TABLE IF EXISTS `t_refund_record`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `t_refund_record` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `out_trade_no` varchar(64) NOT NULL COMMENT '原订单号',
  `refund_no` varchar(64) NOT NULL COMMENT '退款单号',
  `refund_amount` decimal(10,2) NOT NULL,
  `refund_status` tinyint DEFAULT NULL COMMENT '0退款中 1成功 2失败',
  `refund_reason` varchar(255) DEFAULT NULL,
  `is_deleted` tinyint DEFAULT '0',
  `create_time` datetime DEFAULT CURRENT_TIMESTAMP,
  `update_time` datetime DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_refund_no` (`refund_no`),
  KEY `idx_out_trade_no` (`out_trade_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='退款记录表';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `t_refund_record`
--

LOCK TABLES `t_refund_record` WRITE;
/*!40000 ALTER TABLE `t_refund_record` DISABLE KEYS */;
/*!40000 ALTER TABLE `t_refund_record` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Dumping routines for database 'pay_db'
--
/*!40103 SET TIME_ZONE=@OLD_TIME_ZONE */;

/*!40101 SET SQL_MODE=@OLD_SQL_MODE */;
/*!40014 SET FOREIGN_KEY_CHECKS=@OLD_FOREIGN_KEY_CHECKS */;
/*!40014 SET UNIQUE_CHECKS=@OLD_UNIQUE_CHECKS */;
/*!40101 SET CHARACTER_SET_CLIENT=@OLD_CHARACTER_SET_CLIENT */;
/*!40101 SET CHARACTER_SET_RESULTS=@OLD_CHARACTER_SET_RESULTS */;
/*!40101 SET COLLATION_CONNECTION=@OLD_COLLATION_CONNECTION */;
/*!40111 SET SQL_NOTES=@OLD_SQL_NOTES */;

-- Dump completed on 2026-11-01 21:51:31
