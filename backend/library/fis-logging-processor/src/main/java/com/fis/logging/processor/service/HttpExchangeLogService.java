package com.fis.logging.processor.service;

import com.fis.common.model.request.SearchRequest;
import com.fis.common.model.response.PageableResponse;
import com.fis.logging.processor.entity.HttpExchangeLog;
import com.fis.logging.processor.model.request.HttpExchangeLogFilterRequest;
import com.fis.logging.processor.model.response.HttpExchangeLogDetailRes;
import com.fis.logging.processor.model.response.HttpExchangeLogRes;

/**
 * Ghi/đọc log lượt gọi HTTP — gộp từ {@code HttpServerExchangeLogService} và
 * {@code HttpClientExchangeLogService} (2026-08-11).
 *
 * @author Phuc Vu Minh
 * @since 13/11/2025
 */
public interface HttpExchangeLogService {

    /** Lưu một bản ghi. {@code _id} tất định nên đây là upsert. */
    HttpExchangeLog save(HttpExchangeLog entity);

    /** Lưu nhiều bản ghi (batch). */
    void saveAll(Iterable<HttpExchangeLog> entities);

    /**
     * Tìm phân trang theo bộ lọc động. Trả bản ghi GỌN (không headers/body).
     *
     * <p>Sắp mặc định: {@code requestId} tăng rồi {@code startedAt} giảm — các lượt gọi của cùng một
     * request nghiệp vụ nằm liền nhau, trong mỗi nhóm thì mới nhất trước. Có {@code sorts} trong
     * request thì {@code sorts} thắng.
     */
    PageableResponse<HttpExchangeLogRes> search(SearchRequest<HttpExchangeLogFilterRequest> request);

    /**
     * Chi tiết ĐẦY ĐỦ (headers + body) của CHÍNH bản ghi đó theo {@code _id} (= correlationId của
     * Logbook, duy nhất từng lượt gọi).
     *
     * <p>Muốn xem trọn vết một request nghiệp vụ (1 lượt inbound + N lượt outbound) thì dùng
     * {@link #search} với {@code filter.requestId} — một {@code requestId} ứng với NHIỀU bản ghi.
     *
     * @throws com.fis.core.exception.NotFoundException khi không có bản ghi
     */
    HttpExchangeLogDetailRes findById(String id);
}
