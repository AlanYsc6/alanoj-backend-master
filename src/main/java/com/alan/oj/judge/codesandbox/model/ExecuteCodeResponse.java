package com.alan.oj.judge.codesandbox.model;

import com.alan.oj.model.dto.questionsubmit.JudgeInfo;
import java.util.List;
import lombok.Data;

@Data
public class ExecuteCodeResponse {
    private Integer status;
    private List<String> outputList;
    private String message;
    private JudgeInfo judgeInfo;
}
