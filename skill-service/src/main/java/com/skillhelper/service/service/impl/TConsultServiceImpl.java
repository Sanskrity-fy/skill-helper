package com.skillhelper.service.service.impl;

import com.skillhelper.common.auth.UserContext;
import com.skillhelper.common.exception.BizException;
import com.skillhelper.common.profile.UserBriefVo;
import com.skillhelper.common.result.Result;
import com.skillhelper.common.result.ResultCode;
import com.skillhelper.service.client.UserBriefClient;
import com.skillhelper.service.consult.ConsultMessageCreatedEvent;
import com.skillhelper.service.consult.ContactRiskChecker;
import com.skillhelper.service.dto.TConsultOpenDto;
import com.skillhelper.service.dto.TConsultSendDto;
import com.skillhelper.service.entity.TConsultMessage;
import com.skillhelper.service.entity.TConsultSession;
import com.skillhelper.service.entity.TSkillInfo;
import com.skillhelper.service.mapper.TConsultMessageMapper;
import com.skillhelper.service.mapper.TConsultSessionMapper;
import com.skillhelper.service.mapper.TSkillInfoMapper;
import com.skillhelper.service.service.TConsultService;
import com.skillhelper.service.vo.PageVo;
import com.skillhelper.service.vo.TConsultMessageVo;
import com.skillhelper.service.vo.TConsultSessionVo;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName TConsultServiceImpl.java
 */
@Slf4j
@Service
public class TConsultServiceImpl implements TConsultService {

    private static final Long DEFAULT_PAGE_NUM = 1L;
    private static final Long DEFAULT_PAGE_SIZE = 20L;
    private static final long MAX_PAGE_SIZE = 50L;

    private static final int CONTENT_TYPE_TEXT = 1;

    /** 会话里的角色码，前端据此决定已读回执发给谁 */
    private static final String ROLE_BUYER = "BUYER";
    private static final String ROLE_SELLER = "SELLER";

    @Resource
    private TConsultSessionMapper sessionMapper;
    @Resource
    private TConsultMessageMapper messageMapper;
    @Resource
    private TSkillInfoMapper skillInfoMapper;
    @Resource
    private UserBriefClient userBriefClient;
    /**
     * 用 ApplicationEventPublisher 而不是直接注入 ConsultPusher：
     * 推送要发生在事务提交之后，靠 @TransactionalEventListener 实现。
     * 直接注入 Pusher 调用会让「推送」和「落库」在同一个事务里，
     * 对方可能先收到推送、再查到数据（查不到）。
     */
    @Resource
    private ApplicationEventPublisher eventPublisher;

    // ------------------------------------------------------------------
    // 打开会话
    // ------------------------------------------------------------------

    @Override
    @Transactional(rollbackFor = Exception.class)
    public TConsultSessionVo open(TConsultOpenDto dto) {
        Long me = currentUserId();
        Long sellerId = dto.getSellerUserId();

        if (me.equals(sellerId)) {
            // 自己咨询自己没有业务含义，还会把双方未读数搞乱
            throw new BizException(ResultCode.PARAM_ERROR.getCode(), "不能与自己发起咨询");
        }

        // 复用已存在的会话：uk_session 保证一对用户只有一个
        TConsultSession session = sessionMapper.selectByBuyerAndSeller(me, sellerId);
        if (session == null) {
            // 校验服务商存在（不校验"是否卖家角色"：角色数据可能有历史遗留，
            // 能对上技能就行。真正的角色校验在发布技能那一侧）
            TConsultSession row = new TConsultSession();
            row.setBuyerUserId(me);
            row.setSellerUserId(sellerId);
            row.setSkillId(dto.getSkillId() == null ? 0L : dto.getSkillId());
            sessionMapper.insertIgnore(row);
            // insertIgnore 在并发下可能影响 0 行（另一个请求刚插进去），
            // 所以不能直接用 row.getId()，必须按唯一键再查一次
            session = sessionMapper.selectByBuyerAndSeller(me, sellerId);
            if (session == null) {
                throw new BizException(ResultCode.FAIL.getCode(), "创建咨询会话失败，请重试");
            }
        }

        // 首条消息（可选）：允许「打开会话 + 发第一句」一次完成
        if (dto.getFirstMessage() != null && !dto.getFirstMessage().isBlank()) {
            TConsultSendDto sendDto = new TConsultSendDto();
            sendDto.setSessionId(session.getId());
            sendDto.setContent(dto.getFirstMessage());
            sendDto.setContentType(CONTENT_TYPE_TEXT);
            sendDto.setSkillId(dto.getSkillId());
            send(sendDto);
            // send 会更新未读数与摘要，重新读一次保证返回的数据是最新的
            session = sessionMapper.selectById(session.getId());
        }

        TConsultSessionVo vo = toSessionVo(session, me, loadBriefs(List.of(sellerId)));
        // 会话上的 skillId 是「首次咨询来源技能」，前端要在会话顶部显示一张技能卡片。
        // 列表接口已经带了 skillTitle，这里也要带 ——
        // 否则「刚打开会话」和「刷新后从列表进入」两处显示不一致。
        if (vo.getSkillId() != null && vo.getSkillId() > 0) {
            vo.setSkillTitle(loadSkillTitles(List.of(vo.getSkillId())).get(vo.getSkillId()));
        }
        return vo;
    }

    // ------------------------------------------------------------------
    // 发送消息
    // ------------------------------------------------------------------

    @Override
    @Transactional(rollbackFor = Exception.class)
    public TConsultMessageVo send(TConsultSendDto dto) {
        Long me = currentUserId();

        TConsultSession session = requireSession(dto.getSessionId());
        // 必须是会话双方之一，否则任何人都能往别人的会话里塞消息
        Long peerId = resolveAndCheckParticipant(session, me, "无权在该会话中发送消息");

        if (session.getStatus() != null && session.getStatus() == 2) {
            throw new BizException(ResultCode.PARAM_ERROR.getCode(), "该咨询会话已关闭，无法继续发送");
        }

        // 内容风控：在落库【之前】脱敏，保证库里存的就已经是掩码后的文本
        ContactRiskChecker.Result risk = ContactRiskChecker.check(dto.getContent());
        String content = risk.sanitized();

        TConsultMessage message = new TConsultMessage();
        message.setSessionId(session.getId());
        message.setFromUserId(me);
        message.setToUserId(peerId);
        message.setContentType(dto.getContentType() == null ? CONTENT_TYPE_TEXT : dto.getContentType());
        message.setContent(content);
        message.setSkillId(dto.getSkillId());
        message.setRiskFlag(risk.hit() ? 1 : 0);
        message.setClientMsgId(normalizeClientMsgId(dto.getClientMsgId()));

        int inserted;
        try {
            inserted = messageMapper.insert(message);
        } catch (org.springframework.dao.DuplicateKeyException e) {
            // 前端重发（网络超时后点了重试）：clientMsgId 幂等键挡住了重复落库。
            // 把原消息返回，用户不会看到两条一样的消息。
            TConsultMessage exist = messageMapper.selectByClientMsgId(session.getId(), message.getClientMsgId());
            if (exist != null) {
                log.debug("重复发送已忽略，返回原消息: sessionId={}, clientMsgId={}",
                        session.getId(), message.getClientMsgId());
                return withSenderInfo(toMessageVo(exist, me));
            }
            throw new BizException(ResultCode.DUPLICATE_KEY.getCode(), "消息重复提交");
        }

        if (inserted == 0) {
            throw new BizException(ResultCode.FAIL.getCode(), "消息发送失败，请重试");
        }

        // 回读一次拿到数据库生成的时间与默认值。
        // 为什么不在 Java 里 setCreateTime(now)：create_time 由 SQL 的 NOW() 写入，
        // 应用与数据库时钟有偏差时，两条消息的时间顺序会跟 id 顺序对不上。
        // 这是一次主键查询，代价可以忽略；同一事务内读自己的写是能读到刚插入的行的。
        TConsultMessage saved = messageMapper.selectById(message.getId());
        if (saved != null) {
            message = saved;
        }

        // 更新会话：最后一条消息 + 对方未读 +1
        // toBuyer = 消息发给买家（说明发信人是卖家）
        boolean toBuyer = peerId.equals(session.getBuyerUserId());
        sessionMapper.updateLastMsg(session.getId(), message.getId(), preview(content), toBuyer);

        TConsultMessageVo vo = withSenderInfo(toMessageVo(message, me));

        // ---------------------------------------------------------------
        // 【要推送的对象必须是「接收人视角」的 VO，不能复用发给发送人的那个】
        //
        // toMessageVo(row, me) 里的 fromMe 是用传入的"我"算出来的：
        // 对发送人（me）来说 fromMe=true；
        // 但这条事件是推给**接收人**（peerId）的，在接收人那边 fromMe 必须是 false，
        // 否则对方会看到"我发的消息"显示在自己右侧 —— 前端按 fromMe 决定气泡左右。
        //
        // 这个 bug 只在"两个人各自登录、同时在线"时才看得出来，
        // 单账号调试（发送人和接收人是同一个会话里来回切）反而发现不了。
        // 联调时用 SSE 探针抓包才暴露出来：
        //   event:message
        //   data:{"id":8,...,"fromMe":true,...}   ← 推给卖家3，却是 true
        // ---------------------------------------------------------------
        TConsultMessageVo receiverVo = withSenderInfo(toMessageVo(message, peerId));

        // 事务提交后再推送（AFTER_COMMIT），顺序保证对方点进来能查到这条消息
        eventPublisher.publishEvent(new ConsultMessageCreatedEvent(peerId, receiverVo));

        log.debug("咨询消息已发送: sessionId={}, from={}, to={}, riskFlag={}",
                session.getId(), me, peerId, message.getRiskFlag());
        return vo;
    }

    // ------------------------------------------------------------------
    // 会话列表
    // ------------------------------------------------------------------

    @Override
    public PageVo<TConsultSessionVo> mySessions(Long pageNum, Long pageSize) {
        Long me = currentUserId();
        long num = normNum(pageNum);
        long size = normSize(pageSize, DEFAULT_PAGE_SIZE);
        long offset = (num - 1) * size;

        List<TConsultSession> rows = sessionMapper.selectMySessionPage(me, offset, size);
        if (rows == null) {
            rows = List.of();
        }

        // 批量补对方昵称/头像：一页 10 个会话逐个 RPC 就是 10 次调用。
        // 注意对方的 id 要从「我的视角」算：我是买家时对方是卖家，反之亦然。
        List<Long> peerIds = rows.stream()
                .map(s -> peerOf(s, me))
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        Map<Long, UserBriefVo> briefMap = loadBriefs(peerIds);

        // 会话上的 skillId 是「首次咨询来源技能」，列表里要显示技能标题做上下文
        List<Long> skillIds = rows.stream()
                .map(TConsultSession::getSkillId)
                .filter(id -> id != null && id > 0)
                .distinct()
                .toList();
        Map<Long, String> skillTitleMap = loadSkillTitles(skillIds);

        List<TConsultSessionVo> records = new ArrayList<>(rows.size());
        for (TConsultSession row : rows) {
            TConsultSessionVo vo = toSessionVo(row, me, briefMap);
            Long sid = row.getSkillId();
            if (sid != null && sid > 0) {
                vo.setSkillTitle(skillTitleMap.get(sid));
            }
            records.add(vo);
        }

        PageVo<TConsultSessionVo> pageVo = new PageVo<>();
        pageVo.setRecords(records);
        pageVo.setTotal(sessionMapper.selectMySessionTotal(me));
        pageVo.setPageNum(num);
        pageVo.setPageSize(size);
        return pageVo;
    }

    // ------------------------------------------------------------------
    // 消息拉取
    // ------------------------------------------------------------------

    @Override
    public List<TConsultMessageVo> pull(Long sessionId, Long afterId, Long size) {
        Long me = currentUserId();
        TConsultSession session = requireSession(sessionId);
        resolveAndCheckParticipant(session, me, "无权查看该会话");

        long limit = normSize(size, DEFAULT_PAGE_SIZE);
        List<TConsultMessage> rows = messageMapper.selectAfter(sessionId,
                afterId == null ? 0L : Math.max(afterId, 0L), limit);
        return toVoList(rows, me);
    }

    @Override
    public List<TConsultMessageVo> history(Long sessionId, Long beforeId, Long size) {
        Long me = currentUserId();
        TConsultSession session = requireSession(sessionId);
        resolveAndCheckParticipant(session, me, "无权查看该会话");

        long limit = normSize(size, DEFAULT_PAGE_SIZE);
        List<TConsultMessage> rows = messageMapper.selectPageBefore(sessionId, beforeId, limit);
        if (rows == null || rows.isEmpty()) {
            return List.of();
        }
        // SQL 是 DESC 取的「最近 N 条」，这里反转成时间正序交给前端，
        // 前端就不需要为两个接口写两套插入逻辑
        List<TConsultMessage> ordered = new ArrayList<>(rows);
        Collections.reverse(ordered);
        return toVoList(ordered, me);
    }

    // ------------------------------------------------------------------
    // 已读 & 未读
    // ------------------------------------------------------------------

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void markRead(Long sessionId) {
        Long me = currentUserId();
        TConsultSession session = requireSession(sessionId);
        resolveAndCheckParticipant(session, me, "无权操作该会话");

        // 两处一起改，缺一不可：
        //   1. 消息表：把"发给我的未读"置已读（条件带 to_user_id，不能把对方的消息也标了）
        //   2. 会话表：我这边的未读计数清零（红点消失）
        // 只做其一会导致「消息已读但红点还在」或「红点没了但消息还是未读」。
        messageMapper.markRead(sessionId, me);
        sessionMapper.clearUnread(sessionId, me.equals(session.getBuyerUserId()));
    }

    @Override
    public Long unreadTotal() {
        Long me = currentUserId();
        Long total = sessionMapper.sumMyUnread(me);
        return total == null ? 0L : total;
    }

    // ------------------------------------------------------------------
    // 工具：实体 ↔ VO
    // ------------------------------------------------------------------

    private TConsultMessageVo toMessageVo(TConsultMessage row, Long me) {
        TConsultMessageVo vo = new TConsultMessageVo();
        vo.setId(row.getId());
        vo.setSessionId(row.getSessionId());
        vo.setFromUserId(row.getFromUserId());
        vo.setToUserId(row.getToUserId());
        // fromMe 由服务端算：前端拿 fromUserId 和自己比，
        // 一旦本地缓存的身份过期就会出现「自己发的消息显示在左边」的错乱
        vo.setFromMe(Objects.equals(row.getFromUserId(), me));
        vo.setContentType(row.getContentType());
        vo.setContent(row.getContent());
        vo.setSkillId(row.getSkillId());
        vo.setIsRead(row.getIsRead());
        vo.setReadTime(row.getReadTime());
        vo.setRiskFlag(row.getRiskFlag());
        vo.setCreateTime(row.getCreateTime());
        return vo;
    }

    private List<TConsultMessageVo> toVoList(List<TConsultMessage> rows, Long me) {
        if (rows == null || rows.isEmpty()) {
            return List.of();
        }
        List<TConsultMessageVo> list = new ArrayList<>(rows.stream().map(r -> toMessageVo(r, me)).toList());
        fillSenderInfo(list);
        return list;
    }

    /**
     * 给一批消息补「发送人昵称 / 头像」。
     *
     * 一次 RPC 取本屏所有发送人，而不是每条消息查一次 —— 一屏消息里
     * 通常只有两个人（买家 + 卖家），去重后就是一次批量调用。
     *
     * 拿不到信息时降级为「用户{id}」而不是留空：
     *   聊天气泡上方空一块会让人以为界面渲染坏了；
     *   显示一个能区分人的标识（哪怕不够好看）至少还能看懂是谁在说话。
     */
    private void fillSenderInfo(List<TConsultMessageVo> list) {
        if (list == null || list.isEmpty()) {
            return;
        }
        List<Long> senderIds = list.stream()
                .map(TConsultMessageVo::getFromUserId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        Map<Long, UserBriefVo> briefMap = loadBriefs(senderIds);
        list.forEach(vo -> {
            UserBriefVo brief = briefMap.get(vo.getFromUserId());
            if (brief != null) {
                vo.setFromNickname(brief.getDisplayName());
                vo.setFromAvatar(brief.getAvatar());
            } else {
                vo.setFromNickname(vo.getFromUserId() == null ? "未知用户" : "用户" + vo.getFromUserId());
            }
        });
    }

    /** 单条消息补发送人信息（发送接口与 SSE 推送用） */
    private TConsultMessageVo withSenderInfo(TConsultMessageVo vo) {
        if (vo == null) {
            return null;
        }
        fillSenderInfo(new ArrayList<>(List.of(vo)));
        return vo;
    }

    private TConsultSessionVo toSessionVo(TConsultSession row, Long me, Map<Long, UserBriefVo> briefMap) {
        TConsultSessionVo vo = new TConsultSessionVo();
        vo.setId(row.getId());
        vo.setSkillId(row.getSkillId());
        vo.setLastMsgId(row.getLastMsgId());
        vo.setLastMsgPreview(row.getLastMsgPreview());
        vo.setLastMsgTime(row.getLastMsgTime());
        vo.setStatus(row.getStatus());

        Long peerId = peerOf(row, me);
        vo.setPeerUserId(peerId);

        boolean iAmBuyer = me.equals(row.getBuyerUserId());
        vo.setMyRole(iAmBuyer ? ROLE_BUYER : ROLE_SELLER);
        // 未读数从「我」的视角取：我是买家就看 buyer_unread
        vo.setMyUnread(iAmBuyer ? nz(row.getBuyerUnread()) : nz(row.getSellerUnread()));

        UserBriefVo brief = briefMap.get(peerId);
        if (brief != null) {
            vo.setPeerNickname(brief.getDisplayName());
            vo.setPeerAvatar(brief.getAvatar());
        } else {
            // 降级展示：昵称补不上也不让会话列表打不开
            vo.setPeerNickname(peerId == null ? "未知用户" : "用户" + peerId);
        }
        return vo;
    }

    /** 从「我」的视角算对方 id */
    private Long peerOf(TConsultSession row, Long me) {
        return me.equals(row.getBuyerUserId()) ? row.getSellerUserId() : row.getBuyerUserId();
    }

    // ------------------------------------------------------------------
    // 工具：校验 / 批量加载
    // ------------------------------------------------------------------

    private TConsultSession requireSession(Long sessionId) {
        if (sessionId == null) {
            throw new BizException(ResultCode.PARAM_ERROR.getCode(), "会话id不能为空");
        }
        TConsultSession session = sessionMapper.selectById(sessionId);
        if (session == null) {
            throw new BizException(ResultCode.NOT_FOUND.getCode(), "会话不存在");
        }
        return session;
    }

    /** 必须是会话双方之一；返回对方 id */
    private Long resolveAndCheckParticipant(TConsultSession session, Long me, String message) {
        if (me.equals(session.getBuyerUserId())) {
            return session.getSellerUserId();
        }
        if (me.equals(session.getSellerUserId())) {
            return session.getBuyerUserId();
        }
        throw new BizException(ResultCode.FORBIDDEN.getCode(), message);
    }

    private Map<Long, UserBriefVo> loadBriefs(List<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return Map.of();
        }
        try {
            Result<List<UserBriefVo>> result = userBriefClient.listBriefs(ids);
            if (result == null || result.getData() == null) {
                return Map.of();
            }
            return result.getData().stream()
                    .filter(b -> b.getUserId() != null)
                    .collect(Collectors.toMap(UserBriefVo::getUserId, Function.identity(), (a, b) -> a));
        } catch (Exception e) {
            // 降级：昵称补不上就显示「用户{id}」，不能让用户服务抖动打不开会话列表
            log.warn("批量查询会话对方昵称失败，使用兜底展示: {}", e.getMessage());
            return Map.of();
        }
    }

    private Map<Long, String> loadSkillTitles(List<Long> skillIds) {
        if (skillIds == null || skillIds.isEmpty()) {
            return Map.of();
        }
        try {
            return skillIds.stream()
                    .map(skillInfoMapper::selectById)
                    .filter(Objects::nonNull)
                    .collect(Collectors.toMap(TSkillInfo::getId, TSkillInfo::getSkillTitle, (a, b) -> a));
        } catch (Exception e) {
            log.warn("查询会话关联技能标题失败: {}", e.getMessage());
            return Map.of();
        }
    }

    /**
     * 摘要截断。
     *
     * 会话表 last_msg_preview 是 VARCHAR(200)，SQL 里已经 LEFT(?,100) 再截一次，
     * 这里只做「换行压成空格」——消息里的换行直接塞进单行列表会撑破布局。
     */
    private String preview(String content) {
        if (content == null) {
            return null;
        }
        String s = content.replaceAll("[\\r\\n]+", " ").trim();
        return s.length() <= 100 ? s : s.substring(0, 100);
    }

    /**
     * clientMsgId 归一化。
     *
     * 空串必须转成 null：MySQL 唯一索引对 NULL 不生效（多行 NULL 不冲突），
     * 但对空串是生效的 —— 如果前端没传 id 时后端存空串，
     * 同一个人在同一会话发第二条消息就会撞 uk_client，报「消息重复提交」。
     */
    private String normalizeClientMsgId(String clientMsgId) {
        if (clientMsgId == null || clientMsgId.isBlank()) {
            return null;
        }
        return clientMsgId.trim();
    }

    private int nz(Integer value) {
        return value == null ? 0 : value;
    }

    private long normNum(Long pageNum) {
        return (pageNum == null || pageNum < 1) ? DEFAULT_PAGE_NUM : pageNum;
    }

    private long normSize(Long size, long defaultSize) {
        if (size == null || size < 1) {
            return defaultSize;
        }
        return Math.min(size, MAX_PAGE_SIZE);
    }

    private Long currentUserId() {
        Long userId = UserContext.getUserId();
        if (userId == null) {
            throw new BizException(ResultCode.IDENTITY_MISSING);
        }
        return userId;
    }
}
