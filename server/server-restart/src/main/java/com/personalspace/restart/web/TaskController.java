package com.personalspace.restart.web;

import com.personalspace.restart.content.Page;
import com.personalspace.restart.content.PageQuery;
import com.personalspace.restart.rbac.RequirePermission;
import com.personalspace.restart.service.ActorFactory;
import com.personalspace.restart.task.ScheduledTask;
import com.personalspace.restart.task.TaskExecutionService;
import com.personalspace.restart.task.TaskInput;
import com.personalspace.restart.task.TaskLog;
import com.personalspace.restart.task.TaskService;
import com.personalspace.restart.task.TaskStatus;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/** 定时任务管理接口（管理员）。 */
@RestController
@RequestMapping("/api/restart/admin/tasks")
public class TaskController {

    private final TaskService tasks;
    private final ActorFactory actors;

    public TaskController(TaskService tasks, ActorFactory actors) {
        this.tasks = tasks;
        this.actors = actors;
    }

    @GetMapping
    @RequirePermission("rp-portal:task:read")
    public Page<ScheduledTask> list(@AuthenticationPrincipal Jwt jwt,
                                    @RequestParam(required = false) String q,
                                    @RequestParam(required = false) String status,
                                    @RequestParam(required = false) Long moduleId,
                                    @RequestParam(defaultValue = "1") int page,
                                    @RequestParam(defaultValue = "20") int size) {
        actors.member(jwt);
        TaskStatus parsed = status == null || status.isBlank() ? null : TaskStatus.parse(status);
        return tasks.listTasks(q, parsed, moduleId, PageQuery.of(page, size, q));
    }

    @GetMapping("/options")
    @RequirePermission("rp-portal:task:read")
    public Map<String, Object> options(@AuthenticationPrincipal Jwt jwt) {
        actors.member(jwt);
        return tasks.options();
    }

    @GetMapping("/{id}")
    @RequirePermission("rp-portal:task:read")
    public TaskService.TaskDetail detail(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
        actors.member(jwt);
        return tasks.detail(id);
    }

    @GetMapping("/{id}/logs")
    @RequirePermission("rp-portal:task:read")
    public List<TaskLog> logs(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
        actors.member(jwt);
        return tasks.detail(id).logs();
    }

    @PostMapping
    @RequirePermission("rp-portal:task:create")
    public ResponseEntity<ScheduledTask> create(@AuthenticationPrincipal Jwt jwt,
                                                @RequestBody TaskInput input) {
        ScheduledTask created = tasks.createTask(actors.member(jwt), input);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @PutMapping("/{id}")
    @RequirePermission("rp-portal:task:update")
    public ScheduledTask update(@AuthenticationPrincipal Jwt jwt,
                                @PathVariable long id,
                                @RequestBody TaskInput input) {
        long version = input.version() == null ? -1 : input.version();
        return tasks.updateTask(actors.member(jwt), id, version, input);
    }

    @DeleteMapping("/{id}")
    @RequirePermission("rp-portal:task:delete")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal Jwt jwt,
                       @PathVariable long id,
                       @RequestParam long version) {
        tasks.deleteTask(actors.member(jwt), id, version);
    }

    @PostMapping("/{id}/run")
    @RequirePermission("rp-portal:task:run")
    public TaskExecutionService.ExecutionResult run(@AuthenticationPrincipal Jwt jwt,
                                                    @PathVariable long id) {
        return tasks.runNow(actors.member(jwt), id);
    }

    @PostMapping("/rebalance")
    @RequirePermission("rp-portal:task:run")
    public TaskService.RebalanceResult rebalance(@AuthenticationPrincipal Jwt jwt) {
        return tasks.rebalance(actors.member(jwt));
    }
}
