package com.alan.oj.judge;

import com.alan.oj.judge.strategy.DefaultJudgeStrategy;
import com.alan.oj.judge.strategy.JavaJudgeStrategy;
import com.alan.oj.judge.strategy.JudgeContext;
import com.alan.oj.judge.strategy.JudgeStrategy;
import com.alan.oj.model.dto.questionsubmit.JudgeInfo;
import org.springframework.stereotype.Component;

@Component
public class JudgeManager {
    private final JudgeStrategy c = new DefaultJudgeStrategy();
    private final JudgeStrategy java = new JavaJudgeStrategy();

    public JudgeInfo judge(String language, JudgeContext context) {
        switch (language) {
            case "c": return c.judge(context);
            case "java": return java.judge(context);
            default: throw new IllegalArgumentException("仅支持 C 和 Java");
        }
    }
}
