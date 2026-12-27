package com.alan.oj.judge;

import static com.alan.oj.model.enums.QuestionSubmitStatusEnum.RUNNING;
import static com.alan.oj.model.enums.QuestionSubmitStatusEnum.WAITING;

import com.alan.oj.mapper.QuestionSubmitMapper;
import com.alan.oj.model.entity.QuestionSubmit;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import javax.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
@Slf4j
public class JudgeDispatcher {
    @Resource
    private ThreadPoolTaskExecutor judgeExecutor;
    @Resource
    private QuestionSubmitMapper submissions;
    @Resource
    private JudgeService judgeService;

    private final Set<Long> pending = ConcurrentHashMap.newKeySet();
    private volatile boolean ready;

    @EventListener(ApplicationReadyEvent.class)
    public void start() {
        // 单实例部署，启动时接管上一次未完成的任务。
        recover(false);
        ready = true;
        dispatch();
    }

    @TransactionalEventListener
    public void onSubmission(SubmissionCreated event) {
        if (ready) {
            enqueue(event.getId());
        }
    }

    @Scheduled(fixedDelay = 30000)
    public void recoverExpired() {
        if (ready) {
            recover(true);
        }
    }

    private void recover(boolean expiredOnly) {
        int count = submissions.update(null, new UpdateWrapper<QuestionSubmit>()
                .eq("status", RUNNING.getValue()).apply(expiredOnly, "updateTime < DATE_SUB(NOW(), INTERVAL 4 MINUTE)")
                .set("status", WAITING.getValue()).set("judgeInfo", "{}"));
        if (count > 0) {
            log.warn("恢复 {} 个未完成的判题任务", count);
        }
    }

    @Scheduled(fixedDelay = 2000)
    public void dispatch() {
        if (!ready || pending.size() >= 10) {
            return;
        }
        for (QuestionSubmit job : submissions.selectList(new QueryWrapper<QuestionSubmit>()
                .select("id").eq("status", WAITING.getValue()).orderByAsc("id").last("LIMIT 10"))) {
            if (!enqueue(job.getId())) {
                break;
            }
        }
    }

    private boolean enqueue(long id) {
        if (!pending.add(id)) {
            return true;
        }
        try {
            judgeExecutor.execute(() -> {
                try {
                    judgeService.doJudge(id);
                } catch (RuntimeException e) {
                    log.error("判题提交 {} 处理失败，等待回收 {}", id, e.getClass().getSimpleName());
                } finally {
                    pending.remove(id);
                }
            });
            return true;
        } catch (TaskRejectedException full) {
            pending.remove(id);
            return false; // 记录仍在 MySQL 等待队列中
        }
    }
}
