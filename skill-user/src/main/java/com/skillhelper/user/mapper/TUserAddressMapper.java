package com.skillhelper.user.mapper;

import com.skillhelper.user.entity.TUserAddress;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName TUserAddressMapper.java
 */
/**
 * 收货地址 Mapper。
 *
 * 一律显式写 XML 而不是直接用 MyBatis-Plus 的 BaseMapper：
 * 1. 每条读写 SQL 都要带 user_id 条件（越权防线在 SQL 层，不只靠 Service 判断）；
 * 2. t_user_address 没有 @TableLogic，逻辑删除不会自动生效，必须手写 is_deleted = 0；
 * 3. 「默认地址唯一」需要 clearDefault 这种批量语句，用 Wrapper 拼反而更难读。
 */
@Mapper
public interface TUserAddressMapper {

    int insert(TUserAddress address);

    /** 部分更新：只覆盖非 null 字段，WHERE 带 id + user_id + is_deleted */
    int update(TUserAddress address);

    /** 逻辑删除：同样带 user_id，避免删到别人的地址 */
    int logicDelete(@Param("id") Long id, @Param("userId") Long userId);

    TUserAddress selectByIdAndUserId(@Param("id") Long id, @Param("userId") Long userId);

    /** 某用户的地址列表：默认地址排最前，其余按更新时间倒序 */
    List<TUserAddress> selectByUserId(@Param("userId") Long userId);

    /**
     * 批量查多个用户的地址（内部接口给技能市场展示发货地址用）。
     * 排序保证「每个用户的第一条就是默认地址」，Service 按 userId 分组取首条即可，
     * 避免每个卖家再查一次库（N+1）。
     */
    List<TUserAddress> selectByUserIds(@Param("userIds") List<Long> userIds);

    /**
     * 某用户最新的一条有效地址（删除默认地址后用它补位）。
     *
     * @param excludeId 需要排除的地址 id（可空）。补位时要把「刚刚被取消默认的那一条」排除掉，
     *                  否则按 update_time 排序会把它自己又选回来，用户看到的操作等于没生效。
     */
    TUserAddress selectLatestByUserId(@Param("userId") Long userId,
                                      @Param("excludeId") Long excludeId);

    Long countByUserId(@Param("userId") Long userId);

    /** 该用户还有几条默认地址（正常只可能是 0 或 1） */
    Long countDefault(@Param("userId") Long userId);

    /** 把该用户其它地址的默认标记全部清掉（设默认前先调） */
    int clearDefault(@Param("userId") Long userId);

    /** 把指定地址设为默认 */
    int setDefaultById(@Param("id") Long id, @Param("userId") Long userId);

    /**
     * 清除坐标（lng/lat 置 NULL、geo_status 归 0）。
     *
     * 为什么需要单独一条语句：update 用的是 `<if test="lng != null">`，
     * 「不传 = 不改」；而「清除」要写的正是 NULL，用同一个 update 表达不出来。
     * 用户在编辑页点「清除坐标」时走这条。
     */
    int clearGeo(@Param("id") Long id, @Param("userId") Long userId);
}
