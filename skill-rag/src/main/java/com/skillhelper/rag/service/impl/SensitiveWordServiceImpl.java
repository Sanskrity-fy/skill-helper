package com.skillhelper.rag.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.skillhelper.common.exception.BizException;
import com.skillhelper.common.result.ResultCode;
import com.skillhelper.rag.dto.SensitiveWordSaveDto;
import com.skillhelper.rag.entity.TAiSensitiveWord;
import com.skillhelper.rag.mapper.TAiSensitiveWordMapper;
import com.skillhelper.rag.service.SensitiveWordService;
import com.skillhelper.rag.service.model.ViolationCheck;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName SensitiveWordServiceImpl.java
 */

/**
 * 违规词检测。
 *
 * 实现选型：内存全量缓存 + 子串匹配，不做 AC 自动机 / 前缀树。
 *   理由：词表规模在几百条量级，一条提问的字符数在几百量级，
 *   双重循环最多几十万次字符比较，实测不到 1 毫秒，上自动机属于纯粹的性能自嗨，
 *   而自动机的构建/重载逻辑反而成了新的出错面。规模涨到万级再换。
 *
 * 匹配规则：
 *   - 英文统一转小写比较（库里本来就存小写），避免 "WeChat" 漏过 "wechat"；
 *   - 中文直接子串包含，不做分词——分词切错了会漏判（"代考"被切成"代"+"考"）；
 *   - 命中即记录，但只有 action=1 的词才拦截整条提问。
 */
@Slf4j
@Service
public class SensitiveWordServiceImpl implements SensitiveWordService {

    /** 兜底拦截提示语，按分类给不同说法，比一句通用的「含违规内容」有信息量 */
    private static final String DEFAULT_TIP = "你的问题包含平台不允许的内容，我无法回答。如有其他问题，欢迎换个说法再问。";

    private final TAiSensitiveWordMapper wordMapper;

    /** 词表缓存，整体替换保证读线程不会读到半个集合 */
    private volatile List<CachedWord> cache;

    private final Object reloadLock = new Object();

    public SensitiveWordServiceImpl(TAiSensitiveWordMapper wordMapper) {
        this.wordMapper = wordMapper;
    }

    @Override
    public ViolationCheck check(String text) {
        if (text == null || text.isBlank()) {
            return ViolationCheck.pass();
        }
        List<CachedWord> words = words();
        if (words.isEmpty()) {
            return ViolationCheck.pass();
        }

        String normalized = text.toLowerCase(Locale.ROOT);
        List<String> hits = new ArrayList<>();
        List<String> blockedWords = new ArrayList<>();
        String blockedCategory = null;
        String blockedTip = null;

        for (CachedWord word : words) {
            if (!normalized.contains(word.word())) {
                continue;
            }
            if (!hits.contains(word.word())) {
                hits.add(word.word());
            }
            if (word.action() == 1) {
                blockedWords.add(word.word());
                if (blockedCategory == null) {
                    blockedCategory = word.category();
                    blockedTip = word.hitTip();
                }
            }
        }

        if (hits.isEmpty()) {
            return ViolationCheck.pass();
        }

        boolean blocked = !blockedWords.isEmpty();
        String reply = blocked
                ? (blockedTip == null || blockedTip.isBlank() ? DEFAULT_TIP : blockedTip)
                : null;
        if (hits.size() > 0) {
            log.info("违规词命中: hits={}, blocked={}", hits, blocked);
        }
        return new ViolationCheck(blocked, hits, blockedWords, blockedCategory, reply);
    }

    @Override
    public List<TAiSensitiveWord> list() {
        return wordMapper.selectList(new QueryWrapper<TAiSensitiveWord>()
                .eq("is_deleted", 0)
                .orderByAsc("category")
                .orderByAsc("id"));
    }

    @Override
    public TAiSensitiveWord save(SensitiveWordSaveDto dto) {
        String wordText = dto.getWordText() == null ? "" : dto.getWordText().trim().toLowerCase(Locale.ROOT);
        if (wordText.isEmpty()) {
            throw new BizException(ResultCode.PARAM_ERROR.getCode(), "违规词不能为空");
        }
        if (dto.getAction() == null || (dto.getAction() != 1 && dto.getAction() != 2)) {
            throw new BizException(ResultCode.PARAM_ERROR.getCode(), "处置动作只能是 1(拦截) 或 2(仅记录)");
        }

        // 查重：唯一键 uk_word 是物理唯一，但先查一次能给出比「数据库唯一键冲突」更清楚的提示
        TAiSensitiveWord exists = wordMapper.selectOne(new QueryWrapper<TAiSensitiveWord>()
                .eq("word_text", wordText)
                .eq("is_deleted", 0)
                .last("limit 1"));
        if (exists != null && (dto.getId() == null || !exists.getId().equals(dto.getId()))) {
            throw new BizException(ResultCode.DUPLICATE_KEY.getCode(), "违规词「" + wordText + "」已存在");
        }

        TAiSensitiveWord row = dto.getId() == null ? new TAiSensitiveWord()
                : wordMapper.selectById(dto.getId());
        if (row == null) {
            throw new BizException(ResultCode.NOT_FOUND.getCode(), "违规词不存在");
        }
        row.setWordText(wordText);
        row.setCategory(dto.getCategory());
        row.setAction(dto.getAction());
        row.setHitTip(dto.getHitTip() == null ? "" : dto.getHitTip().trim());
        row.setStatus(dto.getStatus() == null ? 1 : dto.getStatus());
        if (row.getId() == null) {
            row.setIsDeleted(0);
            wordMapper.insert(row);
        } else {
            wordMapper.updateById(row);
        }

        invalidate();
        return row;
    }

    @Override
    public void remove(Long id) {
        if (id == null) {
            return;
        }
        TAiSensitiveWord row = new TAiSensitiveWord();
        row.setId(id);
        row.setIsDeleted(1);
        wordMapper.updateById(row);
        invalidate();
    }

    @Override
    public int enabledCount() {
        return words().size();
    }

    /** 词表变更后调用，下一次检测重新装载 */
    public void invalidate() {
        cache = null;
    }

    // ------------------------------------------------------------------
    // 内部
    // ------------------------------------------------------------------

    private List<CachedWord> words() {
        List<CachedWord> current = cache;
        if (current != null) {
            return current;
        }
        synchronized (reloadLock) {
            if (cache != null) {
                return cache;
            }
            List<TAiSensitiveWord> rows = wordMapper.selectList(new QueryWrapper<TAiSensitiveWord>()
                    .eq("is_deleted", 0)
                    .eq("status", 1)
                    .select("word_text", "category", "action", "hit_tip"));
            List<CachedWord> loaded = new ArrayList<>(rows.size());
            for (TAiSensitiveWord row : rows) {
                String word = row.getWordText();
                if (word == null || word.isBlank()) {
                    continue;
                }
                loaded.add(new CachedWord(word.toLowerCase(Locale.ROOT),
                        row.getCategory() == null ? "其他" : row.getCategory(),
                        row.getAction() == null ? 2 : row.getAction(),
                        row.getHitTip()));
            }
            cache = loaded;
            log.info("违规词表装载完成：{} 条", loaded.size());
            return loaded;
        }
    }

    /**
     * 内存里的一个词条。
     *
     * @param word     已转小写的词
     * @param category 分类
     * @param action   1 拦截 / 2 仅记录
     * @param hitTip   拦截提示语
     */
    private record CachedWord(String word, String category, int action, String hitTip) {
    }
}
