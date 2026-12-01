package com.fis.configengine.entity;

import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Getter
@Setter
@Entity
@Builder
@Table(name = "DOCUMENT")
@AllArgsConstructor
@NoArgsConstructor
public class Document {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "SEQ_DOCUMENT")
    @SequenceGenerator(sequenceName = "SEQ_DOCUMENT", name = "SEQ_DOCUMENT", allocationSize = 1)
    @Column(name = "DOCUMENT_ID")
    private Long documentId;

    @Column(name = "DOCUMENT_NO", length = 500)
    private String documentNo;

    @Column(name = "DOCUMENT_NAME", length = 500)
    private String documentName;

    @Column(name = "DOCUMENT_TYPE", length = 50)
    private String documentType;

    @Column(name = "ISSUE_BY", length = 100)
    private String issueBy;

    @Column(name = "ISSUE_DATE")
    private LocalDate issueDate;

    @Column(name = "EFFECTIVE_FROM")
    private LocalDate effectiveFrom;

    @Column(name = "EFFECTIVE_TO")
    private LocalDate effectiveTo;

    @Column(name = "STATUS")
    private Integer status;

    @Column(name = "DESCRIPTION", length = 500)
    private String description;

    @Column(name = "CREATED_BY")
    private String createdBy;

    @Column(name = "CREATED_AT")
    private LocalDateTime createdAt;

}
