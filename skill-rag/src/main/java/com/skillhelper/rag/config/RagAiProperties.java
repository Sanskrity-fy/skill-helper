package com.skillhelper.rag.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName RagAiProperties.java
 */

/**
 * AI 相关配置的强类型载体（对应 yml 里的 {@code skillhelper.ai.*}）。
 *
 * 为什么不用 {@code @Value} 一个个注入：
 * 这个模块的配置项有 20 多个，散落在四五个类里用 @Value 注入，
 * 改一个参数名就要全局搜索，而且没有「默认值集中在一处」的可读性。
 * 用 @ConfigurationProperties 绑定成一个对象后，默认值、注释、校验都在一个文件里，
 * IDE 还能对 yml 做自动补全。
 *
 * 这里刻意【不】对 apiKey 加 @NotBlank 之类的校验：
 * 密钥缺失不是「启动失败」级别的错误。整个 RAG 模块还有知识库管理、
 * 切片查看这些不花钱的功能，密钥没配就把服务启不起来，等于让人连排查页面都打不开。
 * 正确做法是启动成功 + 状态接口明确告诉管理员缺哪个密钥。
 */
@Data
@ConfigurationProperties(prefix = "skillhelper.ai")
public class RagAiProperties {

    private Chat chat = new Chat();
    private Embedding embedding = new Embedding();
    private Rag rag = new Rag();

    /** 对话模型（DeepSeek）是否已配置完整 */
    public boolean chatReady() {
        return notBlank(chat.getApiKey()) && notBlank(chat.getBaseUrl()) && notBlank(chat.getModel());
    }

    /** 向量模型是否已配置完整 */
    public boolean embeddingReady() {
        return notBlank(embedding.getApiKey()) && notBlank(embedding.getBaseUrl()) && notBlank(embedding.getModel());
    }

    private static boolean notBlank(String s) {
        return s != null && !s.isBlank();
    }

    /**
     * 对话大模型配置。
     *
     * 这里用「OpenAI 兼容协议」而不是 DeepSeek 专属 SDK：
     * DeepSeek 的 /v1/chat/completions 与 OpenAI 完全一致，写一层通用客户端之后，
     * 想换成通义千问、智谱、本地 Ollama 都只是改 base-url 和 model，Java 代码一行不动。
     */
    @Data
    public static class Chat {
        /** 形如 https://api.deepseek.com/v1，末尾不要带 /chat/completions */
        private String baseUrl = "https://api.deepseek.com/v1";
        private String apiKey = "";
        private String model = "deepseek-chat";
        /** 客服场景要稳：低温让回答贴着知识库，少发散 */
        private Double temperature = 0.3D;
        /** 单次回答长度上限。1200 token 约 800~900 汉字，客服回答够用且能兜住成本 */
        private Integer maxTokens = 1200;
        /** 读超时（秒）。流式输出时这个值要留足，否则长回答会被中途掐断 */
        private Integer timeoutSeconds = 90;
    }

    /**
     * 向量模型配置。
     *
     * 【重要】DeepSeek 没有 embedding 接口，所以这一块必须是另一家服务。
     * 见 application.yml 里列出的候选（硅基流动 bge-m3 / 百炼 text-embedding-v4 /
     * 智谱 embedding-3 / 本地 Ollama bge-m3）。
     */
    @Data
    public static class Embedding {
        /** 形如 https://api.siliconflow.cn/v1，末尾不要带 /embeddings */
        private String baseUrl = "https://api.siliconflow.cn/v1";
        private String apiKey = "";
        private String model = "BAAI/bge-m3";
        /** 必须与模型实际输出维度一致；不一致时向量运算会直接出错 */
        private Integer dimension = 1024;
        /**
         * 一批送多少条文本。
         *
         * 取 10 是为了对齐阿里云百炼 text-embedding-v4 的「单次最多 10 行」限制；
         * 硅基流动 / Ollama 的上限更宽，配大一点只是少发几次请求。
         * 配大了也不会报错——OpenAiCompatibleEmbeddingModel 遇到 400 会自动二分拆批重试。
         */
        private Integer batchSize = 10;
        private Integer timeoutSeconds = 60;
    }

    /** 切分 / 检索 / 知识库装载参数 */
    @Data
    public static class Rag {
        /** 每段目标字符数 */
        private Integer segmentSize = 500;
        /** 相邻片段重叠字符数（需求指定 150） */
        private Integer overlap = 150;
        /** 检索取回的片段条数 */
        private Integer topK = 4;
        /** 余弦相似度阈值，低于它的片段丢弃 */
        private Double minScore = 0.55D;
        /** 拼进提示词的片段正文总字数上限 */
        private Integer maxContextChars = 2600;
        /** 带入多少轮历史对话 */
        private Integer historyRounds = 4;
        /** 启动时若库为空且向量模型就绪，是否自动灌库 */
        private Boolean autoIngest = Boolean.TRUE;
        /** 知识文档目录（classpath: 前缀在打成 jar 之后依然可读） */
        private String docsLocation = "classpath:docs";
        /** 启动时是否强制重建（true 会忽略 md5 缓存，全量重新向量化，费钱，默认关） */
        private Boolean ingestOnStartupForce = Boolean.FALSE;
    }
}
