package com.alan.oj.judge.strategy;

/** JVM 启动耗时由沙箱计入，按实际值与题目限制比较。 */
public class JavaJudgeStrategy extends DefaultJudgeStrategy {
    @Override
    protected String sourceFile() {
        return "Main.java";
    }
}
