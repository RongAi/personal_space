package com.personalspace.sso.web;

import com.personalspace.sso.rbac.RbacException;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.LinkedHashMap;
import java.util.Map;

/** 统一 RBAC 可预期错误响应，避免内部管理接口返回堆栈。 */
@RestControllerAdvice(assignableTypes = {
        InternalAdminAppController.class,
        InternalAdminPermissionController.class,
        InternalAdminRoleController.class
})
public class InternalAdminRbacExceptionHandler {

    @ExceptionHandler(RbacException.class)
    public ResponseEntity<Map<String, Object>> handle(RbacException ex) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("code", ex.code());
        body.put("message", ex.getMessage());
        return ResponseEntity.status(ex.status()).body(body);
    }
}
