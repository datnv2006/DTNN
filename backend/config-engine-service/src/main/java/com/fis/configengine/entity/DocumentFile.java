package com.fis.configengine.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

@Getter
@Setter
@Entity
@Builder
@Table(name = "DOCUMENT_FILE")
@AllArgsConstructor
@NoArgsConstructor
public class DocumentFile {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "SEQ_DOCUMENT_FILE")
    @SequenceGenerator(sequenceName = "SEQ_DOCUMENT_FILE", name = "SEQ_DOCUMENT_FILE", allocationSize = 1)
    @Column(name = "FILE_ID")
    private Long fileId;

    @Column(name = "DOCUMENT_ID", nullable = false)
    private Long documentId;

    @Column(name = "FILE_NAME", length = 500)
    private String fileName;

    @Column(name = "FILE_PATH", length = 500)
    private String filePath;

    @Column(name = "FILE_SIZE")
    private Long fileSize;

    @Column(name = "UPLOADED_BY", length = 100)
    private String uploadedBy;

    @Column(name = "UPLOADED_AT")
    private LocalDateTime uploadedAt;
}
