package com.fis.logging.processor.repository;

import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.stereotype.Repository;

import com.fis.logging.processor.entity.HttpExchangeLog;

/**
 * Repository của {@link HttpExchangeLog} — gộp từ {@code HttpServerExchangeLogRepository} và
 * {@code HttpClientExchangeLogRepository} (2026-08-11).
 *
 * <p>KHÔNG khai method riêng: ghi dùng {@code save}/{@code saveAll} và chi tiết dùng
 * {@code findById} của {@link MongoRepository}; còn tìm kiếm cần ghép điều kiện ĐỘNG nên làm bằng
 * {@code MongoTemplate} + {@code Criteria} trong service, derived query không diễn tả được.
 *
 * @author Phuc Vu Minh
 * @since 13/11/2025
 */
@Repository
public interface HttpExchangeLogRepository extends MongoRepository<HttpExchangeLog, String> {
}
