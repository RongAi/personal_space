package com.personalspace.restart.rbac;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/** 仅对管理端接口启用权限拦截。 */
@Configuration
public class RbacWebConfig implements WebMvcConfigurer {

    private final PermissionInterceptor interceptor;

    public RbacWebConfig(PermissionInterceptor interceptor) {
        this.interceptor = interceptor;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(interceptor).addPathPatterns("/api/restart/admin/**");
    }
}
