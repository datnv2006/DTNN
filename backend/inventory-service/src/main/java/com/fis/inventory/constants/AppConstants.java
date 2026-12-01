package com.fis.inventory.constants;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/**
 * Hằng số của inventory-service. Khối Thẻ kho / Thẻ kiểm kê chép từ
 * {@code config-engine-service/.../AppConstants} khi chuyển 2 chức năng sang đây (2026-09-29) —
 * giá trị PHẢI khớp bản bên đó vì cùng đọc/ghi bảng dùng chung ({@code DOC_HEADER},
 * {@code DOCUMENT_LINK}, AP_DOMAIN {@code APPROVE_STATUS}).
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class AppConstants {

    /**
     * Giá trị hợp lệ của {@code DOC_SIGNATURE.OWNER_TABLE}. Chỉ còn 2 — mô hình chứng từ động gộp
     * mọi chứng từ về {@code DOC_HEADER}; {@code REPORT_INSTANCE} khai ở đây để biết nó tồn tại,
     * luồng ký của nó nằm ở {@code report-service}.
     */
    public static final class DocOwnerTable {
        private DocOwnerTable() {
        }
        public static final String DOC_HEADER = "DOC_HEADER";
        public static final String REPORT_INSTANCE = "REPORT_INSTANCE";
        /** Thẻ kiểm kê / Thẻ kho — dùng khi trình ký ngoài hệ thống đính kèm file (DOCUMENT_LINK đa hình). */
        public static final String STOCK_CARD = "STOCK_CARD";
    }

    /**
     * Chiều chứng từ (cột DIRECTION). Từ 2026-09-22 service phục vụ CẢ HAI chiều
     * (gộp import-service + export-service) nên chiều phải do client gửi, KHÔNG ép cứng nữa.
     * Đọc mà bỏ trống chiều là trả lẫn cả 2 chiều — xem {@code requireDirection}.
     */
    public static final class Direction {
        private Direction() {
        }
        public static final String IMPORT = "IMPORT";
        public static final String EXPORT = "EXPORT";

        public static boolean hopLe(String direction) {
            return IMPORT.equals(direction) || EXPORT.equals(direction);
        }
    }

    /**
     * Trạng thái luồng duyệt (cột APPROVAL_STATUS, danh mục AP_DOMAIN TYPE=APPROVE_STATUS).
     * Mã tiếng Việt không dấu là mã đang dùng trong DB, đừng đổi sang tiếng Anh.
     */
    public static final class ApprovalStatus {
        private ApprovalStatus() {
        }
        public static final String DRAFT = "DuThao";
        public static final String PENDING = "ChoDuyet";
        public static final String APPROVED = "DaDuyet";
        public static final String REJECTED = "TuChoi";
        public static final String CANCELLED = "DaHuy";
    }

    /** Vai trò liên kết tài liệu (DOCUMENT_LINK.LINK_ROLE). */
    public static final class DocLinkRole {
        private DocLinkRole() {
        }
        public static final String LEGAL_BASIS = "LEGAL_BASIS";
        public static final String ATTACHMENT = "ATTACHMENT";
        public static final String EXTERNAL_APPROVAL = "EXTERNAL_APPROVAL";
        /** Văn bản hệ thống sinh từ mẫu (vd. Thẻ kho S21-H) — cùng giá trị config-engine-service dùng cho biên bản. */
        public static final String GENERATED_DOCUMENT = "GENERATED_DOCUMENT";

        /** Vai trò người dùng được tự gắn qua API; các vai trò còn lại do luồng duyệt ghi. */
        public static final java.util.Set<String> USER_LINKABLE = java.util.Set.of(ATTACHMENT, LEGAL_BASIS);
    }

    /**
     * Hình thức gửi duyệt/ký (cột {@code DOC_HEADER.SIGN_SUBMIT_MODE}). Chỉ 2 giá trị theo đúng
     * yêu cầu hiện tại của PM (task.txt: "ký trong hệ thống" / "ký ngoài hệ thống"). {@code DocDecision}
     * bên export-service cũ (nhánh {@code thuongtd6/feat/qlnh}, chưa merge) có thêm giá trị thứ 3
     * {@code EXT_SYSTEM} — để ngỏ, hỏi BA nếu sau này cần, không tự thêm.
     */
    public static final class SignSubmitMode {
        private SignSubmitMode() {
        }
        public static final String INTERNAL = "INTERNAL";
        public static final String EXTERNAL = "EXTERNAL";
    }

    /**
     * Tham số do màn Số dư khởi tạo (config-engine, {@code OpeningBalanceConstants}) ghi vào AP_DOMAIN — giữ cùng giá trị
     * với bên đó.
     */
    public static final class OpeningBalanceParam {
        private OpeningBalanceParam() {
        }
        public static final String TYPE = "OPENING_BALANCE_PARAM";
        /** Ngày khởi tạo hệ thống (yyyy-MM-dd) — một mốc chung toàn hệ thống. */
        public static final String CODE_OPENING_DATE = "OPENING_DATE";
        /** Mã các Loại hàng có Tích lượng kho sử dụng (m²), cách nhau dấu phẩy. */
        public static final String CODE_AREA_CATEGORY_CODES = "AREA_CATEGORY_CODES";
    }

    /**
     * Tham số N / M dùng chung 4 màn Bộ/Ngành (Tồn kho ban đầu · Nhập · Xuất · Chất lượng), khai ở
     * AP_DOMAIN {@code TYPE='BO_NGANH_PARAM'} (database-design.md X130). Mọi chỗ đọc N/M
     * (Nhập/Xuất qua {@code MinistryCatalogService}, Tồn kho ban đầu) phải dùng hằng này.
     */
    public static final class MinistryParam {
        private MinistryParam() {
        }
        public static final String TYPE = "BO_NGANH_PARAM";
        /** N — khoảng ngày hợp lệ khi nhập liệu. */
        public static final String CODE_DATE_RANGE_DAYS = "VALID_DAYS";
        /** M — hạn khóa Sửa/Xóa tính từ ngày tạo. */
        public static final String CODE_LOCK_DAYS = "LOCK_DAYS";
        /** Thiếu cấu hình / sai định dạng ⇒ 7 (BA 26/10). */
        public static final int DEFAULT_DAYS = 7;
    }
}
