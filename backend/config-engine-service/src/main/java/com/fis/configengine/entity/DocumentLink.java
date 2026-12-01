package com.fis.configengine.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

@Getter
@Setter
@Entity
@Builder
@Table(name = "DOCUMENT_LINK")
@AllArgsConstructor
@NoArgsConstructor
public class DocumentLink {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "SEQ_DOCUMENT_LINK")
    @SequenceGenerator(sequenceName = "SEQ_DOCUMENT_LINK", name = "SEQ_DOCUMENT_LINK", allocationSize = 1)
    @Column(name = "LINK_ID")
    private Long linkId;

    @Column(name = "OBJECT_TYPE", length = 50)
    private String objectType;

    @Column(name = "OBJECT_ID")
    private Long objectId;

    @Column(name = "DOCUMENT_ID", nullable = false)
    private Long documentId;

    @Column(name = "LINK_ROLE", length = 50)
    private String linkRole;

    @Column(name = "CREATED_BY", length = 100)
    private String createdBy;

    @Column(name = "CREATED_AT")
    private LocalDateTime createdAt;
}
