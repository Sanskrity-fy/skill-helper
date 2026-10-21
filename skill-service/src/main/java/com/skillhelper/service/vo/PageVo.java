package com.skillhelper.service.vo;

import lombok.Data;

import java.util.List;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @create 2026-10-13 10:23
 * @project skill-helper
 * @fileName PageVo.java
 */
/**
 * 通用分页出参。
 *
 * 说明：skill-common 里没有放这个类，各服务各自持有一份（skill-user 的 PageVo 在
 * com.skillhelper.user.vo 下）。等出现第三处需求时，再考虑上提到 skill-common，
 * 现在提前上提反而会让 skill-user 被动改动。
 */
@Data
public class PageVo<T> {
    /*当前页数据*/
    private List<T> records;

    /*总条数*/
    private Long total;

    /*当前页码*/
    private Long pageNum;

    /*每页条数*/
    private Long pageSize;
}
