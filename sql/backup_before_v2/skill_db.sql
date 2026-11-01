-- MySQL dump 10.13  Distrib 8.0.45, for Win64 (x86_64)
--
-- Host: localhost    Database: skill_db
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
-- Current Database: `skill_db`
--

CREATE DATABASE /*!32312 IF NOT EXISTS*/ `skill_db` /*!40100 DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci */ /*!80016 DEFAULT ENCRYPTION='N' */;

USE `skill_db`;

--
-- Table structure for table `t_skill_category`
--

DROP TABLE IF EXISTS `t_skill_category`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `t_skill_category` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `category_name` varchar(100) NOT NULL COMMENT '类目名称',
  `parent_id` bigint DEFAULT '0' COMMENT '父类目id',
  `sort` int DEFAULT '0' COMMENT '排序',
  `status` tinyint DEFAULT '1' COMMENT '0禁用1启用',
  `is_deleted` tinyint DEFAULT '0',
  `create_time` datetime DEFAULT CURRENT_TIMESTAMP,
  `update_time` datetime DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_parent` (`parent_id`)
) ENGINE=InnoDB AUTO_INCREMENT=10 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='技能类目';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `t_skill_category`
--

LOCK TABLES `t_skill_category` WRITE;
/*!40000 ALTER TABLE `t_skill_category` DISABLE KEYS */;
INSERT INTO `t_skill_category` VALUES (6,'课业辅导类',0,1,1,0,'2026-10-20 15:03:49','2026-10-20 15:12:03'),(7,'代码辅导',1,2,1,0,'2026-10-20 15:10:04','2026-10-20 15:10:04');
/*!40000 ALTER TABLE `t_skill_category` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `t_skill_comment`
--

DROP TABLE IF EXISTS `t_skill_comment`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `t_skill_comment` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `skill_id` bigint NOT NULL COMMENT '技能id',
  `order_id` bigint NOT NULL COMMENT '关联订单id',
  `from_user_id` bigint NOT NULL COMMENT '评价人',
  `score` tinyint NOT NULL COMMENT '评分1‑5',
  `comment_content` text COMMENT '评价内容',
  `is_deleted` tinyint DEFAULT '0',
  `create_time` datetime DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_skill_id` (`skill_id`),
  KEY `idx_order_id` (`order_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='技能评价表';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `t_skill_comment`
--

LOCK TABLES `t_skill_comment` WRITE;
/*!40000 ALTER TABLE `t_skill_comment` DISABLE KEYS */;
/*!40000 ALTER TABLE `t_skill_comment` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `t_skill_info`
--

DROP TABLE IF EXISTS `t_skill_info`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `t_skill_info` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `user_id` bigint NOT NULL COMMENT '服务商用户id',
  `category_id` bigint NOT NULL COMMENT '类目id',
  `skill_title` varchar(200) NOT NULL COMMENT '技能标题',
  `skill_desc` text COMMENT '技能详情描述',
  `price` decimal(10,2) NOT NULL COMMENT '单价',
  `cover_img` varchar(255) DEFAULT NULL COMMENT '封面图',
  `status` tinyint DEFAULT '0' COMMENT '0待审核 1上架 2下架',
  `is_deleted` tinyint DEFAULT '0',
  `create_time` datetime DEFAULT CURRENT_TIMESTAMP,
  `update_time` datetime DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_user_id` (`user_id`),
  KEY `idx_category` (`category_id`),
  KEY `idx_status` (`status`)
) ENGINE=InnoDB AUTO_INCREMENT=7 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='技能信息表';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `t_skill_info`
--

LOCK TABLES `t_skill_info` WRITE;
/*!40000 ALTER TABLE `t_skill_info` DISABLE KEYS */;
INSERT INTO `t_skill_info` VALUES (2,3,6,'Java后端项目开发','微服务、网关、OSS集成开发',41.00,'https://skill-helper.oss-cn-shenzhen.aliyuncs.com/skill/cover/1e095c890b6842d195a48a9f37d114a1.jpg',1,0,'2026-10-20 17:48:20','2026-10-21 15:52:05');
/*!40000 ALTER TABLE `t_skill_info` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Dumping routines for database 'skill_db'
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
