package com.fis.configengine.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.SequenceGenerator;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Bộ đếm cấp số chứng từ (DOC_NO_COUNTER) — mỗi (loại chứng từ, đơn vị kho) một dãy riêng, đều bắt đầu từ 1.
 * Cùng bảng inventory-service dùng; khác DOC_NO_SEQUENCE (khoá theo bảng vật lý + tiền tố).
 */
@Getter
@Setter
@Entity
@Builder
@Table(name = "DOC_NO_COUNTER")
@NoArgsConstructor
@AllArgsConstructor
public class DocNoCounter {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "SEQ_DOC_NO_COUNTER")
    @SequenceGenerator(sequenceName = "SEQ_DOC_NO_COUNTER", name = "SEQ_DOC_NO_COUNTER", allocationSize = 1)
    @Column(name = "COUNTER_ID")
    private Long counterId;

    /** DOSSIER_TYPE | DOC_TYPE — ép bằng CK_DOC_NO_COUNTER_1. */
    @Column(name = "OBJECT_TYPE", length = 30, nullable = false)
    private String objectType;

    /** OBJECT_TYPE = DOC_TYPE ⇒ DOC_TYPE_ID. */
    @Column(name = "OBJECT_ID", nullable = false)
    private Long objectId;

    /** Đơn vị cấp số — Chi cục (nút BRANCH của cây kho). */
    @Column(name = "WAREHOUSE_ID", nullable = false)
    private Long warehouseId;

    @Column(name = "LAST_SEQ", nullable = false)
    private Integer lastSeq;
}
