package com.personalspace.restart.rbac;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** 声明管理端端点所需权限点；由 {@link PermissionInterceptor} 统一裁决。 */
@Target({ElementType.METHOD, ElementType.TYPE})
@Retention(RetentionPolicy.RUNTIME)
public @interface RequirePermission {

    String[] value();

    Mode mode() default Mode.ANY;

    enum Mode {
        /** 命中任意一个权限点即可。 */
        ANY,
        /** 必须同时具备全部权限点。 */
        ALL
    }
}
