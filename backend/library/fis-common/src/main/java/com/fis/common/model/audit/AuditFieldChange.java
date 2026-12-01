package com.fis.common.model.audit;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Một trường thay đổi bên trong {@link AuditEventMessage#getListField()}.
 *
 * <p>Là một phần của contract JSON gửi qua Kafka - đổi tên field ở đây là <b>breaking change</b>
 * với mọi consumer đang đọc topic audit.</p>
 *
 * @since 11/08/2026
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
public class AuditFieldChange {

    /**
     * Tên cột DB vật lý, viết HOA như Oracle lưu (vd {@code APPROVAL_STATUS}) — KHÔNG phải tên thuộc tính
     * Java. Từ schemaVersion 2; bản 1 mang tên thuộc tính JPA ({@code approvalStatus}).
     */
    private String fieldName;

    /** Giá trị cũ (null khi INSERT). */
    private Object fieldValue;

    /** Giá trị mới (null khi DELETE). */
    private Object newFieldValue;
}
