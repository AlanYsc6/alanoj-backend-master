package com.alan.oj;

import com.alan.oj.judge.JudgeManager;
import com.alan.oj.judge.codesandbox.model.ExecuteCodeResponse;
import com.alan.oj.judge.strategy.JudgeContext;
import com.alan.oj.model.dto.question.JudgeCase;
import com.alan.oj.model.dto.question.JudgeConfig;
import com.alan.oj.model.dto.questionsubmit.JudgeInfo;
import java.util.Collections;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.*;

class JudgeTest {
    private final JudgeManager manager = new JudgeManager();
    private final ExecuteCodeResponse response = new ExecuteCodeResponse();
    private final JudgeCase sample = new JudgeCase();
    private final JudgeConfig config = new JudgeConfig();
    private final JudgeContext context = new JudgeContext(Collections.singletonList(sample), config, response);

    @BeforeEach
    void prepare() {
        sample.setInput("");
        sample.setOutput("hello \r\nworld\r\n");
        config.setMemoryLimit(1024L);
        config.setTimeLimit(100L);
        response.setOutputList(Collections.singletonList("hello \nworld"));
        response.setStatus(1);
        response.setJudgeInfo(new JudgeInfo());
    }

    @Test
    void comparesOneFinalLineEndingOnly() {
        JudgeInfo result = manager.judge("c", context);
        assertEquals("Accepted", result.getMessage());
        assertNull(result.getMemory());
        assertNull(result.getTime());
        sample.setOutput("hello \nworld\n\n");
        assertEquals("Wrong Answer", manager.judge("c", context).getMessage());
        sample.setOutput("hello\nworld");
        assertEquals("Wrong Answer", manager.judge("c", context).getMessage());
    }

    @Test
    void noArtificialJavaDiscount() {
        response.getJudgeInfo().setTime(101L);
        assertEquals("Time Limit Exceeded", manager.judge("java", context).getMessage());
        response.getJudgeInfo().setTime(100L);
        response.getJudgeInfo().setMemory(1025L);
        assertEquals("Memory Limit Exceeded", manager.judge("java", context).getMessage());
        response.getJudgeInfo().setMemory(1024L);
        assertEquals("Accepted", manager.judge("java", context).getMessage());
    }

    @ParameterizedTest
    @CsvSource({"运行错误：private,Runtime Error", "运行超时,Time Limit Exceeded",
            "编译错误,Compile Error", "编译超时,Compile Error", "输出超限,Output Limit Exceeded"})
    void errorsTakePrecedenceOverPartialOutput(String message, String expected) {
        response.setOutputList(Collections.emptyList());
        response.setStatus(3);
        response.setMessage(message);
        JudgeInfo info = manager.judge("c", context);
        assertEquals(expected, info.getMessage());
        assertFalse(info.toString().contains("private"));
    }

    @Test
    void rejectsInconsistentResponsesAndOtherLanguages() {
        response.setOutputList(Collections.emptyList());
        assertEquals("System Error", manager.judge("java", context).getMessage());
        response.setStatus(2);
        assertEquals("System Error", manager.judge("c", context).getMessage());
        assertThrows(IllegalArgumentException.class, () -> manager.judge("cpp", context));
    }
}
