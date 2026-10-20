package com.skillhelper.common.exception;

import com.skillhelper.common.result.ResultCode;
import lombok.Getter;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @create 2026-10-12 11:11
 * @project skill-helper
 * @fileName BizException.java
 */
@Getter
public class BizException extends RuntimeException {

    private final Integer code;

    public BizException(ResultCode rc) {
        super(rc.getMsg());
        this.code = rc.getCode();
    }

    public BizException(Integer code, String msg) {
        super(msg);
        this.code = code;
    }

    public BizException(String msg) {
        super(msg);
        this.code = ResultCode.FAIL.getCode();
    }
}