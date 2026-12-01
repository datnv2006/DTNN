package com.fis.category.service.impl;

import com.fis.category.service.DocNoGenerator;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class DocNoGeneratorImpl implements DocNoGenerator {

    private static final String P_DOC_TABLE = "docTable";
    private static final String P_DIRECTION = "direction";
    private static final String P_DOC_YEAR = "docYear";
    private static final String P_PREFIX = "prefix";

    private final EntityManager entityManager;

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public String nextCode(String prefix, String table, String direction, Integer year, int width) {
        int docYear = year != null ? year : 0;
        String dir = direction != null ? direction : "NONE";

        // 1. Tạo dòng đếm trong DOC_NO_SEQUENCE nếu chưa có (MERGE tránh race condition)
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
                .setParameter(P_DIRECTION, dir)
                .setParameter(P_DOC_YEAR, docYear)
                .setParameter(P_PREFIX, prefix)
                .executeUpdate();

        // 2. Khoá dòng đếm -> SELECT ... FOR UPDATE
        Number current = (Number) entityManager.createNativeQuery("""
                        SELECT LAST_SEQ FROM DOC_NO_SEQUENCE
                        WHERE DOC_TABLE = :docTable AND DIRECTION = :direction
                           AND DOC_YEAR = :docYear AND PREFIX = :prefix
                        FOR UPDATE
                        """)
                .setParameter(P_DOC_TABLE, table)
                .setParameter(P_DIRECTION, dir)
                .setParameter(P_DOC_YEAR, docYear)
                .setParameter(P_PREFIX, prefix)
                .getSingleResult();

        int currentSeq = current != null ? current.intValue() : 0;

        // 3. Nếu dòng đếm nhỏ hơn max số hiện có trong bảng REGULATION_TYPES, đồng bộ lại để không bao giờ trùng mã cũ
        if ("REGULATION_TYPES".equalsIgnoreCase(table)) {
            try {
                Number maxExisting = (Number) entityManager.createNativeQuery("""
                                SELECT NVL(MAX(TO_NUMBER(REGEXP_SUBSTR(DOC_CODE, '[0-9]+$'))), 0)
                                FROM REGULATION_TYPES
                                WHERE REGEXP_LIKE(DOC_CODE, '^' || :prefix || '_[0-9]+$')
                                """)
                        .setParameter(P_PREFIX, prefix)
                        .getSingleResult();
                if (maxExisting != null && maxExisting.intValue() > currentSeq) {
                    currentSeq = maxExisting.intValue();
                }
            } catch (Exception e) {
                log.warn("Không thể lấy max số hiện có từ bảng {}: {}", table, e.getMessage());
            }
        }

        int nextSeq = currentSeq + 1;

        // 4. Cập nhật LAST_SEQ mới
        entityManager.createNativeQuery("""
                        UPDATE DOC_NO_SEQUENCE SET LAST_SEQ = :nextSeq, UPDATED_AT = SYSDATE
                        WHERE DOC_TABLE = :docTable AND DIRECTION = :direction
                          AND DOC_YEAR = :docYear AND PREFIX = :prefix
                        """)
                .setParameter("nextSeq", nextSeq)
                .setParameter(P_DOC_TABLE, table)
                .setParameter(P_DIRECTION, dir)
                .setParameter(P_DOC_YEAR, docYear)
                .setParameter(P_PREFIX, prefix)
                .executeUpdate();

        String seqStr = String.valueOf(nextSeq);
        String paddedSeq = seqStr.length() < width ? "0".repeat(width - seqStr.length()) + seqStr : seqStr;

        String code;
        if (docYear > 0) {
            code = String.format("%s-%d/%s", prefix, docYear, paddedSeq);
        } else {
            code = String.format("%s_%s", prefix, paddedSeq);
        }

        log.info("Cấp mã tự động từ DOC_NO_SEQUENCE: table={}, prefix={}, code={}", table, prefix, code);
        return code;
    }
}
