package com.personalspace.restart.task;

import com.personalspace.restart.error.ApiException;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 定时任务自动分批归属策略。
 *
 * <p>规则来源是模块上的预设标签：任务类型命中模块 {@code taskTypes}，或任务名称/说明命中
 * 模块 {@code keywords} 时，该模块成为候选。在候选中选择当前任务数最少者，实现按批次均摊；
 * 批次号按模块内已有任务数与批次容量计算。</p>
 */
public final class TaskAssignmentPolicy {

    public static final int DEFAULT_BATCH_SIZE = 10;

    private TaskAssignmentPolicy() {
    }

    public record Assignment(long moduleId, AssignMode mode, int batchNo, String reason) {
    }

    /**
     * @param explicitModuleId 管理员指定模块；为空表示自动归属
     * @param modules          全部模块（含停用，策略内部只使用启用的）
     * @param loadByModule     各模块当前任务数
     */
    public static Assignment decide(String name, String description, String taskType,
                                    Long explicitModuleId, List<TaskModule> modules,
                                    Map<Long, Long> loadByModule, int batchSize) {
        int capacity = batchSize < 1 ? DEFAULT_BATCH_SIZE : batchSize;
        if (modules == null || modules.isEmpty()) {
            throw ApiException.badRequest("尚无可用业务模块，请先创建并启用模块");
        }
        if (explicitModuleId != null) {
            TaskModule target = modules.stream()
                    .filter(module -> module.id() == explicitModuleId)
                    .findFirst()
                    .orElseThrow(() -> ApiException.notFound("指定模块不存在"));
            if (!target.enabled()) {
                throw ApiException.badRequest("指定模块已停用，不能接收任务");
            }
            long load = load(loadByModule, target.id());
            return new Assignment(target.id(), AssignMode.MANUAL, batchNo(load, capacity), "人工指定模块");
        }

        List<TaskModule> enabled = modules.stream().filter(TaskModule::enabled).toList();
        if (enabled.isEmpty()) {
            throw ApiException.badRequest("没有启用的业务模块，无法自动分配任务");
        }
        List<TaskModule> matched = enabled.stream()
                .filter(module -> matches(module, name, description, taskType))
                .toList();
        boolean fallback = matched.isEmpty();
        List<TaskModule> candidates = fallback ? enabled : matched;
        TaskModule chosen = new ArrayList<>(candidates).stream()
                .sorted(Comparator
                        .comparingLong((TaskModule module) -> load(loadByModule, module.id()))
                        .thenComparingInt(TaskModule::sortOrder)
                        .thenComparingLong(TaskModule::id))
                .findFirst()
                .orElseThrow(() -> ApiException.badRequest("没有可用业务模块"));
        long load = load(loadByModule, chosen.id());
        String reason = fallback
                ? "未命中预设规则，回退到负载最轻的启用模块"
                : "命中模块预设规则，并在候选中选择负载最轻者";
        return new Assignment(chosen.id(), AssignMode.AUTO, batchNo(load, capacity), reason);
    }

    /** 判断任务是否命中模块预设规则。 */
    public static boolean matches(TaskModule module, String name, String description, String taskType) {
        if (taskType != null && !taskType.isBlank()) {
            String type = taskType.trim().toLowerCase(Locale.ROOT);
            if (tokens(module.taskTypes()).contains(type)) {
                return true;
            }
        }
        String text = ((name == null ? "" : name) + " " + (description == null ? "" : description))
                .toLowerCase(Locale.ROOT);
        if (text.isBlank()) {
            return false;
        }
        return tokens(module.keywords()).stream().anyMatch(text::contains);
    }

    static Set<String> tokens(String raw) {
        Set<String> result = new LinkedHashSet<>();
        if (raw == null || raw.isBlank()) {
            return result;
        }
        for (String part : raw.split("[,，;；\\s]+")) {
            String token = part.trim();
            if (!token.isEmpty()) {
                result.add(token.toLowerCase(Locale.ROOT));
            }
        }
        return result;
    }

    private static long load(Map<Long, Long> loadByModule, long moduleId) {
        if (loadByModule == null) {
            return 0;
        }
        return Math.max(0, loadByModule.getOrDefault(moduleId, 0L));
    }

    private static int batchNo(long load, int capacity) {
        return (int) (load / capacity) + 1;
    }
}
