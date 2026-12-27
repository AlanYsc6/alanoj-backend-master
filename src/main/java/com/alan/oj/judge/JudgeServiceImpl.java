package com.alan.oj.judge;

import static com.alan.oj.judge.strategy.DefaultJudgeStrategy.ACCEPTED;
import static com.alan.oj.judge.strategy.DefaultJudgeStrategy.SYSTEM_ERROR;
import static com.alan.oj.model.enums.QuestionSubmitStatusEnum.RUNNING;
import static com.alan.oj.model.enums.QuestionSubmitStatusEnum.WAITING;

import cn.hutool.json.JSONUtil;
import com.alan.oj.judge.codesandbox.CodeSandbox;
import com.alan.oj.judge.codesandbox.model.ExecuteCodeRequest;
import com.alan.oj.judge.codesandbox.model.ExecuteCodeResponse;
import com.alan.oj.judge.strategy.JudgeContext;
import com.alan.oj.mapper.QuestionMapper;
import com.alan.oj.mapper.QuestionSubmitMapper;
import com.alan.oj.model.dto.question.JudgeCase;
import com.alan.oj.model.dto.question.JudgeConfig;
import com.alan.oj.model.dto.questionsubmit.JudgeInfo;
import com.alan.oj.model.entity.Question;
import com.alan.oj.model.entity.QuestionSubmit;
import com.alan.oj.model.enums.QuestionSubmitStatusEnum;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.client.HttpClientErrorException;

@Service
@RequiredArgsConstructor
@Slf4j
public class JudgeServiceImpl implements JudgeService {
    private final QuestionSubmitMapper submissions;
    private final QuestionMapper questions;
    private final CodeSandbox sandbox;
    private final JudgeManager manager;
    private final TransactionTemplate transactions;

    @Override
    public void doJudge(long id) {
        // 用临时标识区分同一提交的不同执行轮次，超时回收后旧任务不能覆盖新结果。
        String claim = JSONUtil.toJsonStr(Collections.singletonMap("attempt", UUID.randomUUID().toString()));
        int claimed = submissions.update(null, new UpdateWrapper<QuestionSubmit>()
                .eq("id", id).eq("status", WAITING.getValue())
                .set("status", RUNNING.getValue()).set("judgeInfo", claim));
        if (claimed == 0) {
            return;
        }
        QuestionSubmit job = submissions.selectById(id);
        if (job == null) {
            return;
        }
        JudgeInfo result;
        try {
            Question question = questions.selectById(job.getQuestionId());
            if (question == null) {
                throw new IllegalStateException("题目已删除");
            }
            List<JudgeCase> cases = JSONUtil.toList(question.getJudgeCase(), JudgeCase.class);
            JudgeConfig config = JSONUtil.toBean(question.getJudgeConfig(), JudgeConfig.class);
            List<String> inputs = cases.stream().map(JudgeCase::getInput).collect(Collectors.toList());
            ExecuteCodeResponse response = sandbox.execute(
                    new ExecuteCodeRequest(job.getLanguage(), job.getCode(), inputs));
            result = manager.judge(job.getLanguage(), new JudgeContext(cases, config, response));
        } catch (RuntimeException e) {
            String reason = e instanceof HttpClientErrorException
                    ? "HTTP " + ((HttpClientErrorException) e).getRawStatusCode() : e.getClass().getSimpleName();
            log.warn("提交 {} 沙箱调用失败 {}", id, reason);
            result = new JudgeInfo();
            result.setMessage(SYSTEM_ERROR);
        }
        finish(job, claim, result);
    }

    private void finish(QuestionSubmit job, String claim, JudgeInfo info) {
        transactions.executeWithoutResult(tx -> {
            // 先锁题目再写提交。条件更新失败时，回滚本次计数。
            if (ACCEPTED.equals(info.getMessage()) && questions.update(null, new UpdateWrapper<Question>()
                    .eq("id", job.getQuestionId()).setSql("acceptedNum = acceptedNum + 1")) != 1) {
                tx.setRollbackOnly();
                return;
            }
            QuestionSubmitStatusEnum status = SYSTEM_ERROR.equals(info.getMessage())
                    ? QuestionSubmitStatusEnum.FAILED : QuestionSubmitStatusEnum.SUCCEED;
            int changed = submissions.update(null, new UpdateWrapper<QuestionSubmit>()
                    .eq("id", job.getId()).eq("status", RUNNING.getValue()).eq("judgeInfo", claim)
                    .set("status", status.getValue())
                    .set("judgeInfo", JSONUtil.toJsonStr(info)));
            if (changed != 1) {
                tx.setRollbackOnly();
            }
        });
    }
}
