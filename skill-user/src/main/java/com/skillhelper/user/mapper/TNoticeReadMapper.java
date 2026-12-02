package com.skillhelper.user.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.skillhelper.user.entity.TNoticeRead;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName TNoticeReadMapper.java
 */

/** 公告已读记录访问。 */
public interface TNoticeReadMapper extends BaseMapper<TNoticeRead> {

    /**
     * 批量写入已读记录，靠唯一键 (notice_id, user_id) 去重。
     *
     * 用 INSERT IGNORE 而不是「先查再插」：
     *   用户在弹窗里连点两下关闭、或者同时开了两个标签页，
     *   都会并发提交同一批 id。「先查再插」在并发下必然撞唯一键报错，
     *   而这里的目标只是「确保有记录」，重复插入本来就该被静默忽略。
     */
    int insertIgnoreBatch(@Param("userId") Long userId,
                          @Param("noticeIds") List<Long> noticeIds);
}
