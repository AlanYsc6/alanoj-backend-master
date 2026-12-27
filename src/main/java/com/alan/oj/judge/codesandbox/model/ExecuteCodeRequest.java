package com.alan.oj.judge.codesandbox.model;

import java.util.List;
import lombok.Value;

@Value
public class ExecuteCodeRequest {
    String language;
    String code;
    List<String> inputList;
}
