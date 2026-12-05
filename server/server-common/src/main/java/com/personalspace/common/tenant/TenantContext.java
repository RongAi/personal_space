package com.personalspace.common.tenant;

import com.personalspace.common.exception.BusinessException;
import com.personalspace.common.web.ErrorCode;

/**
 * 当前请求的租户上下文（ThreadLocal 持有 tid）。
 *
 * <p>fail-closed 约定（基线 §13.6 / 后端卷 §9.3 / 数据卷 §5）：
 * <ul>
 *   <li>tid 的唯一来源是「已验签 JWT 的 tid claim」；客户端自定义租户头（如 X-Tenant-Id）被排除出构造链，
 *       仅可作展示层提示，伪造需记告警。</li>
 *   <li>上下文为空时，取数操作必须拒绝，绝不降级为默认/通配租户——否则会导致跨租户越权。</li>
 *   <li>{@link #get()} 返回原始值（可能为 null），供需要区分「未设置」的场景；
 *       {@link #require()} 在空值时抛 {@link BusinessException}，是数据访问层取 tid 的推荐入口。</li>
 *   <li>请求结束必须 {@link #clear()}，防止 Servlet 线程池复用导致跨请求租户泄漏。</li>
 * </ul>
 */
public final class TenantContext {

    private static final ThreadLocal<String> TID = new ThreadLocal<>();

    private TenantContext() {
    }

    /** 设置当前 tid（仅应由已验签的 JWT tid claim 写入）。 */
    public static void set(String tid) {
        TID.set(tid);
    }

    /** 返回当前 tid，可能为 null（未设置）。数据访问请优先用 {@link #require()}。 */
    public static String get() {
        return TID.get();
    }

    /**
     * fail-closed 取数入口：上下文为空时抛 TENANT_CONTEXT_INVALID，绝不返回默认值。
     */
    public static String require() {
        String tid = TID.get();
        if (tid == null || tid.isBlank()) {
            throw new BusinessException(ErrorCode.TENANT_CONTEXT_INVALID, "租户上下文为空，拒绝访问");
        }
        return tid;
    }

    /** 清理当前线程的 tid，请求结束时必须调用。 */
    public static void clear() {
        TID.remove();
    }
}
