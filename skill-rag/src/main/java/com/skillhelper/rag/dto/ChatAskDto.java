package com.skillhelper.rag.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName ChatAskDto.java
 */

/** 提问请求体。 */
@Data
public class ChatAskDto {

    /**
     * 会话 id。为空表示「新建一个会话」——
     * 首次打开面板时前端不传，服务端建好后随第一个 SSE 事件返回给前端。
     */
    private String sessionId;

    @NotBlank(message = "问题不能为空")
    @Size(max = 1000, message = "问题太长了，请控制在 1000 字以内")
    private String question;

    /**
     * 前端「当前视角」的角色码，可选。
     *
     * 手里有多个角色的人（比如既是服务商又是管理员）在面板上可以切换视角。
     * 服务端会拿它和真实角色做交集校验：不在自己角色里的值会被忽略，
     * 所以这个字段只是「偏好」，不是「权限声明」，伪造它拿不到任何额外信息。
     */
    private String roleCode;
}
