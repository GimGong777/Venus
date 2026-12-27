package io.venus.execution.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.stereotype.Component;

/** 定时领取 PENDING 任务并提交到单线程执行池（详细设计 8.2）。 */
@Slf4j
@Component
public class TaskDispatcher {

    private final ThreadPoolTaskExecutor execTaskExecutor;
    private final ExecTaskService execTaskService;
    private final TaskRunner taskRunner;

    public TaskDispatcher(@Qualifier("execTaskExecutor") ThreadPoolTaskExecutor execTaskExecutor,
                          ExecTaskService execTaskService, TaskRunner taskRunner) {
        this.execTaskExecutor = execTaskExecutor;
        this.execTaskService = execTaskService;
        this.taskRunner = taskRunner;
    }

    @Scheduled(fixedDelayString = "${venus.execution.dispatcher-interval:2000}")
    public void dispatch() {
        // 执行线程忙时不领取，保证任务串行
        if (execTaskExecutor.getActiveCount() > 0) {
            return;
        }
        try {
            String taskId = execTaskService.claimNextTask();
            if (taskId != null) {
                execTaskExecutor.execute(() -> taskRunner.run(taskId));
            }
        } catch (Exception e) {
            log.error("任务调度失败", e);
        }
    }
}
