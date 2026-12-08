package com.skillhelper.user.bootstrap;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.skillhelper.user.entity.TUser;
import com.skillhelper.user.mapper.TUserMapper;
import com.skillhelper.user.utils.NicknameGenerator;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName NicknameBackfillRunner.java
 */

/**
 * 为「昵称为空」的历史用户补齐默认昵称（一次性数据修复，启动时执行）。
 *
 * 为什么需要它：
 *   「注册自动分配昵称」只对之后注册的人生效。而在加这个功能之前注册的账号
 *   昵称全是 NULL —— 这些人在站内咨询里会显示成自己的 username
 *   （很多人用的是一串邮箱/数字），聊天框旁边出现「2534604584@qq.com：你好」。
 *   数据修复最合适的位置就是启动时补一次：不需要人工执行 SQL，
 *   也不需要写一份会与 Java 规则脱节的 SQL 脚本（词表只有一份，见 NicknameGenerator）。
 *
 * 幂等性：
 *   只处理 nickname 为 NULL 或空串的行。补齐后再次启动就查不到待处理数据，
 *   直接返回，不会覆盖用户自己改过的昵称 —— 这一点很关键：
 *   如果无脑给所有用户重新生成，等于把用户精心起的名字冲掉。
 *
 * 可关闭：
 *   skillhelper.nickname.backfill-on-startup=false 可禁用（默认 true）。
 *   生产环境如果已经做过一次性修复，关掉它可以省一次全表扫描。
 *
 * 为什么先把现有昵称全灌进内存 Set，而不是每条都查一次库：
 *   逐个 exists 查询是典型的 N+1。用户表规模不大，一次 select 出 (id, nickname)
 *   两列的开销远小于 N 次往返，而且能保证同一批补齐的用户之间也不重名。
 */
@Slf4j
@Component
@ConditionalOnProperty(prefix = "skillhelper.nickname", name = "backfill-on-startup",
        havingValue = "true", matchIfMissing = true)
public class NicknameBackfillRunner implements ApplicationRunner {

    private final TUserMapper userMapper;

    public NicknameBackfillRunner(TUserMapper userMapper) {
        this.userMapper = userMapper;
    }

    @Override
    public void run(ApplicationArguments args) {
        try {
            backfill();
        } catch (Exception e) {
            // 昵称补齐失败不该影响服务启动：它只是一个展示层的补救，不是功能依赖
            log.warn("补齐历史用户昵称失败（不影响启动）: {}", e.getMessage());
        }
    }

    private void backfill() {
        List<TUser> rows = userMapper.selectList(
                new QueryWrapper<TUser>().select("id", "nickname"));

        Set<String> used = new HashSet<>();
        List<TUser> blanks = new ArrayList<>();
        for (TUser row : rows) {
            String nickname = row.getNickname();
            if (nickname == null || nickname.isBlank()) {
                blanks.add(row);
            } else {
                used.add(nickname);
            }
        }
        if (blanks.isEmpty()) {
            return;
        }

        for (TUser row : blanks) {
            String nickname = NicknameGenerator.generate(used::contains);
            // 生成了一个就立刻占用，避免同一批里两个人拿到同样的名字
            used.add(nickname);

            TUser patch = new TUser();
            patch.setId(row.getId());
            patch.setNickname(nickname);
            userMapper.updateById(patch);
            log.info("补齐默认昵称: userId={}, nickname={}", row.getId(), nickname);
        }
        log.info("历史用户昵称补齐完成：共处理 {} 个账号", blanks.size());
    }
}
