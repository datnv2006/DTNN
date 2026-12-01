package com.business.common.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.ZoneId;
import java.time.LocalDateTime;

/**
 * @author Phuc Vu Minh
 * @since 29/10/2025
 */
@Getter
@Setter
@Builder
@Entity
@NoArgsConstructor
@AllArgsConstructor
@Table(name = "NOTIFICATION_HISTORY")
public class NotificationHistory {
    
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "ID", nullable = false, updatable = false)
    private Long id;
    
    @Column(name = "EVENT_CODE")
    private String eventCode;
    
    @Column(name = "CHANNEL_CODE")
    private String channelCode;
    
    @Column(name = "USER_CODE")
    private String userCode;
    
    @Column(name = "USERNAME")
    private String username;
    
    @Column(name = "EMAIL")
    private String email;
    
    @Column(name = "PHONE")
    private String phone;
    
    @Column(name = "TITLE")
    private String title;
    
    @Column(name = "BODY")
    private String body;
    
    @Column(name = "SUCCESS")
    private Boolean success;
    
    @Column(name = "ATTEMPTS")
    private Integer attempts;
    
    @Column(name = "ERROR_MSG")
    private String errorMessage;
    
    @Column(name = "SENT_AT")
    private LocalDateTime sentAt;
    
    @Column(name = "INSTANCE_ID")
    private Long instanceId;
    
    @Column(name = "TASK_ID")
    private Long taskId;
    
    /**
     * Automatically sets defaults before persisting.
     */
    @PrePersist
    protected void onPrePersist() {
        if (sentAt == null) {
            sentAt = LocalDateTime.now(ZoneId.systemDefault());
        }
        if (attempts == null) {
            attempts = 1;
        }
        if (success == null) {
            success = Boolean.FALSE;
        }
    }
}
