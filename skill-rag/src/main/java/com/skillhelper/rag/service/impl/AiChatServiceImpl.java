package com.skillhelper.rag.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.skillhelper.common.exception.BizException;
import com.skillhelper.common.result.ResultCode;
import com.skillhelper.rag.config.RagAiProperties;
import com.skillhelper.rag.dto.ChatAskDto;
import com.skillhelper.rag.entity.TAiChatMsg;
import com.skillhelper.rag.entity.TAiChatSession;
import com.skillhelper.rag.mapper.TAiChatMsgMapper;
import com.skillhelper.rag.mapper.TAiChatSessionMapper;
import com.skillhelper.rag.service.AiChatService;
import com.skillhelper.rag.service.RagIngestService;
import com.skillhelper.rag.service.RagRetrieveService;
import com.skillhelper.rag.service.RolePromptService;
import com.skillhelper.rag.service.RoleResolver;
import com.skillhelper.rag.service.SensitiveWordService;
import com.skillhelper.rag.service.model.ResolvedPrompt;
import com.skillhelper.rag.service.model.RetrievedChunk;
import com.skillhelper.rag.service.model.ViolationCheck;
import com.skillhelper.rag.store.MySqlEmbeddingStore;
import com.skillhelper.rag.vo.AiStatusVo;
import com.skillhelper.rag.vo.ChatGreetingVo;
import com.skillhelper.rag.vo.ChatHitVo;
import com.skillhelper.rag.vo.ChatMessageVo;
import com.skillhelper.rag.vo.ChatSessionVo;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.SystemMessage;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.model.chat.StreamingChatModel;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.model.chat.response.ChatResponse;
import dev.langchain4j.model.chat.response.StreamingChatResponseHandler;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.RejectedExecutionException;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName AiChatServiceImpl.java
 */

/**
 * AI 问答编排实现。
 *
 * 一次提问的完整链路（顺序不能变，每一步都有原因）：
 * <pre>
 *   1. 校验模型就绪 + 知识库非空   —— 否则直接给明确错误，不要建了会话才发现答不了
 *   2. 解析角色（customer/provider/admin）
 *   3. 违规词检测                  —— 放在检索之前：命中拦截词就不必花向量化的钱
 *   4. 装载 / 新建会话             —— 会话要先有 id，后面落消息都要它
 *   5. 取历史对话                  —— 必须在保存本次提问【之前】取，否则自己会被算进历史
 *   6. 检索知识片段
 *   7. 拼系统提示词（角色提示词 + 知识片段 + 违规提示）
 *   8. 线程池里跑流式问答，逐段回吐给前端
 *   9. 完整回答落库（含 token 用量、耗时、引用来源）
 * </pre>
 *
 * 为什么违规词检测要在检索之前：
 *   向量化问题本身也要花钱（一次 embedding 调用），命中拦截词时这钱是白花的。
 *   把便宜的检查放前面、贵的放后面，是这类链路的通用原则。
 */
@Slf4j
@Service
public class AiChatServiceImpl implements AiChatService {

    /** SSE 连接最长存活时间，与 spring.mvc.async.request-timeout 保持一致 */
    private static final long SSE_TIMEOUT_MS = 180_000L;
    /** 会话标题取提问前多少字 */
    private static final int TITLE_MAX = 30;
    /** 历史消息一次最多取多少条 */
    private static final int HISTORY_LIMIT = 200;
    /** 参考来源里片段摘要的长度 */
    private static final int SNIPPET_MAX = 80;

    private final TAiChatSessionMapper sessionMapper;
    private final TAiChatMsgMapper msgMapper;
    private final RoleResolver roleResolver;
    private final RolePromptService rolePromptService;
    private final SensitiveWordService sensitiveWordService;
    private final RagRetrieveService retrieveService;
    private final RagIngestService ingestService;
    private final StreamingChatModel streamingChatModel;
    private final MySqlEmbeddingStore embeddingStore;
    private final RagAiProperties properties;
    private final ExecutorService executor;
    private final ObjectMapper objectMapper;

    public AiChatServiceImpl(TAiChatSessionMapper sessionMapper,
                             TAiChatMsgMapper msgMapper,
                             RoleResolver roleResolver,
                             RolePromptService rolePromptService,
                             SensitiveWordService sensitiveWordService,
                             RagRetrieveService retrieveService,
                             RagIngestService ingestService,
                             StreamingChatModel streamingChatModel,
                             MySqlEmbeddingStore embeddingStore,
                             RagAiProperties properties,
                             @Qualifier("aiChatExecutor") ExecutorService executor,
                             ObjectMapper objectMapper) {
        this.sessionMapper = sessionMapper;
        this.msgMapper = msgMapper;
        this.roleResolver = roleResolver;
        this.rolePromptService = rolePromptService;
        this.sensitiveWordService = sensitiveWordService;
        this.retrieveService = retrieveService;
        this.ingestService = ingestService;
        this.streamingChatModel = streamingChatModel;
        this.embeddingStore = embeddingStore;
        this.properties = properties;
        this.executor = executor;
        this.objectMapper = objectMapper;
    }

    // ==================================================================================
    // 面板欢迎信息
    // ==================================================================================

    @Override
    public ChatGreetingVo greeting(Long userId, String roleCode) {
        String resolved = roleResolver.resolve(userId, roleCode);
        ResolvedPrompt prompt = rolePromptService.resolve(resolved);

        ChatGreetingVo vo = new ChatGreetingVo();
        vo.setRoleCode(prompt.roleCode());
        vo.setRoleName(prompt.roleName());
        vo.setWelcomeMsg(prompt.welcomeMsg());
        vo.setQuickQuestions(prompt.quickQuestions());
        vo.setChatReady(properties.chatReady());
        vo.setEmbeddingReady(properties.embeddingReady());

        if (!properties.chatReady()) {
            vo.setNotReadyReason("对话模型未配置：请管理员在 application-dev-secret.yml 填写 ai.chat-api-key");
        } else if (!properties.embeddingReady()) {
            vo.setNotReadyReason("向量模型未配置：知识库检索不可用，回答将只依赖模型常识");
        } else if (ingestService.countChunks() == 0) {
            vo.setNotReadyReason(emptyKnowledgeReason());
        }
        return vo;
    }

    /**
     * 「知识库为空」的真正原因。
     *
     * 这一步不能只写「请去重建知识库」：切片为 0 有两种成因——
     * 从没灌过（重建就行），和灌过了但每次都失败（密钥无效时重建一百次也没用）。
     * 后者如果也只提示重建，用户会一直在错误的方向上折腾。
     * 所以有失败记录时优先把失败原因摆出来。
     */
    private String emptyKnowledgeReason() {
        String failure = ingestService.lastIngestFailure();
        if (failure != null && !failure.isBlank()) {
            return "上次知识库向量化失败：" + failure
                    + "（修好配置后到「AI 知识库」页点「重建知识库」；也可访问 "
                    + "/internal/rag/test 自检两个模型是否连通）";
        }
        return "知识库还没有向量化数据：请管理员在「AI 知识库」页点一次「重建知识库」";
    }

    // ==================================================================================
    // 提问（SSE 流式）
    // ==================================================================================

    @Override
    public SseEmitter stream(Long userId, ChatAskDto dto) {
        // ---- 第 1 步：前置校验。这些都在请求线程里同步做，异常会走全局异常处理器，
        //      前端拿到的是标准 Result 信封 + 明确的 code，而不是一个空白的 SSE 连接
        if (!properties.chatReady()) {
            throw new BizException(ResultCode.AI_NOT_READY);
        }
        if (ingestService.countChunks() == 0) {
            // 不直接用 RAG_EMPTY 的默认文案：要把「上次为什么失败」一并带出去，
            // 否则用户看到「知识库为空」只会反复点重建，而真实原因是密钥错误
            String failure = ingestService.lastIngestFailure();
            throw new BizException(ResultCode.RAG_EMPTY.getCode(),
                    failure == null || failure.isBlank()
                            ? ResultCode.RAG_EMPTY.getMsg()
                            : ResultCode.RAG_EMPTY.getMsg() + "（上次向量化失败：" + failure + "）");
        }

        String question = dto.getQuestion().trim();

        // ---- 第 2 步：角色
        String roleCode = roleResolver.resolve(userId, dto.getRoleCode());
        ResolvedPrompt prompt = rolePromptService.resolve(roleCode);

        // ---- 第 3 步：违规词
        ViolationCheck violation = sensitiveWordService.check(question);

        // ---- 第 4 步：会话
        TAiChatSession session = ensureSession(userId, roleCode, dto.getSessionId(), question);

        // ---- 第 5 步：历史（必须在保存本次提问之前）
        List<ChatMessage> history = loadHistory(session.getSessionId(), prompt);

        // ---- 第 6 步：检索。命中拦截词时跳过，省一次 embedding 调用
        List<RetrievedChunk> hits = violation.blocked()
                ? List.of()
                : retrieveService.retrieve(question, roleCode,
                prompt.topK(), prompt.minScore(), properties.getRag().getMaxContextChars());

        // ---- 落用户提问（拦截与否都要记，运营需要看到谁在问什么）
        saveUserMsg(session.getSessionId(), userId, question, violation);

        SseEmitter emitter = new SseEmitter(SSE_TIMEOUT_MS);
        emitter.onTimeout(() -> log.warn("SSE 超时: sessionId={}", session.getSessionId()));
        emitter.onError(e -> log.warn("SSE 异常: sessionId={}, err={}", session.getSessionId(), e.getMessage()));

        // ---- 命中拦截词：不调模型，直接给一段固定回复。
        //      也走 SSE 而不是普通响应，是为了让前端只有一条解析路径
        if (violation.blocked()) {
            String reply = violation.reply();
            try {
                send(emitter, "session", Map.of("sessionId", session.getSessionId(), "roleCode", roleCode));
                send(emitter, "delta", reply);
                saveAiMsg(session.getSessionId(), userId, reply, List.of(), violation.hitWordText(),
                        "", 0, 0, 0);
                bumpSession(session, question, 0);
                send(emitter, "done", Map.of(
                        "sessionId", session.getSessionId(),
                        "sources", List.of(),
                        "blocked", true,
                        "hitWords", violation.hitWords()));
                emitter.complete();
            } catch (IOException e) {
                emitter.completeWithError(e);
            }
            return emitter;
        }

        // ---- 第 7 步：拼提示词
        String systemText = buildSystemText(prompt, hits, violation);
        List<ChatMessage> messages = new ArrayList<>(history.size() + 2);
        messages.add(SystemMessage.from(systemText));
        messages.addAll(history);
        messages.add(UserMessage.from(question));

        ChatRequest request = ChatRequest.builder()
                .messages(messages)
                .temperature(prompt.temperature())
                .maxOutputTokens(prompt.maxTokens())
                .build();

        List<ChatHitVo> hitVos = toHitVos(hits);

        // ---- 第 8 步：交给线程池，请求线程立刻返回
        try {
            executor.execute(() -> runStream(emitter, session, userId, question, request, hits, hitVos));
        } catch (RejectedExecutionException e) {
            // 队列满：明确告诉用户「忙」，而不是让他等到 180 秒超时
            log.warn("AI 问答线程池已满，拒绝本次请求: userId={}", userId);
            try {
                send(emitter, "error", "当前咨询人数较多，请稍后再试");
                emitter.complete();
            } catch (IOException ignored) {
                emitter.completeWithError(e);
            }
        }
        return emitter;
    }

    /** 真正执行流式调用。整个方法跑在 aiChatExecutor 的线程里。 */
    private void runStream(SseEmitter emitter,
                           TAiChatSession session,
                           Long userId,
                           String question,
                           ChatRequest request,
                           List<RetrievedChunk> hits,
                           List<ChatHitVo> hitVos) {
        long start = System.currentTimeMillis();
        // 用数组承接回调里的可变状态：lambda 捕获得是 effectively final
        int[] usage = new int[]{0, 0};
        String[] modelName = new String[]{properties.getChat().getModel()};

        try {
            // 先把「会话 id」和「参考来源」推给前端：用户可以立刻看到
            // 「正在查阅：xxx 第 3 段」，等待感明显好于空白转圈
            send(emitter, "session", Map.of("sessionId", session.getSessionId(),
                    "roleCode", session.getUserRole()));
            send(emitter, "sources", hitVos);

            streamingChatModel.doChat(request, new StreamingChatResponseHandler() {

                @Override
                public void onPartialResponse(String partial) {
                    try {
                        send(emitter, "delta", partial);
                    } catch (IOException e) {
                        // 前端可能中途关掉面板：这不是错误，记一条 debug 就够，
                        // 但仍然要继续把回答收完并落库，否则历史里会缺一条回答
                        log.debug("向前端推送增量失败（可能已断开）: {}", e.getMessage());
                    }
                }

                @Override
                public void onCompleteResponse(ChatResponse response) {
                    String answer = response.aiMessage() == null ? "" : response.aiMessage().text();
                    int cost = (int) (System.currentTimeMillis() - start);
                    if (response.metadata() != null) {
                        if (response.metadata().modelName() != null) {
                            modelName[0] = response.metadata().modelName();
                        }
                        if (response.metadata().tokenUsage() != null) {
                            Integer in = response.metadata().tokenUsage().inputTokenCount();
                            Integer out = response.metadata().tokenUsage().outputTokenCount();
                            usage[0] = in == null ? 0 : in;
                            usage[1] = out == null ? 0 : out;
                        }
                    }

                    Long msgId = saveAiMsg(session.getSessionId(), userId, answer, hits, "",
                            modelName[0], usage[0], usage[1], cost);
                    bumpSession(session, question, 2);

                    Map<String, Object> done = new LinkedHashMap<>();
                    done.put("sessionId", session.getSessionId());
                    done.put("msgId", msgId);
                    done.put("sources", hitVos);
                    done.put("modelName", modelName[0]);
                    done.put("promptTokens", usage[0]);
                    done.put("completionTokens", usage[1]);
                    done.put("costMs", cost);
                    try {
                        send(emitter, "done", done);
                        emitter.complete();
                    } catch (IOException e) {
                        emitter.completeWithError(e);
                    }
                    log.info("AI 回答完成: sessionId={}, 字数={}, tokens={}/{}, 耗时={}ms",
                            session.getSessionId(), answer.length(), usage[0], usage[1], cost);
                }

                @Override
                public void onError(Throwable error) {
                    log.warn("流式对话失败: sessionId={}, err={}", session.getSessionId(), error.getMessage());
                    // 把上游的报错原文转成一句人话。这里不直接透传服务端英文报错，
                    // 因为它可能包含账户信息，而且对用户没有任何帮助
                    String friendly = friendlyError(error);
                    try {
                        send(emitter, "error", friendly);
                        emitter.complete();
                    } catch (IOException e) {
                        emitter.completeWithError(error);
                    }
                }
            });
        } catch (Exception e) {
            // 兜底：连 doChat 都没进去（比如构造请求就抛了）
            log.error("AI 问答执行异常: sessionId={}", session.getSessionId(), e);
            try {
                send(emitter, "error", friendlyError(e));
                emitter.complete();
            } catch (IOException io) {
                emitter.completeWithError(e);
            }
        }
    }

    // ==================================================================================
    // 会话与消息
    // ==================================================================================

    @Override
    public List<ChatSessionVo> sessions(Long userId) {
        List<TAiChatSession> rows = sessionMapper.selectList(new QueryWrapper<TAiChatSession>()
                .eq("user_id", userId)
                .eq("is_deleted", 0)
                .orderByDesc("last_active_time")
                .orderByDesc("id")
                .last("limit 30"));
        List<ChatSessionVo> result = new ArrayList<>(rows.size());
        for (TAiChatSession row : rows) {
            ChatSessionVo vo = new ChatSessionVo();
            vo.setSessionId(row.getSessionId());
            vo.setSessionTitle(row.getSessionTitle());
            vo.setUserRole(row.getUserRole());
            vo.setMsgCount(row.getMsgCount());
            vo.setLastActiveTime(row.getLastActiveTime());
            vo.setCreateTime(row.getCreateTime());
            result.add(vo);
        }
        return result;
    }

    @Override
    public List<ChatMessageVo> messages(Long userId, String sessionId) {
        requireOwnedSession(userId, sessionId);
        List<TAiChatMsg> rows = msgMapper.selectList(new QueryWrapper<TAiChatMsg>()
                .eq("session_id", sessionId)
                .eq("is_deleted", 0)
                .orderByAsc("id")
                .last("limit " + HISTORY_LIMIT));
        List<ChatMessageVo> result = new ArrayList<>(rows.size());
        for (TAiChatMsg row : rows) {
            ChatMessageVo vo = new ChatMessageVo();
            vo.setId(row.getId());
            vo.setMsgRole(row.getMsgRole());
            vo.setContent(row.getMsgContent());
            vo.setSources(decodeRefs(row.getRefDocs()));
            vo.setHitWords(row.getHitWords());
            vo.setCreateTime(row.getCreateTime());
            result.add(vo);
        }
        return result;
    }

    @Override
    public void deleteSession(Long userId, String sessionId) {
        TAiChatSession session = requireOwnedSession(userId, sessionId);
        TAiChatSession patch = new TAiChatSession();
        patch.setId(session.getId());
        patch.setIsDeleted(1);
        sessionMapper.updateById(patch);
    }

    // ==================================================================================
    // 状态
    // ==================================================================================

    @Override
    public AiStatusVo status() {
        AiStatusVo vo = new AiStatusVo();
        vo.setChatReady(properties.chatReady());
        vo.setChatModel(properties.getChat().getModel());
        vo.setChatBaseUrl(properties.getChat().getBaseUrl());
        vo.setEmbeddingReady(properties.embeddingReady());
        vo.setEmbeddingModel(properties.getEmbedding().getModel());
        vo.setEmbeddingBaseUrl(properties.getEmbedding().getBaseUrl());
        vo.setEmbeddingDimension(properties.getEmbedding().getDimension());
        vo.setDocCount(ingestService.countDocs());
        vo.setChunkCount(ingestService.countChunks());
        vo.setCachedCount(embeddingStore.cachedCount());
        vo.setLoadedAt(embeddingStore.loadedAt() == 0L ? null : embeddingStore.loadedAt());
        vo.setSensitiveWordCount(sensitiveWordService.enabledCount());
        vo.setSegmentSize(properties.getRag().getSegmentSize());
        vo.setOverlap(properties.getRag().getOverlap());

        List<String> problems = new ArrayList<>();
        if (!properties.chatReady()) {
            problems.add("对话模型未配置（ai.chat-api-key）");
        }
        if (!properties.embeddingReady()) {
            problems.add("向量模型未配置（ai.embedding-api-key）");
        }
        if (ingestService.countChunks() == 0) {
            // 有失败记录时把原因带上，管理端第一眼就能看到是密钥问题还是没灌过
            String failure = ingestService.lastIngestFailure();
            problems.add(failure == null || failure.isBlank()
                    ? "知识库切片为 0，需重建知识库"
                    : "知识库切片为 0，上次向量化失败：" + failure);
        }
        vo.setSummary(problems.isEmpty()
                ? "运行正常：知识库 " + vo.getChunkCount() + " 条切片可用"
                : String.join("；", problems));
        return vo;
    }

    // ==================================================================================
    // 内部：提示词拼装
    // ==================================================================================

    /**
     * 拼系统提示词。
     *
     * 结构固定为三段，且顺序有意义：
     *   1) 角色提示词（你的身份与回答规则）—— 必须在前，模型对靠前的指令依从度更高；
     *   2) 知识库片段（事实依据）—— 中间，明确标注"资料"边界，避免模型把资料当成指令；
     *   3) 补充约束（违规词提示 / 无检索结果说明）—— 最后，作为对本轮的特殊要求。
     *
     * 关于「没有检索到资料」时为什么要显式说明：
     *   如果不说明，模型会用常识补一个听起来很像平台规则的答案，
     *   而用户会当真。明确告诉它"没有资料"，能显著降低编造率——
     *   这也是本项目反幻觉的主要手段之一。
     */
    private String buildSystemText(ResolvedPrompt prompt, List<RetrievedChunk> hits, ViolationCheck violation) {
        StringBuilder sb = new StringBuilder();
        sb.append(prompt.systemPrompt() == null ? "" : prompt.systemPrompt().trim());

        if (hits.isEmpty()) {
            sb.append("\n\n## 本轮无知识库资料\n")
                    .append("本次没有从平台知识库检索到与问题相关的资料。请：\n")
                    .append("1) 只回答平台业务范围内的常识性问题；\n")
                    .append("2) 涉及具体规则、时限、金额、接口路径、页面入口时，明确告诉用户「这个我这边没有确切依据，建议联系平台确认」；\n")
                    .append("3) 绝对不要编造平台没有公开的规则。");
        } else {
            sb.append("\n\n## 平台知识库资料（按相关度排序）\n")
                    .append("下面是检索到的片段，是你回答的唯一事实依据。\n");
            for (int i = 0; i < hits.size(); i++) {
                RetrievedChunk hit = hits.get(i);
                sb.append("\n【资料 ").append(i + 1).append("】来源：")
                        .append(hit.docName()).append("（第 ").append(hit.chunkIndex() + 1).append(" 段，相似度 ")
                        .append(String.format("%.2f", hit.score())).append("）\n");
                sb.append(hit.content() == null ? "" : hit.content().trim()).append("\n");
            }
            sb.append("\n## 使用资料的要求\n")
                    .append("1) 优先用上面的资料回答；资料之间冲突时，以更靠前（更相关）的为准，并说明存在不同表述；\n")
                    .append("2) 资料里没有的内容，不要用常识补齐后当成平台规则；\n")
                    .append("3) 不要把资料原文整段抄给用户，要按用户的问题重新组织；\n")
                    .append("4) 不要提及「资料 1」「片段」「检索」这类内部术语，直接说结论。");
        }

        if (violation.hasHits()) {
            sb.append("\n\n## 合规提醒\n")
                    .append("用户本次提问命中了平台敏感词：").append(String.join("、", violation.hitWords()))
                    .append("。请正常回答问题，但不要顺着这些词展开，不要提供任何规避平台规则的建议。");
        }
        return sb.toString();
    }

    // ==================================================================================
    // 内部：会话
    // ==================================================================================

    private TAiChatSession ensureSession(Long userId, String roleCode, String sessionId, String question) {
        if (sessionId != null && !sessionId.isBlank()) {
            TAiChatSession exists = requireOwnedSession(userId, sessionId.trim());
            // 视角可以中途切换（同一个人既是服务商又是买家），以本次请求为准更新快照
            if (!roleCode.equals(exists.getUserRole())) {
                TAiChatSession patch = new TAiChatSession();
                patch.setId(exists.getId());
                patch.setUserRole(roleCode);
                sessionMapper.updateById(patch);
                exists.setUserRole(roleCode);
            }
            return exists;
        }

        TAiChatSession session = new TAiChatSession();
        session.setSessionId(UUID.randomUUID().toString().replace("-", ""));
        session.setUserId(userId);
        session.setUserRole(roleCode);
        session.setSessionTitle(titleOf(question));
        session.setMsgCount(0);
        session.setLastActiveTime(LocalDateTime.now());
        session.setIsDeleted(0);
        sessionMapper.insert(session);
        return session;
    }

    private TAiChatSession requireOwnedSession(Long userId, String sessionId) {
        if (sessionId == null || sessionId.isBlank()) {
            throw new BizException(ResultCode.PARAM_ERROR.getCode(), "会话 id 不能为空");
        }
        TAiChatSession session = sessionMapper.selectOne(new QueryWrapper<TAiChatSession>()
                .eq("session_id", sessionId.trim())
                .eq("is_deleted", 0)
                .last("limit 1"));
        if (session == null) {
            throw new BizException(ResultCode.NOT_FOUND.getCode(), "会话不存在或已删除");
        }
        // 会话是私有的：别人的 sessionId 即使被猜到也不该能读。这里必须校验归属
        if (userId != null && !userId.equals(session.getUserId())) {
            throw new BizException(ResultCode.FORBIDDEN);
        }
        return session;
    }

    private void bumpSession(TAiChatSession session, String question, int addMessages) {
        TAiChatSession current = sessionMapper.selectById(session.getId());
        int count = current == null || current.getMsgCount() == null ? 0 : current.getMsgCount();
        TAiChatSession patch = new TAiChatSession();
        patch.setId(session.getId());
        patch.setMsgCount(count + (addMessages == 0 ? 2 : addMessages));
        patch.setLastActiveTime(LocalDateTime.now());
        // 首条提问可能比会话标题更完整（新建会话时标题已被截断），这里不再改标题，
        // 避免用户每次追问都把标题刷成最后一句
        sessionMapper.updateById(patch);
    }

    private static String titleOf(String question) {
        String text = question == null ? "" : question.trim().replaceAll("\\s+", " ");
        return text.length() <= TITLE_MAX ? text : text.substring(0, TITLE_MAX);
    }

    // ==================================================================================
    // 内部：消息落库
    // ==================================================================================

    /** 取最近 N 轮历史对话，转成 langchain4j 的消息列表 */
    private List<ChatMessage> loadHistory(String sessionId, ResolvedPrompt prompt) {
        int rounds = properties.getRag().getHistoryRounds() == null ? 0 : properties.getRag().getHistoryRounds();
        if (rounds <= 0) {
            return List.of();
        }
        // 倒序取最近若干条，再反转成时间正序：正序在前、最新在后，
        // 顺序反了模型会把最后一句当成最早说的
        List<TAiChatMsg> rows = msgMapper.selectList(new QueryWrapper<TAiChatMsg>()
                .eq("session_id", sessionId)
                .eq("is_deleted", 0)
                .orderByDesc("id")
                .last("limit " + (rounds * 2)));
        List<ChatMessage> messages = new ArrayList<>(rows.size());
        for (int i = rows.size() - 1; i >= 0; i--) {
            TAiChatMsg row = rows.get(i);
            String content = row.getMsgContent();
            if (content == null || content.isBlank()) {
                continue;
            }
            if (row.getMsgRole() != null && row.getMsgRole() == 2) {
                messages.add(AiMessage.from(content));
            } else {
                messages.add(UserMessage.from(content));
            }
        }
        return messages;
    }

    private void saveUserMsg(String sessionId, Long userId, String question, ViolationCheck violation) {
        TAiChatMsg msg = new TAiChatMsg();
        msg.setSessionId(sessionId);
        msg.setUserId(userId);
        msg.setMsgRole(1);
        msg.setMsgContent(question);
        msg.setRefDocs("");
        msg.setHitWords(violation.hitWordText());
        msg.setModelName("");
        msg.setPromptTokens(0);
        msg.setCompletionTokens(0);
        msg.setCostMs(0);
        msg.setIsDeleted(0);
        msgMapper.insert(msg);
    }

    private Long saveAiMsg(String sessionId, Long userId, String answer, List<RetrievedChunk> hits,
                           String hitWords, String modelName, int promptTokens, int completionTokens, int costMs) {
        TAiChatMsg msg = new TAiChatMsg();
        msg.setSessionId(sessionId);
        msg.setUserId(userId);
        msg.setMsgRole(2);
        msg.setMsgContent(answer == null ? "" : answer);
        msg.setRefDocs(encodeRefs(hits));
        msg.setHitWords(hitWords == null ? "" : hitWords);
        msg.setModelName(modelName == null ? "" : modelName);
        msg.setPromptTokens(promptTokens);
        msg.setCompletionTokens(completionTokens);
        msg.setCostMs(costMs);
        msg.setIsDeleted(0);
        msgMapper.insert(msg);
        return msg.getId();
    }

    // ==================================================================================
    // 内部：参考来源编解码
    // ==================================================================================

    private static List<ChatHitVo> toHitVos(List<RetrievedChunk> hits) {
        List<ChatHitVo> result = new ArrayList<>(hits.size());
        for (RetrievedChunk hit : hits) {
            ChatHitVo vo = new ChatHitVo();
            vo.setDocCode(hit.docCode());
            vo.setDocName(hit.docName());
            vo.setChunkIndex(hit.chunkIndex());
            vo.setScore(Math.round(hit.score() * 1000D) / 1000D);
            String content = hit.content() == null ? "" : hit.content().replaceAll("\\s+", " ").trim();
            vo.setSnippet(content.length() <= SNIPPET_MAX ? content : content.substring(0, SNIPPET_MAX) + "...");
            result.add(vo);
        }
        return result;
    }

    /**
     * 参考来源序列化成 docName#chunkIndex#score，条目间用 | 分隔。
     *
     * 为什么不存成 JSON：这是只写不查的展示字段，存 JSON 只多了解析成本；
     * 而 docName 里不会出现 # 和 |（文档名来自文件名和一级标题），分隔安全。
     */
    private static String encodeRefs(List<RetrievedChunk> hits) {
        if (hits == null || hits.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        for (RetrievedChunk hit : hits) {
            if (sb.length() > 0) {
                sb.append('|');
            }
            sb.append(hit.docName()).append('#').append(hit.chunkIndex())
                    .append('#').append(String.format("%.3f", hit.score()));
        }
        return sb.toString();
    }

    private static List<ChatHitVo> decodeRefs(String refDocs) {
        if (refDocs == null || refDocs.isBlank()) {
            return List.of();
        }
        List<ChatHitVo> result = new ArrayList<>();
        for (String entry : refDocs.split("\\|")) {
            String[] parts = entry.split("#");
            if (parts.length < 3) {
                continue;
            }
            ChatHitVo vo = new ChatHitVo();
            vo.setDocName(parts[0]);
            try {
                vo.setChunkIndex(Integer.parseInt(parts[1].trim()));
                vo.setScore(Double.parseDouble(parts[2].trim()));
            } catch (NumberFormatException e) {
                continue;
            }
            result.add(vo);
        }
        return result;
    }

    // ==================================================================================
    // 内部：SSE 与错误
    // ==================================================================================

    /**
     * 发一条 SSE 事件。data 统一是 JSON：{type, data}。
     *
     * 为什么不用 SseEmitter.event().name("delta") 这种「事件名 + 数据」的形式：
     *   前端用 fetch + ReadableStream 读流时（必须用 fetch，因为要带 Authorization 头，
     *   而 EventSource 不支持自定义请求头），自己解析出事件名要多写一段逻辑。
     *   统一成一行 JSON 之后，前端 readline → JSON.parse 两步就完事。
     */
    private void send(SseEmitter emitter, String type, Object data) throws IOException {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("type", type);
        payload.put("data", data);
        emitter.send(SseEmitter.event().data(objectMapper.writeValueAsString(payload), MediaType.TEXT_PLAIN));
    }

    private String friendlyError(Throwable error) {
        String message = error == null ? "" : String.valueOf(error.getMessage());
        if (message.contains("401") || message.contains("鉴权失败")) {
            return "对话模型鉴权失败，请联系管理员检查 API Key 配置。";
        }
        if (message.contains("402") || message.contains("余额")) {
            return "对话模型账户余额不足，请联系管理员充值后再试。";
        }
        if (message.contains("429") || message.contains("限流")) {
            return "当前咨询人数较多，请稍后再试。";
        }
        if (message.contains("无法连接")) {
            return "无法连接模型服务，请检查网络或模型服务地址配置。";
        }
        return "智能助手暂时不可用，请稍后再试。";
    }
}
