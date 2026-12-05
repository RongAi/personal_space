package com.personalspace.restart.web;

import com.personalspace.restart.rbac.RequirePermission;
import com.personalspace.restart.service.ActorFactory;
import com.personalspace.restart.task.TaskModule;
import com.personalspace.restart.task.TaskModuleInput;
import com.personalspace.restart.task.TaskService;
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

/** 业务模块管理接口（管理员）。 */
@RestController
@RequestMapping("/api/restart/admin/modules")
public class TaskModuleController {

    private final TaskService tasks;
    private final ActorFactory actors;

    public TaskModuleController(TaskService tasks, ActorFactory actors) {
        this.tasks = tasks;
        this.actors = actors;
    }

    @GetMapping
    @RequirePermission("rp-portal:module:read")
    public List<TaskModule> list(@AuthenticationPrincipal Jwt jwt,
                                 @RequestParam(required = false) String q,
                                 @RequestParam(required = false) Boolean enabled) {
        actors.member(jwt);
        return tasks.listModules(q, enabled);
    }

    @PostMapping
    @RequirePermission("rp-portal:module:create")
    public ResponseEntity<TaskModule> create(@AuthenticationPrincipal Jwt jwt,
                                             @RequestBody TaskModuleInput input) {
        TaskModule created = tasks.createModule(actors.member(jwt), input);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @PutMapping("/{id}")
    @RequirePermission("rp-portal:module:update")
    public TaskModule update(@AuthenticationPrincipal Jwt jwt,
                             @PathVariable long id,
                             @RequestParam long version,
                             @RequestBody TaskModuleInput input) {
        return tasks.updateModule(actors.member(jwt), id, version, input);
    }

    @DeleteMapping("/{id}")
    @RequirePermission("rp-portal:module:delete")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal Jwt jwt,
                       @PathVariable long id,
                       @RequestParam long version) {
        tasks.deleteModule(actors.member(jwt), id, version);
    }
}
