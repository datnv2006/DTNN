package com.fis.audit.repository.mongo;

import com.fis.audit.document.TableLog;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * Repository MongoDB cho {@link TableLog}.
 *
 * @since 30/06/2026
 */
@Repository
public interface TableLogMongoRepository extends MongoRepository<TableLog, String> {

    /** Các table_log đã bung ra từ một audit_log (dùng để dọn khi xử lý lại một eventId). */
    List<TableLog> findByModuleLogId(String moduleLogId);
}
