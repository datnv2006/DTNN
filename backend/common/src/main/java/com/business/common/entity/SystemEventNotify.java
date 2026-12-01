package com.business.common.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.ZoneId;
import java.time.LocalDateTime;

/**
 * @author Phuc Vu Minh
 * @since 05/11/2025
 */
@Getter
@Setter
@Builder
@Entity
@NoArgsConstructor
@AllArgsConstructor
@Table(name = "SYSTEM_EVENT_NOTIFY")
public class SystemEventNotify {
    
    public static final String STATUS_PENDING = "pending";
    public static final String STATUS_SENT = "sent";
    public static final String STATUS_FAIL = "fail";
    public static final String RT_EMP = "emp";
    public static final String RT_CUS = "cus";
    
    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "SYSTEM_EVENT_NOTIFY_SEQ")
    @SequenceGenerator(
            name = "SYSTEM_EVENT_NOTIFY_SEQ",
            sequenceName = "SYSTEM_EVENT_NOTIFY_SEQ",
            allocationSize = 1
    )
    @Column(name = "ID")
    private Long id;
    
    @Column(name = "EVENT_CODE")
    private String eventCode;
    
    @Column(name = "CHANNEL_ID")
    private Long channelId;
    
    @Column(name = "TITLE")
    private String title;
    
    @Column(name = "BODY")
    private String body;
    
    @Column(name = "PAYLOAD")
    private String payload;
    
    @Column(name = "RECIPIENT_TYPE")
    private String recipientType;
    
    @Column(name = "RECIPIENT_ID")
    private Long recipientId;
    
    @Column(name = "RECIPIENT")
    private String recipient;
    
    @Column(name = "STATUS")
    private String status;
    
    @Column(name = "SCHEDULE_AT")
    private LocalDateTime scheduleAt;
    
    @Column(name = "SENT_AT")
    private LocalDateTime sentAt;
    
    @Column(name = "READ_AT")
    private LocalDateTime readAt;
    
    @Column(name = "ERROR_MESSAGE")
    private String errorMessage;
    
    @Column(name = "CREATED_DATE")
    private LocalDateTime createdDate;
    
    @Column(name = "CREATED_USER")
    private String createdUser;
    
    @PrePersist
    protected void onPrePersist() {
        LocalDateTime now = LocalDateTime.now(ZoneId.systemDefault());
        if (createdDate == null) {
            createdDate = now;
        }
        if (sentAt == null) {
            sentAt = now;
        }
    }
}
