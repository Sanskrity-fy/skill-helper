package com.skillhelper.service.mapper;

import com.skillhelper.service.entity.TSkillAuditLog;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName TSkillAuditLogMapper.java
 */
/**
 * 技能审核流水 Mapper。
 *
 * 只增不改不删 —— 流水表的语义就是「事实一旦发生就不再变」。
 * 需求「审核过程可追溯」靠的就是这一点：
 * 技能被驳回后改好重提、再次通过，中间那次驳回仍然能查到。
 */
@Mapper
public interface TSkillAuditLogMapper {

    /** 记一条流水。任何状态变更都必须调它，否则追溯链就断了 */
    int insert(TSkillAuditLog log);

    /** 某个技能的完整生命周期（时间正序，直接渲成时间轴） */
    List<TSkillAuditLog> selectBySkillId(@Param("skillId") Long skillId);

    /** 管理端审核记录查询：按动作 + 时间范围（需求③「可按状态查询…审核记录」） */
    List<TSkillAuditLog> selectPage(@Param("action") String action,
                                    @Param("operatorId") Long operatorId,
                                    @Param("offset") Long offset,
                                    @Param("pageSize") Long pageSize);

    Long selectTotal(@Param("action") String action,
                     @Param("operatorId") Long operatorId);
}
