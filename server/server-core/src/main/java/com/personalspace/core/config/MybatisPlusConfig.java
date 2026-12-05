package com.personalspace.core.config;

import com.baomidou.mybatisplus.annotation.DbType;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.handler.TenantLineHandler;
import com.baomidou.mybatisplus.extension.plugins.inner.PaginationInnerInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.TenantLineInnerInterceptor;
import com.personalspace.common.exception.BusinessException;
import com.personalspace.common.tenant.TenantContext;
import com.personalspace.common.web.ErrorCode;
import net.sf.jsqlparser.expression.Expression;
import net.sf.jsqlparser.expression.StringValue;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.Set;

/**
 * MyBatis-Plus 配置：注册多租户行级隔离拦截器。
 *
 * <p>对应基线 §13.6 / 数据卷 §5「六项 MySQL 等价强制控制」：
 * <ol>
 *   <li>租户作用域表所有 SELECT/INSERT/UPDATE/DELETE 自动追加 {@code WHERE tenant_id = :current}，禁裸 SQL 绕过。</li>
 *   <li>getTenantId 读 {@link TenantContext}，为空时 fail-closed 抛异常，绝不返回默认/通配租户。</li>
 *   <li>平台级表（无 tenant_id 列）通过 ignoreTable 白名单排除，不注入租户条件，靠账号权限 + L1/L2 审计管控。</li>
 * </ol>
 */
@Configuration
public class MybatisPlusConfig {

    /**
     * 平台级表（数据模型 v1.1 §2.1 / §2.4，共 7 张，无 tenant_id 列）：
     * tenant / app_user / user_credential / role_policy / signing_key / risk_policy / risk_lock。
     * 这些表不含租户业务数据，不参与行级租户隔离。
     */
    private static final Set<String> PLATFORM_TABLES = Set.of(
            "tenant",
            "app_user",
            "user_credential",
            "role_policy",
            "signing_key",
            "risk_policy",
            "risk_lock"
    );

    @Bean
    public MybatisPlusInterceptor mybatisPlusInterceptor() {
        MybatisPlusInterceptor interceptor = new MybatisPlusInterceptor();
        // 顺序敏感：分页拦截器必须在租户拦截器之前添加，否则分页 count SQL 不会带 tenant 条件
        interceptor.addInnerInterceptor(new PaginationInnerInterceptor(DbType.MYSQL));
        interceptor.addInnerInterceptor(new TenantLineInnerInterceptor(new TenantLineHandler() {
            @Override
            public Expression getTenantId() {
                // fail-closed：TenantContext 为空（未验签 / JWT 无 tid claim）时拒绝执行 SQL
                String tid = TenantContext.get();
                if (tid == null || tid.isBlank()) {
                    throw new BusinessException(ErrorCode.TENANT_CONTEXT_INVALID,
                            "TenantContext 为空，拒绝执行 SQL（fail-closed）");
                }
                return new StringValue(tid);
            }

            @Override
            public String getTenantIdColumn() {
                return "tenant_id";
            }

            @Override
            public boolean ignoreTable(String tableName) {
                // 平台级表不加 tid 条件；租户作用域表一律自动注入 tenant_id = :current
                return tableName != null && PLATFORM_TABLES.contains(tableName);
            }
        }));
        return interceptor;
    }
}
