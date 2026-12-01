package com.fis.jobrunr.entity;

import com.fis.jobrunr.util.DateTimeUtils;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Thread Management Entity - Quản lý thông tin thread/job
 * 
 * @author FIS Team
 * @since 2025-10-07
 */
@Getter
@Setter
@Entity
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Table(name = "thread_management")
public class ThreadManagement {

    @Id
    @Column(name = "id", nullable = false)
    private String id;
    
    @Column(name = "name", length = 250)
    private String name;
    
    @Builder.Default
    @Column(name = "schedule_type", length = 50)
    private String scheduleType = "CRON";
    
    @Column(name = "schedule_value", length = 100)
    private String scheduleValue;
    
    @Column(name = "class_name", length = 250)
    private String className;
    
    @Builder.Default
    @Column(name = "auto_start", nullable = false)
    private Integer autoStart = 1;
    
    @Lob
    @Column(name = "params")
    private String params;
    
    @Builder.Default
    @Column(name = "status", nullable = false)
    private Integer status = 1;
    
    @Builder.Default
    @Column(name = "shed_lock", nullable = false)
    private Integer shedLock = 0;
    
    @Builder.Default
    @Column(name = "lock_at_least", length = 50)
    private String lockAtLeast = "PT5S";
    
    @Builder.Default
    @Column(name = "lock_at_most", length = 50)
    private String lockAtMost = "PT15M";
    
    @Column(name = "description", length = 500)
    private String description;
    
    @Column(name = "created_time")
    private LocalDateTime createdTime;
    
    @Column(name = "created_user", length = 250)
    private String createdUser;
    
    @Column(name = "updated_time")
    private LocalDateTime updatedTime;
    
    @Column(name = "updated_user", length = 250)
    private String updatedUser;
    
    @Column(name = "group_id", length = 36)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    private UUID groupId;
    
    @Column(name = "app_id", length = 36)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    private UUID appId;
    
    @PrePersist
    protected void onCreate() {
        if (createdTime == null) {
            createdTime = LocalDateTime.now(DateTimeUtils.DEFAULT_ZONE);
        }
        updatedTime = LocalDateTime.now(DateTimeUtils.DEFAULT_ZONE);
    }
    
    @PreUpdate
    protected void onUpdate() {
        updatedTime = LocalDateTime.now(DateTimeUtils.DEFAULT_ZONE);
    }
}
