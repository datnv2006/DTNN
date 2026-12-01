package com.fis.logging.processor.controller;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.fis.common.model.request.SearchRequest;
import com.fis.core.http.ResponseBuilder;
import com.fis.logging.processor.model.request.HttpExchangeLogFilterRequest;
import com.fis.logging.processor.service.HttpExchangeLogService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;

/**
 * API tra log lượt gọi HTTP (collection {@code http_exchange_log}).
 *
 * <p>Chỉ bật ở service ĐANG GHI collection này ({@code category-service}) —
 * {@code logging.processor.api.enabled=true}. Service khác bật cũng đọc được (cùng Mongo) nhưng
 * không nên: mỗi nơi một cửa vào cùng một dữ liệu thì khó phân quyền.
 *
 * <p>⚠️ Log chứa header (có Authorization) và body — <b>route này phải được siết ở gateway</b>,
 * chỉ mở cho nhóm quản trị. 4 service nghiệp vụ đang đặt {@code require-authentication: false}
 * (xem CLAUDE.md §16b), nên KHÔNG dựa vào tầng service để chặn.
 *
 * @author system
 * @since 2026-08-11
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/http-exchange-log")
@ConditionalOnProperty(prefix = "logging.processor.api", name = "enabled", havingValue = "true")
@Tag(name = "HttpExchangeLogController", description = "Tra log lượt gọi HTTP (inbound + outbound)")
public class HttpExchangeLogController {

    private final HttpExchangeLogService httpExchangeLogService;

    /**
     * Tìm phân trang. Body {@code SearchRequest<HttpExchangeLogFilterRequest>} theo đúng quy ước
     * {@code POST /search} của repo (page 1-based, sort trong body).
     *
     * <p>Trả bản ghi GỌN — không có headers/body để trang danh sách không nặng. Xem chi tiết thì
     * gọi {@link #findByRequestId(String)}.
     */
    @PostMapping("/search")
    @Operation(summary = "Tìm log lượt gọi HTTP: origin, appName, host, port, path, method, status, khoảng startedAt, minDurationMs, errorOnly")
    public ResponseEntity<Object> search(@RequestBody SearchRequest<HttpExchangeLogFilterRequest> request) {
        return ResponseBuilder.ok(httpExchangeLogService.search(request));
    }

    /**
     * Chi tiết ĐẦY ĐỦ (headers + body) của CHÍNH bản ghi đó theo {@code id}
     * ({@code id} = {@code correlationId} của Logbook, duy nhất từng lượt gọi).
     *
     * <p>Bản ghi này đã chứa CẢ chiều request lẫn chiều response của lượt gọi.
     *
     * <p>Muốn xem trọn vết một request nghiệp vụ thì gọi {@link #search} với
     * {@code filter.requestId} — một {@code requestId} ứng với NHIỀU bản ghi (1 lượt inbound + N
     * lượt outbound), nên không thể trả bằng API chi tiết 1 bản ghi.
     */
    @GetMapping("/{id}")
    @Operation(summary = "Chi tiết 1 bản ghi log theo id (= correlationId): headers + body cả 2 chiều")
    public ResponseEntity<Object> getById(@PathVariable String id) {
        return ResponseBuilder.ok(httpExchangeLogService.findById(id));
    }
}
