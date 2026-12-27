package com.alan.oj.judge.strategy;

import com.alan.oj.judge.codesandbox.model.ExecuteCodeResponse;
import com.alan.oj.model.dto.question.JudgeCase;
import com.alan.oj.model.dto.question.JudgeConfig;
import java.util.List;
import lombok.Value;

@Value
public class JudgeContext {
    List<JudgeCase> cases;
    JudgeConfig config;
    ExecuteCodeResponse response;
}
