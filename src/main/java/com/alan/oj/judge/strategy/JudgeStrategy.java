package com.alan.oj.judge.strategy;

import com.alan.oj.model.dto.questionsubmit.JudgeInfo;

public interface JudgeStrategy {
    JudgeInfo judge(JudgeContext context);
}
