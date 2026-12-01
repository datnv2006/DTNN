package com.business.common.entity;

import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDateTime;

/**
 * @author system
 * @since 2025-01-30
 */
@Getter
@Setter
@Entity
@Builder
@Table(name = "AP_DOMAIN")
@AllArgsConstructor
@NoArgsConstructor
public class ApDomain {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "SEQ_AP_DOMAIN")
    @SequenceGenerator(sequenceName = "SEQ_AP_DOMAIN", name = "SEQ_AP_DOMAIN", allocationSize = 1)
    @Column(name = "ID")
    private Long id;

    @Column(name = "TYPE", length = 100, nullable = false)
    private String type;

    @Column(name = "CODE", length = 100, nullable = false)
    private String code;

    @Column(name = "NAME", length = 500)
    private String name;

    @Column(name = "STATUS", length = 1)
    private Integer status;

    @Column(name = "VALUE", length = 500)
    private String value;

    /** Mô tả — ô textarea trên form, không bắt buộc (AP_DOMAIN.DESCRIPTION VARCHAR2(500)). */
    @Column(name = "DESCRIPTION", length = 500)
    private String description;

    @Column(name = "CREATED_BY", length = 100)
    private String createdBy;

    @Column(name = "CREATED_AT")
    private LocalDateTime createdAt;

    @Column(name = "UPDATED_BY", length = 100)
    private String updatedBy;

    @Column(name = "UPDATED_AT")
    private LocalDateTime updatedAt;
}
