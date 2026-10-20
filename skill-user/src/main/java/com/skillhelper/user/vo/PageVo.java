package com.skillhelper.user.vo;

import lombok.Data;

import java.util.List;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @create 2026-10-09 16:36
 * @project skill-helper
 * @fileName PageVo.java
 */
@Data
public class PageVo<T> {
    private List<T> records;
    private Long total;
    private Long pageNum;
    private Long pageSize;
}
