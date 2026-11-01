package com.skillhelper.service.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName TSkillFavorite.java
 */
/**
 * 技能收藏。
 *
 * 【为什么这张表没有 is_deleted】
 * 收藏没有历史价值（不像评价要「保留原始记录」），而且逻辑删除会和唯一键打架：
 * 如果唯一键是 (user_id, skill_id, is_deleted)，那么
 *   收藏(0) → 取消(1) → 再收藏(0) → 再取消(想改成 1)
 * 第二次取消时，库里已经有一条 (u, s, 1) 了，UPDATE 直接撞唯一键。
 *
 * 所以这张表就是「有记录 = 已收藏，DELETE = 取消收藏」。
 * 配合 INSERT IGNORE + DELETE 的影响行数维护计数，天然幂等，前端疯狂点也不会把计数刷乱。
 */
@Data
@TableName("t_skill_favorite")
public class TSkillFavorite {
    /*主键id*/
    @TableId(type = IdType.AUTO)
    private Long id;

    /*收藏人*/
    private Long userId;

    /*被收藏技能*/
    private Long skillId;

    /*收藏时间（"我的收藏"按它倒序）*/
    private LocalDateTime createTime;
}
