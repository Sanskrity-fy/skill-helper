package com.skillhelper.common.utils;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @create 2026-10-12 11:08
 * @project skill-helper
 * @fileName ResultUtil.java
 */

import com.skillhelper.common.result.Result;
import com.skillhelper.common.result.ResultCode;

/**
 * 对 Result 的补充封装
 */
public class ResultUtil {

    public static <T> Result<T> success(T data) {
        return Result.success(data);
    }

    public static <T> Result<T> success() {
        return Result.success();
    }

    public static <T> Result<T> fail(ResultCode rc) {
        return Result.fail(rc.getCode(), rc.getMsg());
    }

    public static <T> Result<T> fail(Integer code, String msg) {
        return Result.fail(code, msg);
    }
}