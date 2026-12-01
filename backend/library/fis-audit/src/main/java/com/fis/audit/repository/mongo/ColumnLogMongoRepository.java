package com.fis.audit.repository.mongo;

import com.fis.audit.document.ColumnLog;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.stereotype.Repository;

/**
 * Repository MongoDB cho {@link ColumnLog}.
 *
 * @since 30/06/2026
 */
@Repository
public interface ColumnLogMongoRepository extends MongoRepository<ColumnLog, String> {

    /** Xóa diff cột của một table_log (dùng khi xử lý lại một eventId). */
    void deleteByTableLogId(String tableLogId);
}
