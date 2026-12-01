package com.fis.category.controller;

import com.fis.core.http.ResponseBuilder;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Giữ 403 cho lỗi quyền chức năng; handler chung hiện gom RuntimeException thành 500. */
@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice(assignableTypes = WarehousePermissionController.class)
public class WarehousePermissionExceptionHandler {
    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<Object> forbidden(AccessDeniedException error) {
        return ResponseBuilder.error(HttpStatus.FORBIDDEN, "Không có quyền sử dụng màn Phân quyền kho",
                "Tài khoản chưa được cấp quyền thực hiện thao tác này. Liên hệ quản trị viên để cấp quyền sử dụng màn Phân quyền kho, sau đó đăng nhập lại.");
    }
}
