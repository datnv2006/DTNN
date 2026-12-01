package com.fis.configengine.constants;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * @author Phuc Vu Minh
 * @since 18/08/2025
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class AppConstants {

    /**
     * Pattern ngày tháng dùng trong hệ thống.
     */
    public static final String DATE_FORMATTER_PATTERN = "dd/MM/yyyy";

    /**
     * Pattern ngày tháng giờ dùng trong hệ thống.
     */
    public static final String DATE_TIME_FORMATTER_PATTERN = "dd/MM/yyyy HH:mm:ss";

    /**
     * Khoá {@code DOC_ATTR} lưu loại hàng ({@code GOODS_CATEGORY.CATEGORY_CODE}: LT, MUOI, VT-CHCN) của chứng từ.
     * DOC_HEADER không có cột hàng hóa và {@code PROCESS_KEY} gộp Lương thực với Muối, nên mã loại hàng người dùng chọn
     * lúc lập ({@code DocHeaderDto.categoryCode}) được ghi vào đây để biết lại chứng từ thuộc loại hàng nào.
     */
    public static final String GOODS_CATEGORY_ATTR_KEY = "GOODS_CATEGORY_CODE";

    /**
     * Loại văn bản được sinh ra.
     */
    public static final String GENERATE_DOCUMENT_TYPE = "GENERATED";

    /**
     * Loại đối tượng văn bản được sinh ra.
     */
    public static final String DOC_HEADER_OBJECT_TYPE = "DOC_HEADER";
    
    /**
     * Vai trò liên kết văn bản được sinh ra.
     */
    public static final String GENERATED_DOCUMENT_LINK_ROLE = "GENERATED_DOCUMENT";

    /**
     * Bản văn bản mang chữ ký tới thời điểm hiện tại của vòng trình (thay mới sau mỗi cấp ký).
     * Bản {@link #GENERATED_DOCUMENT_LINK_ROLE} lúc gửi duyệt được giữ nguyên làm vết và làm mốc vòng trình.
     */
    public static final String GENERATED_SIGNED_DOCUMENT_LINK_ROLE = "GENERATED_SIGNED_DOCUMENT";

    /**
     * Thư mục (group path) trên MinIO chứa văn bản sinh từ mẫu.
     */
    public static final String GENERATED_DOCS_STORAGE_GROUP = "generated-docs";

    /** Định dạng xuất bản của {@code DOC_TYPE.OUTPUT_FORMAT}. */
    @NoArgsConstructor(access = AccessLevel.PRIVATE)
    public static final class DocOutputFormat {
        public static final String PDF = "PDF";
        public static final String DOCX = "DOCX";
    }

    /**
     * Công cụ sinh văn bản của {@code DOC_TYPE.TEMPLATE_ENGINE} — {@code DOCX} thay {@code ${KEY}}
     * bằng docx4j (xem {@code DocumentGenerator}), {@code JASPER} compile/fill file {@code .jrxml}.
     */
    @NoArgsConstructor(access = AccessLevel.PRIVATE)
    public static final class TemplateEngine {
        public static final String DOCX = "DOCX";
        public static final String JASPER = "JASPER";
    }

    /**
     * Tiền tố tên tham số Jasper mang datasource của một lưới KHÔNG phải lưới chính (lưới đầu tiên
     * đưa thẳng làm datasource chính của report; các lưới còn lại — nếu có — nằm trong subreport,
     * JRXML tự đọc qua {@code $P{GRID_<GRID_KEY>}}).
     */
    public static final String JASPER_GRID_PARAM_PREFIX = "GRID_";

    /** Nguồn lấy giá trị của {@code DOC_TEMPLATE_FIELD.SOURCE_KIND} khi sinh văn bản từ mẫu. */
    @NoArgsConstructor(access = AccessLevel.PRIVATE)
    public static final class TemplateFieldSourceKind {
        public static final String HEADER = "HEADER";
        public static final String ATTR = "ATTR";
        public static final String GRID_ATTR = "GRID_ATTR";
        public static final String SIGNATURE = "SIGNATURE";
        public static final String SYSTEM = "SYSTEM";
    }

    /** Phép biến đổi giá trị của {@code DOC_TEMPLATE_FIELD.TRANSFORM} trước khi điền vào mẫu. */
    @NoArgsConstructor(access = AccessLevel.PRIVATE)
    public static final class TemplateFieldTransform {
        public static final String UPPER = "UPPER";
        public static final String LOWER = "LOWER";
        public static final String NUMBER_TO_WORDS = "NUMBER_TO_WORDS";
        public static final String DATE_VI = "DATE_VI";
        public static final String ROW_INDEX = "ROW_INDEX";
        /**
         * Ô chọn lưu MÃ/ID ({@code DOC_ATTR.VALUE}) — in ra nhãn của lựa chọn đó (tên kho, tên đơn vị, "Đạt"…)
         * thay vì mã. Tra theo nguồn của khoá ({@code SQL}/{@code API}/{@code AP_DOMAIN}), xem {@code DocOptionLabelResolver}.
         */
        public static final String OPTION_LABEL = "OPTION_LABEL";
        /**
         * {@code MARK:<giá trị>} — in {@link #MARK_SYMBOL} khi ô bằng giá trị đó (bỏ khoảng trắng thừa, không phân biệt hoa
         * thường), ngược lại để trống. Dùng cho bảng in 2 cột đánh dấu (Có / Không có, Đạt / Không đạt): mỗi cột một
         * placeholder trỏ cùng ô. Ghép sau OPTION_LABEL thì so theo nhãn: {@code OPTION_LABEL+MARK:Đạt}.
         */
        public static final String MARK_PREFIX = "MARK:";
        public static final String MARK_SYMBOL = "X";
        /**
         * {@code JOIN:<dấu nối>} trên dòng có {@code GRID_KEY} — placeholder thành ô ĐẦU VĂN BẢN (không nhân dòng), giá
         * trị = mọi dòng lưới ghép bằng dấu nối (lấy nguyên văn sau {@code JOIN:}, kể cả khoảng trắng, không được chứa
         * {@code +}; {@code JOIN} trần
         * = {@link #JOIN_DEFAULT_SEPARATOR}). Có {@code FIELD_KEY}: ghép ô đó của từng dòng (bỏ ô trống). Không có
         * {@code FIELD_KEY}: {@code DEFAULT_TEXT} là mẫu một dòng chứa placeholder khác cùng lưới, vd
         * {@code ${HS_LOAI} số: ${HS_SO} ngày ${HS_NGAY}}; dòng mà mọi ô được nhắc tới đều trống thì bỏ.
         */
        public static final String JOIN = "JOIN";
        public static final String JOIN_PREFIX = "JOIN:";
        public static final String JOIN_DEFAULT_SEPARATOR = "; ";
        /** Ghép nhiều biến đổi trong một ô cấu hình, áp lần lượt từ trái sang phải: {@code OPTION_LABEL+UPPER}. */
        public static final String COMBINE_SEPARATOR = "+";
    }

    /** Biến hệ thống hợp lệ khi {@code DOC_TEMPLATE_FIELD.SOURCE_KIND=SYSTEM}. */
    @NoArgsConstructor(access = AccessLevel.PRIVATE)
    public static final class TemplateFieldSystemKey {
        public static final String CURRENT_DATE = "CURRENT_DATE";
        public static final String CURRENT_DATETIME = "CURRENT_DATETIME";
        public static final String CURRENT_USER = "CURRENT_USER";
    }

    /**
     * Định dạng ngày tiếng Việt đầy đủ ("ngày dd tháng MM năm yyyy"), dùng cho transform
     * {@code DATE_VI} khi sinh văn bản mẫu. Tham số của {@link String#format}: ngày, tháng, năm.
     */
    public static final String VIETNAMESE_DATE_FORMAT = "ngày %02d tháng %02d năm %d";

    /** Chữ số tiếng Việt 0-9, dùng khi đọc số tiền bằng chữ (transform {@code NUMBER_TO_WORDS}). */
    public static final List<String> VIETNAMESE_DIGIT_WORDS = List.of(
            "không", "một", "hai", "ba", "bốn", "năm", "sáu", "bảy", "tám", "chín"
    );

    /**
     * Tên đơn vị nhóm 3 chữ số khi đọc số tiền bằng chữ, theo thứ tự từ nhóm thấp (đơn vị) lên
     * nhóm cao (nghìn/triệu/tỷ/nghìn tỷ/triệu tỷ).
     */
    public static final List<String> VIETNAMESE_NUMBER_UNIT_GROUPS =
            List.of("", " nghìn", " triệu", " tỷ", " nghìn tỷ", " triệu tỷ");

    /** {@code DOC_FIELD_RULE.RULE_KIND} — loại luật validate (xem thiet-ke-database.md §4.2/§8). */
    @NoArgsConstructor(access = AccessLevel.PRIVATE)
    public static final class FieldRuleKind {
        public static final String REQUIRED = "REQUIRED";
        public static final String MIN = "MIN";
        public static final String MAX = "MAX";
        public static final String MIN_LEN = "MIN_LEN";
        public static final String MAX_LEN = "MAX_LEN";
        public static final String REGEX = "REGEX";
        public static final String COMPARE = "COMPARE";
        public static final String UNIQUE = "UNIQUE";
        /**
         * Trùng giá trị của một cột lưới với chứng từ cùng loại + cùng chiều CÙNG PHẠM VI, chỉ khi TẠO MỚI.
         * {@code RULE_PARAM} = danh sách khoá đầu form xác định phạm vi, lấy khoá đầu tiên có giá trị
         * (vd {@code CONTRACT_NO,DECISION_NO}: cùng hợp đồng, không có hợp đồng thì cùng quyết định).
         * Chứng từ Đã hủy / Từ chối không tính là trùng.
         */
        public static final String UNIQUE_SCOPED = "UNIQUE_SCOPED";
        /**
         * Cột lưới số: tổng cột theo khoá dòng trên mọi chứng từ cùng loại + cùng chiều CÙNG PHẠM VI (gồm chứng từ đang lưu,
         * trừ bản Đã hủy) không vượt cột giới hạn {@code COMPARE_FIELD} của dòng. RULE_PARAM =
         * {@code <khoá phạm vi,…>;<cột khoá dòng>} — vd nhiều Lệnh nhập kho cùng hàng, tổng ≤ SL trên hợp đồng.
         */
        public static final String SUM_SCOPED = "SUM_SCOPED";
        public static final String EXPR = "EXPR";
    }

    /**
     * {@code DOC_FIELD_RULE.COMPARE_OP} — chuẩn lưu ở category-service là chữ viết tắt, không phải
     * ký hiệu toán học (xem javadoc {@code DocFieldValidationService#compareOk}).
     */
    @NoArgsConstructor(access = AccessLevel.PRIVATE)
    public static final class FieldCompareOp {
        public static final String GT = "GT";
        public static final String GTE = "GTE";
        public static final String LT = "LT";
        public static final String LTE = "LTE";
        public static final String EQ = "EQ";
        public static final String NE = "NE";
    }

    /** {@code DOC_FIELD_KEY.DATA_TYPE} các giá trị cần ép kiểu riêng trước khi so sánh trong validate. */
    @NoArgsConstructor(access = AccessLevel.PRIVATE)
    public static final class FieldDataType {
        public static final String DATE = "DATE";
        public static final String NUMBER = "NUMBER";
    }

    /** {@code DOC_FIELD_RULE.SEVERITY} — mức độ khi vi phạm luật. */
    @NoArgsConstructor(access = AccessLevel.PRIVATE)
    public static final class RuleSeverity {
        public static final String WARN = "WARN";
    }

    /** Hàm tổng hợp hỗ trợ trong {@code RULE_KIND=EXPR} (xem javadoc {@code DocFieldValidationService}). */
    @NoArgsConstructor(access = AccessLevel.PRIVATE)
    public static final class ExprAggregateFunction {
        public static final String ROW_COUNT = "ROW_COUNT";
        public static final String SUM = "SUM";
        public static final String COUNT_DISTINCT = "COUNT_DISTINCT";
    }


    // ========== STATUS CONSTANTS ==========
    public static final class Status {
        private Status() {
        }
        public static final String INACTIVE = "0";
        public static final int INACTIVE_CODE = 0;
        public static final int ACTIVE_CODE = 1;

        /** STATUS NULL coi như đang dùng (cột mặc định 1). */
        public static boolean isActive(Integer status) {
            return status == null || status != INACTIVE_CODE;
        }
    }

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
    }

    /** Vai ký của dòng Từ chối không gắn bước Flowable (cùng quy ước sổ bảo quản bên inventory-service). */
    public static final String SIGN_ROLE_APPROVER = "APPROVER";

    /**
     * Chiều chứng từ (cột DIRECTION). Từ 2026-09-22 service phục vụ CẢ HAI chiều
     * (gộp import-service + export-service) nên chiều phải do client gửi, KHÔNG ép cứng nữa.
     * Đọc mà bỏ trống chiều là trả lẫn cả 2 chiều — xem {@code requireDirection}.
     */
    public static final class Direction {
        private Direction() { }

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
        private ApprovalStatus() { }

        public static final String DRAFT = "DuThao";
        public static final String PENDING = "ChoDuyet";
        public static final String APPROVED = "DaDuyet";
        public static final String REJECTED = "TuChoi";
        public static final String CANCELLED = "DaHuy";
        public static final String ROLE_DOMAIN_TYPE = "APPROVE_STATUS_ROLE";
        public static final String ROLE_EXPIRED = "EXPIRED";
    }

    /**
     * Trạng thái thực hiện của Quyết định (0-thiet-ke-tong-quan.md §4.3.1) — SUY RA lúc đọc từ liên kết
     * DOC_CROSS_REF vai {@link #DECISION_LINK_TYPE} và sự kiện "Kết thúc nhập hàng"; không lưu, không sửa tay.
     */
    @NoArgsConstructor(access = AccessLevel.PRIVATE)
    public static final class ExecutionStatus {
        public static final String NOT_STARTED = "ChuaThucHien";
        public static final String IN_PROGRESS = "DangThucHien";
        public static final String COMPLETED = "HoanThanh";
        /** Khoá hệ thống trong DOC_ATTR — thời điểm Kết thúc nhập hàng; client không ghi được. */
        public static final String FINISHED_AT_ATTR = "EXEC_FINISHED_AT";
        /** Khoá hệ thống trong DOC_ATTR của QĐ đầu nhánh — Lý do không nhập đủ chỉ tiêu, chỉ ghi khi Kết thúc nhập hàng. */
        public static final String SHORTFALL_REASON_ATTR = "IMPORT_SHORTFALL_REASON";
        /**
         * Khoá hệ thống trong DOC_ATTR của QĐ sinh nhánh — Chi cục đã "Bắt đầu thực hiện nhập hàng" (id cách nhau dấu
         * phẩy, 0-thiet-ke-tong-quan.md:308); chỉ ghi qua API Bắt đầu thực hiện.
         */
        public static final String STARTED_BRANCHES_ATTR = "EXEC_STARTED_BRANCHES";
        /**
         * Khoá hệ thống trong DOC_ATTR của QĐ sinh nhánh — Chi cục đã Kết thúc nhập hàng khi nhánh không có QĐ Chi cục
         * (QĐ lập ở Quản lý văn bản, có thể chưa có): JSON {@code {"<id Chi cục>": {"at": "...", "reason": "..."}}}.
         */
        public static final String FINISHED_BRANCHES_ATTR = "EXEC_FINISHED_BRANCHES";
        /**
         * Khoá hệ thống trong DOC_ATTR của QĐ xuất cấp Chi cục — đã bấm "+" mở bộ hồ sơ của nhánh
         * (quyet-dinh-xuat-giao-nhiem-vu.md:71). Chỉ để cây hiện bộ chứng từ, KHÔNG tính vào Trạng thái thực hiện (§6.1).
         */
        public static final String DOCS_OPENED_ATTR = "EXEC_DOCS_OPENED";
        /**
         * Khoá hệ thống trong DOC_ATTR: tài khoản đã cập nhật kết quả duyệt ngoài (gửi duyệt bên ngoài) — người duy nhất
         * được Hủy chứng từ duyệt ngoài (quy-uoc-ql-nk.md:87, BA chốt vòng 8 Q8). Client không ghi được.
         */
        public static final String EXT_APPROVED_BY_ATTR = "EXT_APPROVAL_UPDATED_BY";
        /** Vai liên kết chứng từ → Quyết định (DOC_CROSS_REF.LINK_TYPE). */
        public static final String DECISION_LINK_TYPE = "DECISION";
        /** Vai liên kết văn bản thay thế → văn bản bị thay thế (DOC_CROSS_REF.LINK_TYPE, thiết kế DB X100). */
        public static final String REPLACED_LINK_TYPE = "REPLACED_DOC";
    }

    /** Vai trò liên kết tài liệu (DOCUMENT_LINK.LINK_ROLE). */
    public static final class DocLinkRole {
        private DocLinkRole() { }

        public static final String LEGAL_BASIS = "LEGAL_BASIS";
        public static final String ATTACHMENT = "ATTACHMENT";
        public static final String EXTERNAL_APPROVAL = "EXTERNAL_APPROVAL";

        /** Vai trò người dùng được tự gắn qua API; các vai trò còn lại do luồng duyệt ghi. */
        public static final java.util.Set<String> USER_LINKABLE = java.util.Set.of(ATTACHMENT, LEGAL_BASIS);
    }

    /**
     * Hình thức gửi duyệt/ký (cột {@code DOC_HEADER.SIGN_SUBMIT_MODE}). Chỉ 2 giá trị theo đúng
     * yêu cầu hiện tại của PM (task.txt: "ký trong hệ thống" / "ký ngoài hệ thống"). {@code DocDecision}
     * bên export-service cũ (nhánh {@code thuongtd6/feat/qlnh}, chưa merge) có thêm giá trị thứ 3
     * {@code EXT_SYSTEM} — để ngỏ, hỏi BA nếu sau này cần, không tự thêm.
     */
    @NoArgsConstructor(access = AccessLevel.PRIVATE)
    public static final class SignSubmitMode {
        public static final String INTERNAL = "INTERNAL";
        public static final String EXTERNAL = "EXTERNAL";
        /** Gửi thẳng sang hệ thống thứ 3 ký (QLVB) theo DOC_TYPE.EXT_SIGN_ENDPOINT; bên kia callback trả kết quả. */
        public static final String EXT_SYSTEM = "EXT_SYSTEM";
    }

    /** Kết quả ký của một bước duyệt (DOC_SIGNATURE.SIGN_RESULT). */
    @NoArgsConstructor(access = AccessLevel.PRIVATE)
    public static final class SignResult {
        public static final String SIGNED = "SIGNED";
        public static final String REJECTED = "REJECTED";
    }
}
