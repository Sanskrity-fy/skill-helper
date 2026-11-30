package com.skillhelper.rag.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.skillhelper.rag.config.RagAiProperties;
import com.skillhelper.rag.dto.RolePromptUpdateDto;
import com.skillhelper.rag.entity.TAiRolePrompt;
import com.skillhelper.rag.mapper.TAiRolePromptMapper;
import com.skillhelper.rag.service.RolePromptService;
import com.skillhelper.rag.service.model.ResolvedPrompt;
import com.skillhelper.rag.vo.RolePromptVo;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName RolePromptServiceImpl.java
 */

@Slf4j
@Service
public class RolePromptServiceImpl implements RolePromptService {

    /** 推荐问题在数据库里的分隔符；选 | 是因为它不会出现在中文问题里 */
    private static final String QUICK_SEPARATOR = "|";

    private final TAiRolePromptMapper promptMapper;
    private final RagAiProperties properties;

    public RolePromptServiceImpl(TAiRolePromptMapper promptMapper, RagAiProperties properties) {
        this.promptMapper = promptMapper;
        this.properties = properties;
    }

    @Override
    public ResolvedPrompt resolve(String roleCode) {
        TAiRolePrompt row = findByRoleCode(roleCode);

        if (row == null || row.getSystemPrompt() == null || row.getSystemPrompt().isBlank()) {
            // 兜底：提示词表被清空 / 该角色还没初始化时，至少给一套能用的
            log.warn("角色提示词缺失，使用兜底提示词: roleCode={}", roleCode);
            return fallback(roleCode);
        }

        RagAiProperties.Rag rag = properties.getRag();
        return new ResolvedPrompt(
                row.getRoleCode(),
                row.getRoleName(),
                row.getSystemPrompt(),
                row.getWelcomeMsg() == null ? "" : row.getWelcomeMsg(),
                splitQuick(row.getQuickQuestions()),
                // 三处参数同理：库里为 NULL 表示「跟随全局默认」
                row.getTemperature() == null ? properties.getChat().getTemperature() : row.getTemperature().doubleValue(),
                row.getMaxTokens() == null ? properties.getChat().getMaxTokens() : row.getMaxTokens(),
                row.getRetrieveTopK() == null ? rag.getTopK() : row.getRetrieveTopK(),
                row.getMinScore() == null ? rag.getMinScore() : row.getMinScore().doubleValue()
        );
    }

    @Override
    public List<RolePromptVo> list() {
        List<TAiRolePrompt> rows = promptMapper.selectList(
                new QueryWrapper<TAiRolePrompt>().eq("is_deleted", 0).orderByAsc("id"));
        List<RolePromptVo> result = new ArrayList<>(rows.size());
        for (TAiRolePrompt row : rows) {
            result.add(toVo(row));
        }
        return result;
    }

    @Override
    public RolePromptVo update(RolePromptUpdateDto dto) {
        TAiRolePrompt row = findByRoleCode(dto.getRoleCode());
        boolean insert = row == null;
        if (insert) {
            row = new TAiRolePrompt();
            row.setRoleCode(dto.getRoleCode().trim().toLowerCase());
            row.setRoleName(dto.getRoleCode().trim().toLowerCase());
            row.setPromptSource("管理端维护");
            row.setIsDeleted(0);
            row.setStatus(1);
        }

        row.setSystemPrompt(dto.getSystemPrompt());
        if (dto.getWelcomeMsg() != null) {
            row.setWelcomeMsg(dto.getWelcomeMsg());
        }
        if (dto.getQuickQuestions() != null) {
            // 顺手过滤空串：前端多输入一个空行不该在数据库里留一个 "|"
            row.setQuickQuestions(String.join(QUICK_SEPARATOR, dto.getQuickQuestions().stream()
                    .map(q -> q == null ? "" : q.trim())
                    .filter(q -> !q.isEmpty())
                    .toList()));
        }
        row.setTemperature(dto.getTemperature());
        row.setMaxTokens(dto.getMaxTokens());
        row.setRetrieveTopK(dto.getRetrieveTopK());
        row.setMinScore(dto.getMinScore());
        if (dto.getStatus() != null) {
            row.setStatus(dto.getStatus());
        }

        if (insert) {
            promptMapper.insert(row);
        } else {
            promptMapper.updateById(row);
        }
        log.info("角色提示词已更新: roleCode={}, 长度={}", row.getRoleCode(),
                row.getSystemPrompt() == null ? 0 : row.getSystemPrompt().length());
        return toVo(row);
    }

    // ------------------------------------------------------------------
    // 内部
    // ------------------------------------------------------------------

    private TAiRolePrompt findByRoleCode(String roleCode) {
        if (roleCode == null || roleCode.isBlank()) {
            return null;
        }
        return promptMapper.selectOne(new QueryWrapper<TAiRolePrompt>()
                .eq("role_code", roleCode.trim().toLowerCase())
                .eq("is_deleted", 0)
                .last("limit 1"));
    }

    private ResolvedPrompt fallback(String roleCode) {
        RagAiProperties.Rag rag = properties.getRag();
        String name = switch (roleCode == null ? "" : roleCode) {
            case "provider" -> "服务商";
            case "admin" -> "管理员";
            default -> "客户";
        };
        String prompt = "你是「个人技能接单交易平台」的智能助手。只依据提供的知识库片段回答，"
                + "片段里没有的内容要明确说明不知道，不要编造接口路径、金额或时限。用中文回答。";
        return new ResolvedPrompt(roleCode, name, prompt, "你好，有什么可以帮你？",
                List.of(), properties.getChat().getTemperature(),
                properties.getChat().getMaxTokens(), rag.getTopK(), rag.getMinScore());
    }

    private static List<String> splitQuick(String value) {
        if (value == null || value.isBlank()) {
            return List.of();
        }
        return Arrays.stream(value.split("\\" + QUICK_SEPARATOR))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .toList();
    }

    private static RolePromptVo toVo(TAiRolePrompt row) {
        RolePromptVo vo = new RolePromptVo();
        vo.setId(row.getId());
        vo.setRoleCode(row.getRoleCode());
        vo.setRoleName(row.getRoleName());
        vo.setSystemPrompt(row.getSystemPrompt());
        vo.setWelcomeMsg(row.getWelcomeMsg());
        vo.setQuickQuestions(splitQuick(row.getQuickQuestions()));
        vo.setTemperature(row.getTemperature());
        vo.setMaxTokens(row.getMaxTokens());
        vo.setRetrieveTopK(row.getRetrieveTopK());
        vo.setMinScore(row.getMinScore());
        vo.setStatus(row.getStatus());
        vo.setUpdateTime(row.getUpdateTime());
        return vo;
    }

    @Override
    public boolean needsSeed(String roleCode) {
        TAiRolePrompt row = findByRoleCode(roleCode);
        return row != null && (row.getSystemPrompt() == null || row.getSystemPrompt().isBlank());
    }

    @Override
    public void seedSystemPrompt(String roleCode, String systemPrompt) {
        TAiRolePrompt row = findByRoleCode(roleCode);
        if (row == null) {
            return;
        }
        row.setSystemPrompt(systemPrompt);
        promptMapper.updateById(row);
        log.info("已从种子文件初始化角色提示词: roleCode={}, 长度={}", roleCode, systemPrompt.length());
    }
}
