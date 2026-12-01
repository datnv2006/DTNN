package com.fis.approval.store;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Ghi {@code DOC_SIGNATURE} bằng JDBC (không entity — xem build.gradle.kts). Cùng transaction với service gọi
 * (dùng chung DataSource + transaction manager của Spring).
 *
 * <p>Một vai ký (khoá bước) một dòng: vòng duyệt sau ghi ĐÈ dòng vòng trước, giữ {@code SIGN_ORDER} cũ — quy ước
 * sẵn có của config-engine ({@code DocSignatureServiceImpl#recordStepSignature}); ký lại sau Từ chối thì lý do từ
 * chối cũ bị xoá.</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SignatureStore {

    private static final String SIGNED_SINCE_ANY_ROLE_SQL = """
            SELECT COUNT(*) FROM DOC_SIGNATURE WHERE OWNER_TABLE = :t AND OWNER_ID = :id
             AND SIGN_RESULT = :result AND SIGNED_AT >= :since AND UPPER(NVL(UPDATED_BY, CREATED_BY)) = UPPER(:user)""";
    private static final String SIGNED_SINCE_ROLE_SQL = SIGNED_SINCE_ANY_ROLE_SQL + " AND SIGN_ROLE = :role";

    private final NamedParameterJdbcTemplate jdbc;

    public int count(String ownerTable, Long ownerId) {
        Integer n = jdbc.queryForObject("SELECT COUNT(*) FROM DOC_SIGNATURE WHERE OWNER_TABLE = :t AND OWNER_ID = :id",
                Map.of("t", ownerTable, "id", ownerId), Integer.class);
        return n == null ? 0 : n;
    }

    public void saveSignature(String ownerTable, Long ownerId, SignatureRow row, String username) {
        MapSqlParameterSource p = new MapSqlParameterSource()
                .addValue("t", ownerTable).addValue("id", ownerId).addValue("role", row.getSignRole())
                .addValue("side", row.getSignSide()).addValue("result", row.getSignResult())
                .addValue("reason", row.getRejectReason()).addValue("signer", row.getSignerName())
                .addValue("position", row.getPosition())
                .addValue("signedAt", row.getSignedAt() == null ? now() : row.getSignedAt())
                .addValue("mode", row.getSignMode()).addValue("hashAlg", row.getHashAlgorithm())
                .addValue("hash", row.getSignedHash()).addValue("sigValue", row.getSignatureValue())
                .addValue("certType", row.getCertType()).addValue("certNo", row.getCertificateNo())
                .addValue("extRef", row.getExtRef())
                .addValue("user", username).addValue("now", now());

        List<Long> existing = jdbc.queryForList("SELECT SIGNATURE_ID FROM DOC_SIGNATURE WHERE OWNER_TABLE = :t"
                + " AND OWNER_ID = :id AND SIGN_ROLE = :role ORDER BY SIGNATURE_ID", p, Long.class);
        if (!existing.isEmpty()) {
            p.addValue("sid", existing.get(0));
            jdbc.update("UPDATE DOC_SIGNATURE SET SIGN_SIDE = :side, SIGN_RESULT = :result, REJECT_REASON = :reason,"
                    + " SIGNER_NAME = :signer, POSITION = NVL(:position, POSITION), SIGNED_AT = :signedAt,"
                    + " SIGN_MODE = NVL(:mode, SIGN_MODE), HASH_ALGORITHM = :hashAlg, SIGNED_HASH = :hash,"
                    + " SIGNATURE_VALUE = :sigValue, CERT_TYPE = :certType, CERTIFICATE_NO = :certNo, EXT_REF = :extRef,"
                    + " UPDATED_BY = :user, UPDATED_AT = :now WHERE SIGNATURE_ID = :sid", p);
            log.info("Ghi đè dòng ký {}:{} vai {} — {}", ownerTable, ownerId, row.getSignRole(), row.getSignResult());
            return;
        }
        p.addValue("order", count(ownerTable, ownerId) + 1);
        jdbc.update("INSERT INTO DOC_SIGNATURE (SIGNATURE_ID, OWNER_TABLE, OWNER_ID, SIGN_ROLE, SIGN_SIDE, SIGN_RESULT,"
                + " REJECT_REASON, SIGN_ORDER, SIGNER_NAME, POSITION, SIGNED_AT, SIGN_MODE, HASH_ALGORITHM, SIGNED_HASH,"
                + " SIGNATURE_VALUE, CERT_TYPE, CERTIFICATE_NO, EXT_REF, CREATED_BY, CREATED_AT) VALUES (SEQ_DOC_SIGNATURE.NEXTVAL,"
                + " :t, :id, :role, :side, :result, :reason, :order, :signer, :position, :signedAt, :mode, :hashAlg,"
                + " :hash, :sigValue, :certType, :certNo, :extRef, :user, :now)", p);
        log.info("Ghi dòng ký mới {}:{} vai {} — {}", ownerTable, ownerId, row.getSignRole(), row.getSignResult());
    }

    /** Văn bản đã ghi mã giao dịch ký SIM {@code extRef} (EXT_REF không có ràng buộc duy nhất ở DB). */
    public List<ExtRefOwner> ownersOfExtRef(String extRef) {
        return jdbc.query("SELECT DISTINCT OWNER_TABLE, OWNER_ID FROM DOC_SIGNATURE WHERE EXT_REF = :ref",
                Map.of("ref", extRef), (rs, i) -> new ExtRefOwner(rs.getString("OWNER_TABLE"), rs.getLong("OWNER_ID")));
    }

    public boolean hasExtRef(String ownerTable, Long ownerId, String extRef) {
        return ownersOfExtRef(extRef).contains(new ExtRefOwner(ownerTable, ownerId));
    }

    /** Dòng ký mang {@code extRef} của văn bản này do chính {@code username} ghi (lần lưu SIM) — để lưu lặp chỉ trả cho đúng người ký. */
    public boolean extRefSignedBy(String ownerTable, Long ownerId, String extRef, String username) {
        if (username == null || username.isBlank()) {
            return false;
        }
        Integer n = jdbc.queryForObject("SELECT COUNT(*) FROM DOC_SIGNATURE WHERE OWNER_TABLE = :t AND OWNER_ID = :id"
                        + " AND EXT_REF = :ref AND UPPER(NVL(UPDATED_BY, CREATED_BY)) = UPPER(:user)",
                Map.of("t", ownerTable, "id", ownerId, "ref", extRef, "user", username), Integer.class);
        return n != null && n > 0;
    }

    /**
     * {@code username} có dòng SIGNED ký từ {@code since} trở đi trên văn bản — vai {@code signRole}, hoặc vai bất kỳ khi
     * {@code signRole} null. Một vai một dòng ghi đè qua các vòng duyệt nên chỉ mốc thời gian phân biệt được chữ ký của
     * vòng đang chạy với chữ ký còn sót của vòng trước (trước lần Từ chối).
     */
    public boolean signedSince(String ownerTable, Long ownerId, String signRole, String username, LocalDateTime since) {
        if (username == null || username.isBlank() || since == null) {
            return false;
        }
        MapSqlParameterSource p = new MapSqlParameterSource().addValue("t", ownerTable).addValue("id", ownerId)
                .addValue("result", SignatureRow.RESULT_SIGNED).addValue("user", username).addValue("since", since)
                .addValue("role", signRole);
        Integer n = jdbc.queryForObject(signRole == null ? SIGNED_SINCE_ANY_ROLE_SQL : SIGNED_SINCE_ROLE_SQL, p,
                Integer.class);
        return n != null && n > 0;
    }

    /** Chủ của một dòng chữ ký mang {@code EXT_REF}. */
    public record ExtRefOwner(String ownerTable, Long ownerId) {
    }

    private static LocalDateTime now() {
        return LocalDateTime.now(ZoneId.systemDefault());
    }
}
