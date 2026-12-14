package com.skillhelper.user.mapper;

import com.skillhelper.user.entity.TRole;
import com.skillhelper.user.vo.TRoleVo;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @create 2026-10-08 14:51
 * @project skill-helper
 * @fileName RoleMapper.java
 */
@Mapper
public interface TRoleMapper {
    int insert(TRole role);
    int update(TRole role);
    TRole selectById(@Param("id") Long id);
    int logicDelete(@Param("id") Long id);
    int logicRecover(@Param("id") Long id);
    List<TRoleVo> selectRolePage(@Param("pageNum") Long pageNum,
                                 @Param("pageSize") Long pageSize);
    Long selectRoleTotal();

    /** 查用户拥有的角色码（t_user_role -> t_role），供登录返回与鉴权使用 */
    List<String> selectRoleCodesByUserId(@Param("userId") Long userId);

    /**
     * 按角色码批量查角色（注册页角色卡片用）。
     * 走角色码白名单而不是「查全表再由前端过滤」：管理员角色绝不能出现在公开接口的返回里。
     */
    List<TRoleVo> selectByRoleCodes(@Param("roleCodes") List<String> roleCodes);

    /** 按角色码查单个角色（自助注册时取默认的 customer 角色） */
    TRole selectByRoleCode(@Param("roleCode") String roleCode);
}
