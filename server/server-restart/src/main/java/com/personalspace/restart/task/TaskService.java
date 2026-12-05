package com.personalspace.restart.task;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.personalspace.restart.content.Page;
import com.personalspace.restart.content.PageQuery;
import com.personalspace.restart.error.ApiException;
import com.personalspace.restart.rbac.AppDirectory;
import com.personalspace.restart.service.Actor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * 模块与定时任务管理服务。
 *
 * <p>写入前统一校验；任务创建/修改时按模块预设规则自动分批归属，并立即刷新调度器，
 * 保证模块展示与调度状态实时一致。</p>
 */
@Service
public class TaskService {

    private static final Pattern MODULE_CODE = Pattern.compile("^[a-z][a-z0-9_-]{1,31}$");
    private static final Pattern APP_CODE = Pattern.compile("^[a-z0-9][a-z0-9-]{0,31}$");
    private static final Pattern TASK_TYPE = Pattern.compile("^[A-Z][A-Z0-9_]{1,31}$");
    private static final Pattern COLOR = Pattern.compile("^#[0-9a-fA-F]{6}$");
    private static final Set<String> MODULE_TYPES = Set.of("BUSINESS", "TASK", "EXTENSION");

    private final TaskModuleRepository modules;
    private final TaskRepository tasks;
    private final TaskExecutionService execution;
    private final TaskSchedulerService scheduler;
    private final AppDirectory apps;
    private final AdminAuditRepository audit;
    private final ObjectMapper mapper;
    private final int batchSize;

    public TaskService(TaskModuleRepository modules, TaskRepository tasks,
                       TaskExecutionService execution, TaskSchedulerService scheduler,
                       AppDirectory apps, AdminAuditRepository audit, ObjectMapper mapper,
                       @Value("${restart.task.batch-size:10}") int batchSize) {
        this.modules = modules;
        this.tasks = tasks;
        this.execution = execution;
        this.scheduler = scheduler;
        this.apps = apps;
        this.audit = audit;
        this.mapper = mapper;
        this.batchSize = Math.max(1, batchSize);
    }

    public record TaskDetail(ScheduledTask task, List<TaskLog> logs) {
    }

    public record RebalanceResult(int total, int moved) {
    }

    // ------------------------------------------------------------------ 模块

    public List<TaskModule> listModules(String q, Boolean enabled) {
        return modules.list(q, enabled);
    }

    @Transactional
    public TaskModule createModule(Actor actor, TaskModuleInput input) {
        requireMember(actor);
        TaskModuleInput normalized = normalizeModule(input);
        long id = modules.create(normalized);
        TaskModule created = modules.findById(id)
                .orElseThrow(() -> ApiException.notFound("模块创建后读取失败"));
        apps.syncModulePermissions(actor.subject(), created.appCode(), created.code(), created.name());
        audit.record(actor, "module_create", "module", String.valueOf(id),
                Map.of("code", created.code(), "appCode", created.appCode()));
        return created;
    }

    @Transactional
    public TaskModule updateModule(Actor actor, long id, long version, TaskModuleInput input) {
        requireMember(actor);
        modules.findById(id).orElseThrow(() -> ApiException.notFound("模块不存在"));
        TaskModuleInput normalized = normalizeModule(input);
        int updated = modules.update(id, version, normalized);
        if (updated != 1) {
            throw ApiException.statusConflict("模块配置已变化，请刷新后重试");
        }
        TaskModule refreshed = modules.findById(id)
                .orElseThrow(() -> ApiException.notFound("模块不存在"));
        apps.syncModulePermissions(actor.subject(), refreshed.appCode(), refreshed.code(), refreshed.name());
        audit.record(actor, "module_update", "module", String.valueOf(id),
                Map.of("code", refreshed.code(), "appCode", refreshed.appCode()));
        return refreshed;
    }

    @Transactional
    public void deleteModule(Actor actor, long id, long version) {
        requireMember(actor);
        modules.findById(id).orElseThrow(() -> ApiException.notFound("模块不存在"));
        long count = modules.countTasks(id);
        if (count > 0) {
            throw ApiException.statusConflict("模块下仍有 " + count + " 个任务，请先迁移或删除任务");
        }
        if (modules.delete(id, version) != 1) {
            throw ApiException.statusConflict("模块配置已变化，请刷新后重试");
        }
        audit.record(actor, "module_delete", "module", String.valueOf(id), Map.of());
    }

    // ------------------------------------------------------------------ 任务

    public Page<ScheduledTask> listTasks(String q, TaskStatus status, Long moduleId, PageQuery page) {
        return tasks.list(q, status, moduleId, page);
    }

    public TaskDetail detail(long id) {
        ScheduledTask task = tasks.findById(id)
                .orElseThrow(() -> ApiException.notFound("定时任务不存在"));
        return new TaskDetail(task, tasks.logs(id, 20));
    }

    @Transactional
    public ScheduledTask createTask(Actor actor, TaskInput input) {
        requireMember(actor);
        TaskInput normalized = normalizeTask(input);
        TaskStatus status = TaskStatus.parse(normalized.status());
        TaskAssignmentPolicy.Assignment assignment = assign(
                normalized.name(), normalized.description(), normalized.taskType(), input.moduleId());
        String nextRunAt = status == TaskStatus.ENABLED ? TaskCron.nextRun(normalized.cron()) : null;
        long id = tasks.create(normalized, status, assignment.moduleId(), assignment.mode(),
                assignment.batchNo(), nextRunAt, actor.subject());
        ScheduledTask created = tasks.findById(id).orElseThrow(() -> ApiException.notFound("任务创建后读取失败"));
        scheduler.register(created);
        return created;
    }

    @Transactional
    public ScheduledTask updateTask(Actor actor, long id, long version, TaskInput input) {
        requireMember(actor);
        tasks.findById(id).orElseThrow(() -> ApiException.notFound("定时任务不存在"));
        TaskInput normalized = normalizeTask(input);
        TaskStatus status = TaskStatus.parse(normalized.status());
        TaskAssignmentPolicy.Assignment assignment = assign(
                normalized.name(), normalized.description(), normalized.taskType(), input.moduleId());
        String nextRunAt = status == TaskStatus.ENABLED ? TaskCron.nextRun(normalized.cron()) : null;
        int updated = tasks.update(id, version, normalized, status, assignment.moduleId(),
                assignment.mode(), assignment.batchNo(), nextRunAt);
        if (updated != 1) {
            throw ApiException.statusConflict("任务配置已变化，请刷新后重试");
        }
        ScheduledTask refreshed = tasks.findById(id).orElseThrow(() -> ApiException.notFound("定时任务不存在"));
        scheduler.register(refreshed);
        return refreshed;
    }

    @Transactional
    public void deleteTask(Actor actor, long id, long version) {
        requireMember(actor);
        tasks.findById(id).orElseThrow(() -> ApiException.notFound("定时任务不存在"));
        if (tasks.delete(id, version) != 1) {
            throw ApiException.statusConflict("任务配置已变化，请刷新后重试");
        }
        scheduler.unregister(id);
    }

    public TaskExecutionService.ExecutionResult runNow(Actor actor, long id) {
        requireMember(actor);
        return execution.run(id, "MANUAL");
    }

    /** 按规则对全部自动归属任务重新分批，返回总任务数与发生迁移的任务数。 */
    @Transactional
    public RebalanceResult rebalance(Actor actor) {
        requireMember(actor);
        List<ScheduledTask> autoTasks = tasks.listAuto();
        List<TaskModule> allModules = modules.list(null, null);
        Map<Long, Long> loads = new LinkedHashMap<>(modules.taskCounts());
        int moved = 0;
        for (ScheduledTask task : autoTasks) {
            TaskAssignmentPolicy.Assignment assignment = TaskAssignmentPolicy.decide(
                    task.name(), task.description(), task.taskType(), null, allModules, loads, batchSize);
            adjustLoad(loads, task.moduleId(), -1);
            adjustLoad(loads, assignment.moduleId(), 1);
            if (assignment.moduleId() != task.moduleId() || assignment.batchNo() != task.batchNo()) {
                tasks.updateAssignment(task.id(), assignment.moduleId(), AssignMode.AUTO, assignment.batchNo());
                moved++;
            }
        }
        return new RebalanceResult(autoTasks.size(), moved);
    }

    public Map<String, Object> options() {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("taskTypes", new ArrayList<>(execution.supportedTypes()));
        body.put("statuses", List.of(TaskStatus.values()));
        body.put("batchSize", batchSize);
        body.put("modules", listModules(null, true));
        return body;
    }

    // ------------------------------------------------------------ 内部实现

    private TaskAssignmentPolicy.Assignment assign(String name, String description,
                                                   String taskType, Long explicitModuleId) {
        List<TaskModule> allModules = modules.list(null, null);
        return TaskAssignmentPolicy.decide(name, description, taskType, explicitModuleId,
                allModules, modules.taskCounts(), batchSize);
    }

    private TaskModuleInput normalizeModule(TaskModuleInput input) {
        if (input == null) {
            throw ApiException.badRequest("模块配置不能为空");
        }
        String code = text(input.code(), "code", 32).toLowerCase(Locale.ROOT);
        if (!MODULE_CODE.matcher(code).matches()) {
            throw ApiException.badRequest("code 需以小写字母开头，仅含小写字母、数字、下划线或短横线");
        }
        String appCode = input.appCode() == null || input.appCode().isBlank()
                ? "rp-portal" : input.appCode().trim().toLowerCase(Locale.ROOT);
        if (!APP_CODE.matcher(appCode).matches()) {
            throw ApiException.badRequest("appCode 需为 1–32 位小写字母、数字或短横线");
        }
        if (!apps.exists(appCode)) {
            throw ApiException.badRequest("所属应用不存在或已停用：" + appCode);
        }
        String moduleType = input.moduleType() == null || input.moduleType().isBlank()
                ? "BUSINESS" : input.moduleType().trim().toUpperCase(Locale.ROOT);
        if (!MODULE_TYPES.contains(moduleType)) {
            throw ApiException.badRequest("moduleType 仅支持 BUSINESS / TASK / EXTENSION");
        }
        String name = text(input.name(), "name", 40);
        String description = optional(input.description(), 200);
        String icon = input.icon() == null || input.icon().isBlank() ? "▣" : input.icon().trim();
        if (icon.length() > 8) {
            throw ApiException.badRequest("icon 最长 8 个字符");
        }
        String color = input.color() == null || input.color().isBlank() ? "#2e5561" : input.color().trim();
        if (!COLOR.matcher(color).matches()) {
            throw ApiException.badRequest("color 需为 #RRGGBB 格式");
        }
        String keywords = joinTokens(input.keywords(), 200, "keywords", false);
        String taskTypes = joinTokens(input.taskTypes(), 200, "taskTypes", true);
        int sortOrder = input.sortOrder() == null ? 100 : input.sortOrder();
        if (sortOrder < 0 || sortOrder > 9999) {
            throw ApiException.badRequest("sortOrder 必须在 0 到 9999 之间");
        }
        boolean enabled = input.enabled() == null || input.enabled();
        return new TaskModuleInput(code, name, description, icon, color, keywords, taskTypes,
                sortOrder, enabled, appCode, moduleType);
    }

    private TaskInput normalizeTask(TaskInput input) {
        if (input == null) {
            throw ApiException.badRequest("任务配置不能为空");
        }
        String name = text(input.name(), "name", 60);
        String description = optional(input.description(), 300);
        String cron = TaskCron.normalize(input.cron());
        String taskType = text(input.taskType(), "taskType", 32).toUpperCase(Locale.ROOT);
        if (!TASK_TYPE.matcher(taskType).matches()) {
            throw ApiException.badRequest("taskType 需为大写字母开头，仅含大写字母、数字或下划线");
        }
        if (!execution.supportedTypes().contains(taskType)) {
            throw ApiException.badRequest("不支持的任务类型，可用类型：" + String.join("、", execution.supportedTypes()));
        }
        String params = normalizeParams(input.params());
        String status = input.status() == null || input.status().isBlank()
                ? TaskStatus.ENABLED.name() : TaskStatus.parse(input.status()).name();
        return new TaskInput(name, description, cron, taskType, params, input.moduleId(), status,
                input.version());
    }

    private String normalizeParams(String raw) {
        String value = raw == null || raw.isBlank() ? "{}" : raw.trim();
        try {
            JsonNode node = mapper.readTree(value);
            if (!(node instanceof ObjectNode)) {
                throw ApiException.badRequest("params 必须是 JSON 对象");
            }
            String compact = mapper.writeValueAsString(node);
            if (compact.length() > 4000) {
                throw ApiException.badRequest("params 最长 4000 个字符");
            }
            return compact;
        } catch (ApiException ex) {
            throw ex;
        } catch (Exception ex) {
            throw ApiException.badRequest("params 不是合法的 JSON");
        }
    }

    private static String joinTokens(String raw, int max, String field, boolean upper) {
        if (raw == null || raw.isBlank()) {
            return "";
        }
        Set<String> tokens = new LinkedHashSet<>();
        for (String part : raw.split("[,，;；\\s]+")) {
            String token = part.trim();
            if (!token.isEmpty()) {
                tokens.add(upper ? token.toUpperCase(Locale.ROOT) : token.toLowerCase(Locale.ROOT));
            }
        }
        String joined = String.join(",", tokens);
        if (joined.length() > max) {
            throw ApiException.badRequest(field + " 最长 " + max + " 个字符");
        }
        return joined;
    }

    private static String text(String value, String field, int max) {
        String normalized = value == null ? "" : value.trim();
        if (normalized.isEmpty()) {
            throw ApiException.badRequest(field + " 不能为空");
        }
        if (normalized.length() > max) {
            throw ApiException.badRequest(field + " 最长 " + max + " 个字符");
        }
        return normalized;
    }

    private static String optional(String value, int max) {
        String normalized = value == null ? "" : value.trim();
        if (normalized.length() > max) {
            throw ApiException.badRequest("字段最长 " + max + " 个字符");
        }
        return normalized;
    }

    private static void adjustLoad(Map<Long, Long> loads, long moduleId, long delta) {
        loads.compute(moduleId, (key, current) -> Math.max(0, (current == null ? 0 : current) + delta));
    }

    private static void requireMember(Actor actor) {
        if (actor == null || actor.subject() == null || actor.subject().isBlank()) {
            throw ApiException.forbidden("需要有效成员身份");
        }
    }
}
