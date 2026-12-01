package com.fis.notify.repository.mongo;

import java.util.Optional;

import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.stereotype.Repository;

import com.fis.notify.document.NotifySendLog;

/**
 * Đặt ở sub-package {@code repository.mongo} (không phải {@code repository}) để tách khỏi
 * {@code repository.jpa} — xem {@code config/PersistenceConfig}. Để chung một package thì cả hai
 * scanner cùng thấy mọi interface và phải TỰ ĐOÁN interface nào thuộc module nào.
 *
 * <p>Phần tra cứu có lọc động (màn "log gửi thông báo") KHÔNG đi qua đây mà dùng
 * {@code MongoTemplate} + {@code Criteria}: 10 điều kiện lọc tuỳ chọn thì derived query không
 * biểu diễn được, và {@code Example} không làm được khoảng thời gian.
 *
 * @since 2026-09-10
 */
@Repository
public interface NotifySendLogRepository extends MongoRepository<NotifySendLog, String> {


    /** Chỉ dùng để đánh dấu đã đọc; đọc kèm điều kiện người nhận để không sửa của người khác. */
    Optional<NotifySendLog> findByIdAndRecipient(String id, String recipient);
}
