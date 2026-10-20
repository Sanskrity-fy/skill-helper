package com.skillhelper.common.exception;

import com.skillhelper.common.result.Result;
import com.skillhelper.common.result.ResultCode;
import com.skillhelper.common.utils.ResultUtil;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @create 2026-10-12 11:13
 * @project skill-helper
 * @fileName GlobalExceptionHandler.java
 */
/**
 * 全局异常处理器
 *
 * 注意：本类位于 com.skillhelper.common.exception，不在各业务服务的启动类包（如
 * com.skillhelper.user）之下，默认的 @SpringBootApplication 组件扫描扫不到它。
 * 因此必须由 GlobalExceptionHandlerAutoConfiguration 通过自动配置注册，
 * 否则所有 BizException 都会穿透到容器，被 Spring Boot 兜底成 HTTP 500。
 *
 * 处理原则：客户端错误（参数缺失、格式错误、类型不匹配、唯一键冲突）
 * 一律返回明确的业务码，不落到兜底的「操作失败」——
 * 否则前端只知道失败，不知道自己要改什么。
 */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    /** 业务异常：属于预期内的流程分支（如手机号重复），只记 warn，不打印堆栈 */
    @ExceptionHandler(BizException.class)
    public Result<Void> handleBiz(BizException e) {
        log.warn("业务异常拦截: code={}, msg={}", e.getCode(), e.getMessage());
        return ResultUtil.fail(e.getCode(), e.getMessage());
    }

    /** @Valid 参数校验失败 */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public Result<Void> handleValid(MethodArgumentNotValidException e) {
        String msg = e.getBindingResult().getFieldError() != null
                ? e.getBindingResult().getFieldError().getDefaultMessage()
                : ResultCode.PARAM_ERROR.getMsg();
        log.warn("参数校验失败: {}", msg);
        return ResultUtil.fail(ResultCode.PARAM_ERROR.getCode(), msg);
    }

    /** 缺少必填请求参数，如 ?pageNum= 没传 */
    @ExceptionHandler(MissingServletRequestParameterException.class)
    public Result<Void> handleMissingParam(MissingServletRequestParameterException e) {
        String msg = "缺少必填参数: " + e.getParameterName();
        log.warn("{}", msg);
        return ResultUtil.fail(ResultCode.PARAM_ERROR.getCode(), msg);
    }

    /**
     * 缺少 multipart 分片，典型场景是上传接口没带 file。
     * 这类请求在进入 Controller 方法体之前就失败了，
     * 不单独处理就会落到兜底变成「操作失败」，让人误以为服务出故障。
     */
    @ExceptionHandler(MissingServletRequestPartException.class)
    public Result<Void> handleMissingPart(MissingServletRequestPartException e) {
        String msg = "缺少上传内容: " + e.getRequestPartName();
        log.warn("{}", msg);
        return ResultUtil.fail(ResultCode.PARAM_ERROR.getCode(), msg);
    }

    /** 请求体不是合法 JSON，或字段类型对不上 */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public Result<Void> handleNotReadable(HttpMessageNotReadableException e) {
        log.warn("请求体解析失败: {}", e.getMessage());
        return ResultUtil.fail(ResultCode.PARAM_ERROR.getCode(), "请求体格式错误");
    }

    /** 路径变量/查询参数类型不匹配，如 GET /user/abc */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public Result<Void> handleTypeMismatch(MethodArgumentTypeMismatchException e) {
        String msg = "参数类型不匹配: " + e.getName();
        log.warn("{}", msg);
        return ResultUtil.fail(ResultCode.PARAM_ERROR.getCode(), msg);
    }

    /**
     * 数据库唯一键冲突。
     * 应用层的「先查再插」不是原子操作，并发下仍可能撞唯一索引；
     * 另外 @TableLogic 生效后，已注销用户的手机号会通过应用层查重、
     * 却仍可能撞上 t_user.phone 的唯一索引。给明确业务码而非「操作失败」。
     */
    @ExceptionHandler(DuplicateKeyException.class)
    public Result<Void> handleDuplicateKey(DuplicateKeyException e) {
        log.warn("唯一键冲突: {}", e.getMostSpecificCause().getMessage());
        return ResultUtil.fail(ResultCode.DUPLICATE_KEY);
    }

    /** 兜底：非预期异常，必须记录完整堆栈，便于线上排查 */
    @ExceptionHandler(Exception.class)
    public Result<Void> handleAll(Exception e) {
        log.error("系统异常，未捕获的异常: type={}", e.getClass().getName(), e);
        return ResultUtil.fail(ResultCode.FAIL);
    }
}
