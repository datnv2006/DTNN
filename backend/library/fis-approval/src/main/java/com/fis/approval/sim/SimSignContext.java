package com.fis.approval.sim;

import com.fis.approval.model.ApprovalTarget;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/**
 * Bước ký đang chờ của một văn bản, do {@link SimSignFlow#prepare} dựng sau khi đã kiểm quyền + trạng thái.
 *
 * @param target   hồ sơ đem ký ({@code fileKey} = file hiện hành: bản đã ký mới nhất nếu có)
 * @param stepKey  khoá bước BPMN đang giao cho người gọi
 * @param stepName tên bước — cũng là chữ mốc để dò chỗ đặt khung chữ ký
 */
public record SimSignContext(ApprovalTarget target, String stepKey, String stepName) {

    /** Độ dài tối đa của {@code sourceRef} (ĐT sign-service). */
    static final int MAX_REF = 200;

    public String ownerTable() {
        return target.getOwnerTable();
    }

    public Long ownerId() {
        return target.getOwnerId();
    }

    /**
     * ĐT §8.1 {@code sourceRef}: khoá theo văn bản + bước + PHIÊN BẢN file đem ký,
     * {@code <OWNER_TABLE>:<id>:<stepKey>:v<12 hex đầu SHA-256(CURRENT_FILE_KEY)>}, ≤ 200 ký tự. File đổi (bước khác đã
     * ký, vòng duyệt mới) hoặc bước đã chuyển ⇒ {@code sourceRef} đổi ⇒ giao dịch cũ không còn lưu được.
     */
    public String sourceRef() {
        return sourceRefOf(target, stepKey);
    }

    /** Cùng công thức cho lúc cấp tài liệu ({@link #sourceRef()}) và lúc lưu dưới khoá dòng. */
    public static String sourceRefOf(ApprovalTarget target, String stepKey) {
        String head = target.getOwnerTable() + ":" + target.getOwnerId() + ":" + stepKey;
        String suffix = ":v" + fileVersion(target.getFileKey());
        int room = MAX_REF - suffix.length();
        return (head.length() > room ? head.substring(0, room) : head) + suffix;
    }

    private static String fileVersion(String fileKey) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256")
                    .digest((fileKey == null ? "" : fileKey).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash, 0, 6);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 không có trong JVM", e);
        }
    }
}
