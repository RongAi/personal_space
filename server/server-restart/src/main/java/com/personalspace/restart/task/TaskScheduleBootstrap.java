package com.personalspace.restart.task;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/** 应用启动后恢复全部启用任务的调度，保证重启不丢失定时配置。 */
@Component
public class TaskScheduleBootstrap implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(TaskScheduleBootstrap.class);

    private final TaskRepository tasks;
    private final TaskSchedulerService scheduler;

    public TaskScheduleBootstrap(TaskRepository tasks, TaskSchedulerService scheduler) {
        this.tasks = tasks;
        this.scheduler = scheduler;
    }

    @Override
    public void run(ApplicationArguments args) {
        int registered = 0;
        for (ScheduledTask task : tasks.listEnabled()) {
            try {
                scheduler.register(task);
                registered++;
            } catch (Exception ex) {
                log.warn("恢复定时任务失败：id={} cron={}", task.id(), task.cron(), ex);
            }
        }
        log.info("定时任务调度恢复完成：{} 个", registered);
    }
}
