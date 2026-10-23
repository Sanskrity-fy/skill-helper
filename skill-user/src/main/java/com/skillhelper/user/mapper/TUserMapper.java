package com.skillhelper.user.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.skillhelper.user.entity.TUser;
import com.skillhelper.user.vo.TUserAdminVo;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @create 2026-10-12 09:34
 * @project skill-helper
 * @fileName TuserMapper.java
 */

@Mapper
public interface TUserMapper extends BaseMapper<TUser> {

    /**
     * 管理端用户分页：用户资料 + 角色码（GROUP_CONCAT 一次带出，避免 N+1）。
     *
     * @param phone    手机号模糊，可空
     * @param roleId   只看绑定了某个角色的用户，可空
     * @param offset   (pageNum - 1) * pageSize
     * @param pageSize 每页条数
     */
    List<TUserAdminVo> selectUserPage(@Param("phone") String phone,
                                      @Param("roleId") Long roleId,
                                      @Param("offset") Long offset,
                                      @Param("pageSize") Long pageSize);

    /** 分页总数：过滤条件必须与 selectUserPage 完全一致 */
    Long selectUserTotal(@Param("phone") String phone,
                         @Param("roleId") Long roleId);
}
