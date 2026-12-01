package com.fis.inventory.service;

/**
 * Sinh số chứng từ tự động khi client không truyền `docNo`.
 *
 * Tài liệu nghiệp vụ khai các ô "Số bảng kê" / "Số phiếu nhập kho" / "Số BB nhập đầy kho" là
 * <b>readonly, tự sinh</b> — trước đây FE phải bắt người dùng gõ tay vì backend luôn yêu cầu
 * `docNo` non-empty.
 */
public interface DocNoSequenceGenerator {

    /**
     * Sinh số kế tiếp theo mẫu {@code <PREFIX>-<yyyy>/<NNN>}, ví dụ {@code BK-2026/007}.
     *
     * @param prefix    tiền tố nghiệp vụ (BK, PNK, LNK, KH, BB…)
     * @param table     tên bảng chứng từ để đếm số đã cấp (PLAN, TALLY_SHEET…)
     * @param direction IMPORT / EXPORT — số hiệu tách riêng theo chiều
     * @param year      năm kế hoạch; null thì dùng năm hiện tại
     */
    String next(String prefix, String table, String direction, Integer year);
}
