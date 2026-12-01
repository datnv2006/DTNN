package com.fis.logging.processor.entity;

import lombok.*;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.LocalDateTime;

/**
 * Vết truy cập nhẹ: mỗi lần gọi API ghi 1 bản ghi. Lưu MongoDB.
 *
 * <p>Cột: id, url, appName, ip, userId, accessTime.</p>
 *
 * @since 30/06/2026
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Document(collection = "access_log")
@CompoundIndex(name = "ix_access_user_time", def = "{'userId': 1, 'accessTime': -1}")
public class AccessLog {

    @Id
    private String id;

    /** Đường dẫn (path + query). */
    private String url;

    private String appName;

    /** IP client. */
    private String ip;

    /** Người truy cập (username từ JWT). */
    private String userId;

    private LocalDateTime accessTime;
}
