package com.business.common.service.support;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Bảng quy mã cũ → mã mới của các danh mục AP_DOMAIN đã đổi theo sheet BA "Danh mục dùng chung" (01/11/2026), dùng chung
 * cho mọi service. Quy tắc chuyển tiếp: ĐỌC/LỌC nhận cả hai bộ mã, GHI mã mới — xem {@link LegacyCodeAlias}.
 * Bỏ nhánh mã cũ sau 1 sprint (bước 6 kế hoạch đồng bộ AP_DOMAIN).
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class SheetLegacyCodes {

    /** CAT_STATUS — Trạng thái danh mục: 1 Hiệu lực · 0 Hết hiệu lực · 3 Chưa hiệu lực. Chỉ mã 0 bị khóa sửa/xóa. */
    public static final class CatStatus {
        public static final int ACTIVE = 1;
        public static final int INACTIVE = 0;
        public static final int NOT_YET_EFFECTIVE = 3;

        /** Còn sửa/xóa được: Hiệu lực (1) và Chưa hiệu lực (3); Hết hiệu lực (0) hoặc rỗng thì không. */
        public static boolean isEditable(Integer status) {
            return status != null && (status == ACTIVE || status == NOT_YET_EFFECTIVE);
        }

        /** Nhãn hiển thị (file xuất): mã lạ/rỗng tính là Hết hiệu lực như trước. */
        public static String label(Integer status) {
            if (status != null && status == ACTIVE) {
                return "Hiệu lực";
            }
            return status != null && status == NOT_YET_EFFECTIVE ? "Chưa hiệu lực" : "Hết hiệu lực";
        }

        private CatStatus() { }
    }

    /** DATA_TYPE — Kiểu dữ liệu của thuộc tính/chỉ tiêu: SO · CHUOI · DATE · YES/NO · LIST-1 · LIST-N · CHECKBOX. */
    public static final class DataType {
        public static final String NUMBER = "SO";
        public static final String TEXT = "CHUOI";
        public static final String DATE = "DATE";
        public static final String BOOL = "YES/NO";
        public static final String DROPDOWN = "LIST-1";
        public static final String MULTISELECT = "LIST-N";
        public static final String CHECKLIST = "CHECKBOX";
        // Tên cũ (mã trước khi đổi theo sheet BA) — dùng cho ALIAS và nhận diện chữ nhập.
        private static final String LEGACY_DROPDOWN = "DROPDOWN";
        private static final String LEGACY_MULTISELECT = "MULTISELECT";
        private static final String LEGACY_CHECKLIST = "CHECKLIST";
        public static final LegacyCodeAlias ALIAS = LegacyCodeAlias.of(
                "NUMBER", NUMBER, "TEXT", TEXT, "BOOL", BOOL,
                LEGACY_DROPDOWN, DROPDOWN, LEGACY_MULTISELECT, MULTISELECT, LEGACY_CHECKLIST, CHECKLIST);

        /** Các cách viết khác (mã cũ + chữ tiếng Việt từ file nhập) của từng mã mới, viết HOA. */
        private static final Map<String, List<String>> SPELLINGS = Map.of(
                NUMBER, List.of("NUMBER", "SỐ"),
                TEXT, List.of("TEXT", "CHU", "CHUỖI", "STRING"),
                DATE, List.of("NGAY", "NGÀY"),
                BOOL, List.of("BOOL", "BOOLEAN", "CÓ/KHÔNG", "CO/KHONG"),
                DROPDOWN, List.of(LEGACY_DROPDOWN, "DANH SÁCH (CHỌN 1)", "DANH SACH (CHON 1)", "CHỌN 1", "CHON 1"),
                MULTISELECT, List.of(LEGACY_MULTISELECT, "DANH SÁCH (CHỌN NHIỀU)", "DANH SACH (CHON NHIEU)", "CHỌN NHIỀU",
                        "CHON NHIEU"),
                CHECKLIST, List.of(LEGACY_CHECKLIST, "CHECKLISTBOX"));

        /**
         * Quy mọi cách viết (mã mới, mã cũ, chữ tiếng Việt) về MÃ MỚI; rỗng → CHUOI; không nhận ra thì trả nguyên chữ
         * HOA để tầng gọi báo kiểu không hợp lệ.
         */
        public static String normalize(String raw) {
            if (raw == null || raw.isBlank()) {
                return TEXT;
            }
            String upper = raw.trim().toUpperCase();
            if (SPELLINGS.containsKey(upper)) {
                return upper;
            }
            for (Map.Entry<String, List<String>> entry : SPELLINGS.entrySet()) {
                if (entry.getValue().contains(upper)) {
                    return entry.getKey();
                }
            }
            if (upper.contains(LEGACY_DROPDOWN) || upper.contains("CHỌN 1")) {
                return DROPDOWN;
            }
            if (upper.contains(LEGACY_MULTISELECT) || upper.contains("CHỌN NHIỀU")) {
                return MULTISELECT;
            }
            return upper.contains(LEGACY_CHECKLIST) ? CHECKLIST : upper;
        }

        /** Mọi cách viết (HOA) có thể đang nằm trong cột cho cùng kiểu với {@code raw} — để lọc cả dữ liệu cũ lẫn mới. */
        public static List<String> variants(String raw) {
            String code = normalize(raw);
            List<String> all = new ArrayList<>();
            all.add(code);
            all.addAll(SPELLINGS.getOrDefault(code, List.of()));
            return all;
        }

        private DataType() { }
    }

    /** INDICATOR — Loại chỉ tiêu: 0 Cảm quan · 1 Kỹ thuật · 2 Hóa lý. VI_SINH, DIEU_KIEN_BQ chưa có mã mới ⇒ giữ nguyên. */
    public static final class Indicator {
        public static final LegacyCodeAlias ALIAS = LegacyCodeAlias.of(
                "CAM_QUAN", "0", "KY_THUAT", "1", "HOA_LY", "2", "AN_TOAN", "1", "DO_KIN", "1");

        private Indicator() { }
    }

    /** STORAGE_CHECK — Loại kiểm tra: 0 Hàng ngày · 1 tuần · 2 tháng · 3 quý · 4 năm · 5 Đột xuất. */
    public static final class StorageCheck {
        public static final String ADHOC = "5";
        public static final LegacyCodeAlias ALIAS = LegacyCodeAlias.of(
                "NGAY", "0", "TUAN", "1", "THANG", "2", "QUY", "3", "NAM", "4", "DOT_XUAT", ADHOC);

        private StorageCheck() { }
    }
}
