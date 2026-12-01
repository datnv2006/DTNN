package com.fis.approval.sim;

import java.util.List;
import java.util.regex.Pattern;
import org.springframework.http.HttpStatus;

/**
 * Body của {@code POST .../sim-sign/transactions}: CHỈ vị trí chữ ký + mẫu chữ ký. Văn bản, tên tệp, mô tả, sourceRef do
 * BE dựng từ hồ sơ. {@code fileName} nhận cho tương thích FE cũ nhưng BỎ QUA (tên tệp hiện trên điện thoại do BE chọn,
 * không chứa dữ liệu cá nhân).
 *
 * @param page       trang từ 1 (sign-service kiểm tiếp ≤ số trang)
 * @param rect       {@code [x1, y1, x2, y2]} point PDF gốc (ĐT §10); sign-service kiểm khung nằm trọn trong trang
 * @param templateId UUID mẫu chữ ký của chính người dùng
 */
public record SimSignCreateRequest(Integer page, List<Double> rect, String templateId, String fileName) {

    private static final Pattern UUID_FORM = Pattern
            .compile("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}");
    /** Cận trên chống số vô lý; sign-service vẫn kiểm bounds thật theo trang. */
    private static final double MAX_COORD = 1_000_000d;

    /** Sai ⇒ 400 {@code SIM_BAD_APPEARANCE}. */
    void validate() {
        boolean ok = page != null && page >= 1 && templateId != null && UUID_FORM.matcher(templateId).matches()
                && rect != null && rect.size() == 4
                && rect.stream().allMatch(v -> v != null && Double.isFinite(v) && Math.abs(v) <= MAX_COORD);
        if (!ok) {
            throw new SimSignException(HttpStatus.BAD_REQUEST, "SIM_BAD_APPEARANCE", "approval.sim.badAppearance");
        }
    }
}
