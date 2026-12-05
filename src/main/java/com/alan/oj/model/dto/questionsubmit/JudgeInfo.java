package com.alan.oj.model.dto.questionsubmit;

import lombok.Data;

/**
 * 判题信息（判题服务暂未接入，该对象用于存储 / 展示判题结果）
 */
@Data
public class JudgeInfo {

    /**
     * 程序执行信息
     */
    private String message;

    /**
     * 消耗内存（KB）
     */
    private Long memory;

    /**
     * 消耗时间（ms）
     */
    private Long time;
}
