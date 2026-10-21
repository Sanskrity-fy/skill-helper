package com.skillhelper.service.service;

import com.skillhelper.service.dto.TSkillInfoAddDto;
import com.skillhelper.service.dto.TSkillInfoUpdateDto;
import com.skillhelper.service.vo.PageVo;
import com.skillhelper.service.vo.TSkillInfoVo;
import org.springframework.web.multipart.MultipartFile;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @create 2026-10-21 10:10
 * @project skill-helper
 * @fileName TSkillInfoService.java
 */
/**
 * 技能发布（卖家端）。
 *
 * 所有方法都做两道校验，缺一不可：
 * 1. 角色：登录用户必须有 provider（卖家）角色；
 * 2. 归属：操作的技能必须属于登录用户本人（新增时 userId 由服务端写入）。
 * 两道校验都在实现类里做，Controller 不承担业务校验。
 */
public interface TSkillInfoService {

    /** 发布技能：userId 取登录身份，status 固定 0 待审核 */
    void addSkill(TSkillInfoAddDto dto);

    /** 修改自己的技能（部分更新） */
    void updateSkill(TSkillInfoUpdateDto dto);

    /** 按 id 查自己的技能 */
    TSkillInfoVo getSkillById(Long id);

    /** 逻辑删除自己的技能（同时删除 OSS 封面图） */
    void deleteSkill(Long id);

    /** 逻辑恢复自己的技能 */
    void recoverSkill(Long id);

    /**
     * 分页查询自己的技能列表。
     *
     * @param pageNum    页码，null 或 &lt;1 按 1 处理
     * @param pageSize   每页条数，null 或 &lt;1 按 10 处理
     * @param categoryId 可选：按类目过滤
     * @param status     可选：按状态过滤（0 待审核 1 上架 2 下架）
     * @param keyword    可选：标题模糊匹配
     */
    PageVo<TSkillInfoVo> getSkillPage(Long pageNum, Long pageSize,
                                      Long categoryId, Integer status, String keyword);

    /** 上传技能封面到 OSS，返回可访问 url（目录 skill/cover） */
    String uploadCover(MultipartFile file);
}
