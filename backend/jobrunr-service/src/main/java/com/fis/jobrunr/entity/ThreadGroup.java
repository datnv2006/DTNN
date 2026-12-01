package com.fis.jobrunr.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UuidGenerator;
import org.hibernate.type.SqlTypes;

import java.util.UUID;

/**
 * Thread Group Entity - Quản lý nhóm thread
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
@Table(name = "thread_group")
public class ThreadGroup {

    @Id
    @GeneratedValue
    @UuidGenerator(style = UuidGenerator.Style.RANDOM)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "id", nullable = false, length = 36)
    private UUID id;
    
    @Column(name = "code", length = 100)
    private String code;
    
    @Column(name = "name", length = 255)
    private String name;
    
    @Builder.Default
    @Column(name = "status", nullable = false)
    private Integer status = 1;

    @Column(name = "parent_id", length = 36)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    private UUID parentId;

}
