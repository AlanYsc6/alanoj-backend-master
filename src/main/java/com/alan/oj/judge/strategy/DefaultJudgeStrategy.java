package com.alan.oj.judge.strategy;

import com.alan.oj.judge.codesandbox.model.ExecuteCodeResponse;
import com.alan.oj.model.dto.questionsubmit.JudgeInfo;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class DefaultJudgeStrategy implements JudgeStrategy {
    public static final String ACCEPTED = "Accepted";
    public static final String SYSTEM_ERROR = "System Error";

    @Override
    public JudgeInfo judge(JudgeContext context) {
        ExecuteCodeResponse response = context.getResponse();
        JudgeInfo result = new JudgeInfo();
        result.setMessage(SYSTEM_ERROR);
        if (response == null || response.getStatus() == null) {
            return result;
        }
        JudgeInfo stats = response.getJudgeInfo();
        if (stats != null) {
            result.setTime(stats.getTime());
            result.setMemory(stats.getMemory());
        }
        if (response.getStatus() == 3) {
            String reason = response.getMessage();
            if (reason == null) {
                return result;
            }
            if (reason.startsWith("编译")) {
                result.setMessage("Compile Error");
                result.setDetail(compileDetail(reason));
            } else if (reason.startsWith("运行错误")) {
                result.setMessage("Runtime Error");
            } else if ("运行超时".equals(reason)) {
                result.setMessage("Time Limit Exceeded");
            } else if ("输出超限".equals(reason)) {
                result.setMessage("Output Limit Exceeded");
            }
        } else if (response.getStatus() == 1 && stats != null) {
            result.setMessage(compare(context, stats));
        }
        return result;
    }

    private String compare(JudgeContext context, JudgeInfo stats) {
        if (stats.getTime() != null && stats.getTime() > context.getConfig().getTimeLimit()) {
            return "Time Limit Exceeded";
        }
        if (stats.getMemory() != null && stats.getMemory() > context.getConfig().getMemoryLimit()) {
            return "Memory Limit Exceeded";
        }
        List<String> outputs = context.getResponse().getOutputList();
        if (outputs == null || outputs.size() != context.getCases().size() || outputs.isEmpty()) {
            return SYSTEM_ERROR;
        }
        for (int i = 0; i < outputs.size(); i++) {
            // 沙箱已去掉实际输出的最后一个换行，不能再去一次。
            String expected = context.getCases().get(i).getOutput().replace("\r\n", "\n").replaceFirst("\n\\z", "");
            if (!expected.equals(outputs.get(i))) {
                return "Wrong Answer";
            }
        }
        return ACCEPTED;
    }

    protected String sourceFile() {
        return "main.c";
    }

    // 只取本次源码的首个编译诊断；不展示运行时 stderr 或内部路径。
    private String compileDetail(String reason) {
        Pattern line = Pattern.compile(Pattern.quote(sourceFile()) + ":(\\d+)(?::\\d+)?: (?:fatal )?error: ([^\\r\\n]+)");
        Matcher match = line.matcher(reason);
        if (!match.find()) {
            if ("编译超时".equals(reason) || "编译输出超限".equals(reason)) {
                return reason;
            }
            return "请检查语法和程序入口";
        }
        String text = match.group(2).replaceAll("(?:[A-Za-z]:)?[/\\\\][^\\s]*", "[路径]");
        return "第 " + match.group(1) + " 行：" + text.substring(0, Math.min(300, text.length()));
    }
}
