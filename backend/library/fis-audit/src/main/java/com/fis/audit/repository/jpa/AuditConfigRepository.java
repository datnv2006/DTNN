package com.fis.audit.repository.jpa;

import com.fis.audit.entity.AuditConfig;
import com.fis.data.repository.BaseRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * Repository JPA (Oracle) cho {@link AuditConfig}.
 *
 * @since 30/06/2026
 */
@Repository
public interface AuditConfigRepository extends BaseRepository<AuditConfig, Long> {

    Optional<AuditConfig> findByEntityName(String entityName);

    @Query("select c from AuditConfig c where c.enabled = 'Y'")
    List<AuditConfig> findAllEnabled();

    /**
     * Tên mọi bảng trong một schema Oracle — đổ vào select box khi thêm cấu hình audit mới.
     *
     * <p>Truyền {@code schema = null} thì lấy schema hiện tại của kết nối; truyền tường minh khi
     * user kết nối KHÁC chủ sở hữu bảng (đọc chéo schema qua synonym).</p>
     *
     * <p>Loại {@code BIN$...} (recycle bin) và {@code SYS_...} cho danh sách sạch. VIEW không nằm
     * trong {@code ALL_TABLES} nên tự động bị loại — đúng ý, Hibernate không bắn sự kiện cho view.</p>
     *
     * <p>⚠️ Native query của Oracle: {@code ALL_TABLES}/{@code SYS_CONTEXT} không tồn tại trên H2 nên
     * câu này KHÔNG chạy được trong test — xem ghi chú ở {@code AuditConfigControllerApiTest}.</p>
     *
     * @param schema tên schema (in hoa); {@code null} = schema hiện tại của kết nối
     * @return tên bảng, sắp tăng dần
     */
    @Query(value = """
            SELECT table_name FROM all_tables
             WHERE owner = COALESCE(:schema, SYS_CONTEXT('USERENV', 'CURRENT_SCHEMA'))
               AND table_name NOT LIKE 'BIN$%'
               AND table_name NOT LIKE 'SYS\\_%' ESCAPE '\\'
             ORDER BY table_name
            """, nativeQuery = true)
    List<String> findTableNamesBySchema(@Param("schema") String schema);
}
