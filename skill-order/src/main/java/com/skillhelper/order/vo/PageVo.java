package com.skillhelper.order.vo;

import lombok.Data;

import java.util.List;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName PageVo.java
 */
/**
 * 通用分页出参（与 skill-user / skill-service 的同名类结构一致）。
 *
 * skill-common 里没有上提这个类，各服务各持一份：
 * 它只是个返回壳子，上提反而让所有服务被迫跟着改。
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
