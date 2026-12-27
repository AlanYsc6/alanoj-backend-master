package com.alan.oj.judge.codesandbox;

import com.alan.oj.judge.codesandbox.model.ExecuteCodeRequest;
import com.alan.oj.judge.codesandbox.model.ExecuteCodeResponse;

public interface CodeSandbox {
    ExecuteCodeResponse execute(ExecuteCodeRequest request);
}
