package com.fis.inventory.entity;

import jakarta.persistence.*;
import lombok.*;

/**
 * Bộ đếm cấp số chứng từ (bảng DOC_NO_COUNTER).
 *
 * <p>hanx chốt 2026-08-28: mỗi đơn vị kho một dãy số RIÊNG, đều bắt đầu từ 1 — Chi cục A cấp số 1
 * thì lần đầu của Chi cục B cũng là 1. Khóa duy nhất là bộ ba
 * ({@code OBJECT_TYPE}, {@code OBJECT_ID}, {@code WAREHOUSE_ID}).</p>
 *
 * <p>KHÁC bảng {@code DOC_NO_SEQUENCE} mà import-service đang dùng: bảng đó khóa theo BẢNG VẬT LÝ,
 * bảng này khóa theo BẢN GHI DANH MỤC (loại chứng từ / loại hồ sơ).</p>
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

    /** Khóa bản ghi danh mục: với OBJECT_TYPE = DOC_TYPE thì đây là DOC_TYPE_ID. */
    @Column(name = "OBJECT_ID", nullable = false)
    private Long objectId;

    /** Đơn vị cấp số — phân hệ chất lượng dùng Chi cục (nút BRANCH của cây kho). */
    @Column(name = "WAREHOUSE_ID", nullable = false)
    private Long warehouseId;

    @Column(name = "LAST_SEQ", nullable = false)
    private Integer lastSeq;
}
