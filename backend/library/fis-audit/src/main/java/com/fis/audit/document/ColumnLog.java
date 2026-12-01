package com.fis.audit.document;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

/**
 * Giá trị cũ/mới từng cột, bung ra từ {@link TableLog}. Lưu MongoDB.
 *
 * @since 30/06/2026
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Document(collection = "column_log")
public class ColumnLog {

    @Id
    private String id;

    /** Trỏ về table_log._id. */
    @Indexed
    private String tableLogId;

    private String columnName;

    private String oldValue;

    private String newValue;
}
