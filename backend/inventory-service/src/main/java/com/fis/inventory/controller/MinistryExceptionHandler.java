package com.fis.inventory.controller;

import com.fis.common.constants.ErrorCode;
import com.fis.common.constants.ResponseMessage;
import com.fis.core.http.ResponseBuilder;
import com.fis.inventory.model.response.MinistryValidationException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Trả lỗi kiểm tra dữ liệu Nhập/Xuất Bộ/Ngành kèm {@code errors[]} theo từng trường. Handler chung của fis-core chỉ có
 * lỗi một trường ({@code InputValidationException}) nên màn có nhiều trường phải tự dựng.
 */
@Slf4j
@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice(assignableTypes = {MinistryImportController.class, MinistryExportController.class})
public class MinistryExceptionHandler {

    @ExceptionHandler(MinistryValidationException.class)
    public ResponseEntity<Object> handleValidation(MinistryValidationException ex) {
        log.warn("Dữ liệu Bộ/Ngành không hợp lệ: {}", ex.getMessage());
        return ResponseBuilder.error(HttpStatus.BAD_REQUEST, ResponseMessage.VALIDATION_FAILED, ex.getMessage(),
                ErrorCode.VALIDATION_FAILED, ex.getErrors());
    }
}
