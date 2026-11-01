-- MySQL dump 10.13  Distrib 8.0.45, for Win64 (x86_64)
--
-- Host: localhost    Database: user_db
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
-- Current Database: `user_db`
--

CREATE DATABASE /*!32312 IF NOT EXISTS*/ `user_db` /*!40100 DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci */ /*!80016 DEFAULT ENCRYPTION='N' */;

USE `user_db`;

--
-- Table structure for table `t_permission`
--

DROP TABLE IF EXISTS `t_permission`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `t_permission` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `perm_name` varchar(100) NOT NULL COMMENT '权限名称',
  `perm_code` varchar(100) NOT NULL COMMENT '权限标识',
  `type` tinyint DEFAULT NULL COMMENT '菜单/按钮',
  `parent_id` bigint DEFAULT '0',
  `is_deleted` tinyint DEFAULT '0',
  `create_time` datetime DEFAULT CURRENT_TIMESTAMP,
  `update_time` datetime DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_perm_code` (`perm_code`)
) ENGINE=InnoDB AUTO_INCREMENT=12 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='权限';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `t_permission`
--

LOCK TABLES `t_permission` WRITE;
/*!40000 ALTER TABLE `t_permission` DISABLE KEYS */;
INSERT INTO `t_permission` VALUES (1,'支付订单','order:pay',2,0,0,'2026-10-15 16:23:08','2026-10-15 16:23:08'),(2,'取消订单','order:cancel',2,0,0,'2026-10-15 16:23:08','2026-10-15 16:23:08'),(3,'申请退款','order:refund:apply',2,0,0,'2026-10-15 16:23:08','2026-10-15 16:23:08'),(4,'发布技能','skill:publish',2,0,0,'2026-10-15 16:23:08','2026-10-15 16:23:08'),(5,'接单','order:accept',2,0,0,'2026-10-15 16:23:08','2026-10-15 16:23:08'),(6,'交付订单','order:deliver',2,0,0,'2026-10-15 16:23:08','2026-10-15 16:23:08'),(7,'技能审核','skill:audit',2,0,0,'2026-10-15 16:23:08','2026-10-15 16:23:08'),(8,'退款审核','order:refund:audit',2,0,0,'2026-10-15 16:23:08','2026-10-15 16:23:08'),(9,'用户管理','user:manage',1,0,0,'2026-10-15 16:23:08','2026-10-15 16:23:08'),(10,'角色权限管理','role:manage',1,0,0,'2026-10-15 16:23:08','2026-10-15 16:23:08'),(11,'技能类目管理','skill:category:manage',1,0,0,'2026-10-20 15:38:29','2026-10-20 15:38:29');
/*!40000 ALTER TABLE `t_permission` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `t_role`
--

DROP TABLE IF EXISTS `t_role`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `t_role` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `role_name` varchar(50) NOT NULL COMMENT '角色名称',
  `role_code` varchar(50) NOT NULL COMMENT '角色编码',
  `description` varchar(255) DEFAULT NULL,
  `is_deleted` tinyint DEFAULT '0',
  `create_time` datetime DEFAULT CURRENT_TIMESTAMP,
  `update_time` datetime DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_role_code` (`role_code`)
) ENGINE=InnoDB AUTO_INCREMENT=5 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='角色';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `t_role`
--

LOCK TABLES `t_role` WRITE;
/*!40000 ALTER TABLE `t_role` DISABLE KEYS */;
INSERT INTO `t_role` VALUES (1,'普通会员','user','普通会员账号权限',0,'2026-10-09 16:01:10','2026-10-20 16:09:05'),(2,'客户','customer','下单、支付、申请退款',0,'2026-10-15 16:23:08','2026-10-15 16:23:08'),(3,'卖家','provider','发布技能、接单、交付',0,'2026-10-15 16:23:08','2026-10-15 16:23:08'),(4,'管理员','admin','审核、退款审核、用户与角色管理',0,'2026-10-15 16:23:08','2026-10-15 16:23:08');
/*!40000 ALTER TABLE `t_role` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `t_role_permission`
--

DROP TABLE IF EXISTS `t_role_permission`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `t_role_permission` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `role_id` bigint NOT NULL COMMENT '角色ID',
  `perm_id` bigint NOT NULL COMMENT '权限ID',
  `create_time` datetime DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_role_perm` (`role_id`,`perm_id`),
  KEY `idx_perm_id` (`perm_id`)
) ENGINE=InnoDB AUTO_INCREMENT=12 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='角色权限关联';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `t_role_permission`
--

LOCK TABLES `t_role_permission` WRITE;
/*!40000 ALTER TABLE `t_role_permission` DISABLE KEYS */;
INSERT INTO `t_role_permission` VALUES (1,3,5,'2026-10-15 16:23:08'),(2,2,2,'2026-10-15 16:23:08'),(3,3,6,'2026-10-15 16:23:08'),(4,2,1,'2026-10-15 16:23:08'),(5,2,3,'2026-10-15 16:23:08'),(6,4,8,'2026-10-15 16:23:08'),(7,4,10,'2026-10-15 16:23:08'),(8,4,7,'2026-10-15 16:23:08'),(9,3,4,'2026-10-15 16:23:08'),(10,4,9,'2026-10-15 16:23:08'),(11,4,11,'2026-10-20 15:38:29');
/*!40000 ALTER TABLE `t_role_permission` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `t_user`
--

DROP TABLE IF EXISTS `t_user`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `t_user` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '主键',
  `username` varchar(50) NOT NULL COMMENT '账号',
  `password` varchar(100) NOT NULL COMMENT '加密密码',
  `phone` varchar(20) DEFAULT NULL COMMENT '手机号',
  `avatar` varchar(255) DEFAULT NULL COMMENT '头像url',
  `real_name` varchar(30) DEFAULT NULL COMMENT '真实姓名',
  `status` tinyint DEFAULT '1' COMMENT '0禁用 1正常',
  `is_deleted` tinyint DEFAULT '0' COMMENT '逻辑删除',
  `create_time` datetime DEFAULT CURRENT_TIMESTAMP,
  `update_time` datetime DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_username` (`username`),
  UNIQUE KEY `uk_phone` (`phone`)
) ENGINE=InnoDB AUTO_INCREMENT=6 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='用户表';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `t_user`
--

LOCK TABLES `t_user` WRITE;
/*!40000 ALTER TABLE `t_user` DISABLE KEYS */;
INSERT INTO `t_user` VALUES (1,'testuser01','$2a$10$er5paikipR4VEAF2Bf/M0OUB5LOeg1ySGBqxKNIh5nCA0B1rJWmiG','13800138001','http://example.com/avatar.png','张三',1,0,'2026-10-12 11:50:15','2026-10-15 16:16:58'),(2,'yuhang','$2a$10$fUMUPXL2F9pC3voMAr2RAu4DKgj4o8HCupNTHpnq4jgGtHx.odeFq','17784717416','https://skill-helper.oss-cn-shenzhen.aliyuncs.com/avatar/3d7ace7d3bb14066b1dac5cb285b27aa.jpg',NULL,1,0,'2026-10-15 11:15:36','2026-10-15 11:15:36'),(3,'yrf','$2a$10$X0Tijmwv25w.A0sLOzBOf.tfj7iMHG01.IVZXv5sPCnR2LZw4o/oa','18996809300',NULL,NULL,1,0,'2026-10-20 17:18:20','2026-10-20 17:18:20'),(5,'zds','$2a$10$JNfyzc6dBBfrQsvSRd5p0Ozwsz3SAxR0gArr7HbEW.zO4cuJRkxGq','15478471456','https://skill-helper.oss-cn-shenzhen.aliyuncs.com/avatar/54747bbf1fa246bc9b30abc07e3d4768.jpg',NULL,1,0,'2026-10-21 10:45:57','2026-10-21 10:46:37');
/*!40000 ALTER TABLE `t_user` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `t_user_address`
--

DROP TABLE IF EXISTS `t_user_address`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `t_user_address` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `user_id` bigint NOT NULL,
  `contact_name` varchar(30) DEFAULT NULL,
  `contact_phone` varchar(20) DEFAULT NULL,
  `province` varchar(20) DEFAULT NULL,
  `city` varchar(20) DEFAULT NULL,
  `district` varchar(20) DEFAULT NULL,
  `detail_address` varchar(255) DEFAULT NULL,
  `lng` decimal(10,7) DEFAULT NULL COMMENT '高德 GCJ-02 经度',
  `lat` decimal(10,7) DEFAULT NULL COMMENT '高德 GCJ-02 纬度',
  `geo_status` tinyint NOT NULL DEFAULT '0' COMMENT '坐标解析状态(0待解析1已解析2失败)',
  `is_default` tinyint DEFAULT '0' COMMENT '是否默认 0否1是',
  `is_deleted` tinyint DEFAULT '0',
  `create_time` datetime DEFAULT CURRENT_TIMESTAMP,
  `update_time` datetime DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_user_id` (`user_id`)
) ENGINE=InnoDB AUTO_INCREMENT=6 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='用户联系地址';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `t_user_address`
--

LOCK TABLES `t_user_address` WRITE;
/*!40000 ALTER TABLE `t_user_address` DISABLE KEYS */;
INSERT INTO `t_user_address` VALUES (3,5,'余航','17784717416','湖南省','长沙市','芙蓉区','亚信科技',NULL,NULL,0,1,0,'2026-10-21 11:35:16','2026-10-21 11:35:55'),(4,5,'余航','17784717416','湖南省','长沙市','芙蓉区','证券大厦',NULL,NULL,0,0,0,'2026-10-21 11:35:47','2026-10-21 11:35:55'),(5,3,'FanYi','17784717416','重庆市','重庆市','南川区','daad',NULL,NULL,0,1,0,'2026-10-21 11:51:06','2026-10-21 11:51:06');
/*!40000 ALTER TABLE `t_user_address` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `t_user_role`
--

DROP TABLE IF EXISTS `t_user_role`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `t_user_role` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `user_id` bigint NOT NULL,
  `role_id` bigint NOT NULL,
  `is_deleted` tinyint DEFAULT '0',
  `create_time` datetime DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_user_id` (`user_id`),
  KEY `idx_role_id` (`role_id`)
) ENGINE=InnoDB AUTO_INCREMENT=7 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='用户角色关联';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `t_user_role`
--

LOCK TABLES `t_user_role` WRITE;
/*!40000 ALTER TABLE `t_user_role` DISABLE KEYS */;
INSERT INTO `t_user_role` VALUES (1,2,4,0,'2026-10-15 16:23:08'),(2,3,3,0,'2026-10-15 16:23:08'),(5,1,3,0,'2026-10-21 10:26:27'),(6,5,2,0,'2026-10-21 10:45:57');
/*!40000 ALTER TABLE `t_user_role` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Dumping routines for database 'user_db'
--
/*!40103 SET TIME_ZONE=@OLD_TIME_ZONE */;

/*!40101 SET SQL_MODE=@OLD_SQL_MODE */;
/*!40014 SET FOREIGN_KEY_CHECKS=@OLD_FOREIGN_KEY_CHECKS */;
/*!40014 SET UNIQUE_CHECKS=@OLD_UNIQUE_CHECKS */;
/*!40101 SET CHARACTER_SET_CLIENT=@OLD_CHARACTER_SET_CLIENT */;
/*!40101 SET CHARACTER_SET_RESULTS=@OLD_CHARACTER_SET_RESULTS */;
/*!40101 SET COLLATION_CONNECTION=@OLD_COLLATION_CONNECTION */;
/*!40111 SET SQL_NOTES=@OLD_SQL_NOTES */;

-- Dump completed on 2026-11-01 21:51:30
