package com.personalspace.restart.task;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;
import org.springframework.scheduling.support.CronTrigger;
import org.springframework.stereotype.Service;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ScheduledFuture;

/**
 * 动态调度服务：任务新增、修改、启停后立即重新注册；删除时取消。
 *
 * <p>使用单一线程池调度器，每个任务持有独立 future，因此单个任务执行异常不会影响其他任务。</p>
 */
@Service
public class TaskSchedulerService {

    private static final Logger log = LoggerFactory.getLogger(TaskSchedulerService.class);

    private final ThreadPoolTaskScheduler scheduler;
    private final TaskExecutionService execution;
    private final Map<Long, ScheduledFuture<?>> futures = new ConcurrentHashMap<>();

    public TaskSchedulerService(ThreadPoolTaskScheduler scheduler, TaskExecutionService execution) {
        this.scheduler = scheduler;
        this.execution = execution;
    }

    /** 注册或覆盖单个任务；停用任务会被取消。 */
    public void register(ScheduledTask task) {
        unregister(task.id());
        if (task.status() != TaskStatus.ENABLED) {
            return;
        }
        CronTrigger trigger = new CronTrigger(task.cron());
        ScheduledFuture<?> future = scheduler.schedule(
                () -> runSafely(task.id()), trigger);
        if (future != null) {
            futures.put(task.id(), future);
        }
    }

    public void unregister(long taskId) {
        ScheduledFuture<?> future = futures.remove(taskId);
        if (future != null) {
            future.cancel(false);
        }
    }

    public boolean isScheduled(long taskId) {
        return futures.containsKey(taskId);
    }

    public int scheduledCount() {
        return futures.size();
    }

    public void shutdown() {
        futures.values().forEach(future -> future.cancel(false));
        futures.clear();
    }

    private void runSafely(long taskId) {
        try {
            execution.run(taskId, "SCHEDULE");
        } catch (Exception ex) {
            // 执行器内部已记录失败日志；这里兜底避免线程终止
            log.error("定时任务调度执行异常：id={}", taskId, ex);
        }
    }
}
