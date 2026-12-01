package com.fis.inventory.service.impl;

import com.fis.inventory.service.DocNoSequenceGenerator;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.ZoneId;

/**
 * Sinh số chứng từ theo mẫu {@code <PREFIX>-<yyyy>/<NNN>}, vd {@code BK-2026/007}.
 *
 * <p>Dùng bảng đếm riêng {@code DOC_NO_SEQUENCE} khoá bằng {@code SELECT ... FOR UPDATE} thay vì
 * {@code SELECT MAX(DOC_NO)} — cách cũ có race: 2 người bấm Lưu cùng lúc đọc ra cùng một số rồi
 * cả hai INSERT, người sau vỡ UNIQUE {@code (DIRECTION, DOC_NO)}.
 *
 * <p>Chạy trong transaction RIÊNG ({@code REQUIRES_NEW}) để nhả khoá dòng đếm ngay sau khi cấp số,
 * không giữ đến hết transaction lưu chứng từ. Đổi lại, nếu việc lưu chứng từ thất bại thì số đã
 * cấp bị bỏ trống — chấp nhận được vì số hiệu chỉ cần duy nhất và tăng dần, không cần liên tục.
 *
 * <p>Không dùng Oracle SEQUENCE vì số hiệu phải reset theo từng năm và tách riêng theo
 * (bảng, chiều nhập/xuất, tiền tố).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DocNoSequenceGeneratorImpl implements DocNoSequenceGenerator {

    /** Bề rộng phần số thứ tự, vd 007. */
    private static final int SEQ_WIDTH = 3;

    // Tên tham số named-query dùng chung cho 3 câu SQL bên dưới.
    private static final String P_DOC_TABLE = "docTable";
    private static final String P_DIRECTION = "direction";
    private static final String P_DOC_YEAR = "docYear";
    private static final String P_PREFIX = "prefix";

    private final EntityManager entityManager;

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public String next(String prefix, String table, String direction, Integer year) {
        int docYear = year != null ? year : LocalDate.now(ZoneId.systemDefault()).getYear();

        // Tạo dòng đếm nếu chưa có. MERGE để 2 phiên chạy song song không vỡ UNIQUE.
        entityManager.createNativeQuery("""
                        MERGE INTO DOC_NO_SEQUENCE t
                        USING (SELECT :docTable AS DOC_TABLE, :direction AS DIRECTION,
                                      :docYear AS DOC_YEAR, :prefix AS PREFIX FROM dual) s
                        ON (t.DOC_TABLE = s.DOC_TABLE AND t.DIRECTION = s.DIRECTION
                            AND t.DOC_YEAR = s.DOC_YEAR AND t.PREFIX = s.PREFIX)
                        WHEN NOT MATCHED THEN
                            INSERT (SEQ_ID, DOC_TABLE, DIRECTION, DOC_YEAR, PREFIX, LAST_SEQ, CREATED_AT)
                            VALUES (SEQ_DOC_NO_SEQUENCE.NEXTVAL, s.DOC_TABLE, s.DIRECTION,
                                    s.DOC_YEAR, s.PREFIX, 0, SYSDATE)
                        """)
                .setParameter(P_DOC_TABLE, table)
                .setParameter(P_DIRECTION, direction)
                .setParameter(P_DOC_YEAR, docYear)
                .setParameter(P_PREFIX, prefix)
                .executeUpdate();

        // Khoá dòng đếm -> phiên khác phải chờ, không thể đọc trùng số.
        Number current = (Number) entityManager.createNativeQuery("""
                        SELECT LAST_SEQ FROM DOC_NO_SEQUENCE
                        WHERE DOC_TABLE = :docTable AND DIRECTION = :direction
                          AND DOC_YEAR = :docYear AND PREFIX = :prefix
                        FOR UPDATE
                        """)
                .setParameter(P_DOC_TABLE, table)
                .setParameter(P_DIRECTION, direction)
                .setParameter(P_DOC_YEAR, docYear)
                .setParameter(P_PREFIX, prefix)
                .getSingleResult();

        int nextSeq = current.intValue() + 1;

        entityManager.createNativeQuery("""
                        UPDATE DOC_NO_SEQUENCE SET LAST_SEQ = :nextSeq, UPDATED_AT = SYSDATE
                        WHERE DOC_TABLE = :docTable AND DIRECTION = :direction
                          AND DOC_YEAR = :docYear AND PREFIX = :prefix
                        """)
                .setParameter("nextSeq", nextSeq)
                .setParameter(P_DOC_TABLE, table)
                .setParameter(P_DIRECTION, direction)
                .setParameter(P_DOC_YEAR, docYear)
                .setParameter(P_PREFIX, prefix)
                .executeUpdate();

        String docNo = String.format("%s-%d/%0" + SEQ_WIDTH + "d", prefix, docYear, nextSeq);
        log.info("Sinh số chứng từ tự động: table={}, direction={}, docNo={}", table, direction, docNo);
        return docNo;
    }
}
