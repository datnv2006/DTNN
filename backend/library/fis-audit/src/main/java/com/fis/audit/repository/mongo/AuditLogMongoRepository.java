package com.fis.audit.repository.mongo;

import com.fis.audit.document.AuditLog;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.stereotype.Repository;

/**
 * Repository MongoDB cho {@link AuditLog}.
 *
 * <p>Ghi bản ghi mới phải dùng {@code insert(...)} chứ không phải {@code save(...)}:
 * {@code save} là upsert nên message Kafka giao lại sẽ ghi đè im lặng, còn {@code insert} ném
 * {@code DuplicateKeyException} để consumer nhận ra và bỏ qua.</p>
 *
 * @since 30/06/2026
 */
@Repository
public interface AuditLogMongoRepository extends MongoRepository<AuditLog, String> {
}
