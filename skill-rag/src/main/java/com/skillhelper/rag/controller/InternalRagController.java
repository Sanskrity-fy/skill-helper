package com.skillhelper.rag.controller;

import com.skillhelper.common.result.Result;
import com.skillhelper.rag.service.AiChatService;
import com.skillhelper.rag.service.AiHealthService;
import com.skillhelper.rag.service.RagIngestService;
import com.skillhelper.rag.vo.AiModelTestVo;
import com.skillhelper.rag.vo.AiStatusVo;
import com.skillhelper.rag.vo.IngestResultVo;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName InternalRagController.java
 */

/**
 * 内部接口：给脚本 / 部署流程做知识库初始化，不经过网关、不需要登录。
 *
 * 为什么要有它（管理端不是已经有 /rag/admin/ingest 了吗）：
 *   管理端接口要求「有 ai:manage 权限的登录用户」，而部署脚本、CI、首次初始化
 *   根本没有登录态。让脚本去模拟登录既麻烦又要把管理员密码写进脚本，风险更大。
 *
 * 安全性靠什么保证（和项目里其它 /internal/** 一致）：
 *   1) 网关只路由 /user/、/service/、/order/、/pay/、/rag/，【没有】/internal/ 的路由，
 *      所以外部请求打不进来；
 *   2) 服务只监听 127.0.0.1，只有同机进程能访问。
 *   这两条缺一不可，所以本类绝对不能挪到 /rag 下面。
 */
@Slf4j
@RestController
@RequestMapping("/internal/rag")
public class InternalRagController {

    @Resource
    private RagIngestService ingestService;

    @Resource
    private AiChatService chatService;

    @Resource
    private AiHealthService healthService;

    /** 重建知识库（供部署脚本调用），force=true 时全量重算 */
    @PostMapping("/ingest")
    public Result<List<IngestResultVo>> ingest(
            @RequestParam(value = "force", defaultValue = "false") boolean force) {
        log.info("内部接口触发知识库重建: force={}", force);
        return Result.success(ingestService.ingestAll(force));
    }

    /** 状态查询（供部署脚本做健康检查：模型是否就绪、切片是否已灌入） */
    @GetMapping("/status")
    public Result<AiStatusVo> status() {
        return Result.success(chatService.status());
    }

    /**
     * 模型连通性自检：真的给对话模型和向量模型各发一次最小请求。
     *
     * 配置阶段最有用的一条命令：
     *   curl http://127.0.0.1:8084/internal/rag/test
     * 它会明确回答「密钥不对 / 模型名不对 / base-url 与密钥不是同一家 / 余额不足 / 网络不通」，
     * 而不是只给一句「智能助手暂时不可用」。成本不到一分钱。
     */
    @GetMapping("/test")
    public Result<AiModelTestVo> test() {
        return Result.success(healthService.test());
    }
}
