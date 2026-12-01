package com.fis.report.constants;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.util.Set;

/**
 * Hằng số DÙNG CHUNG cho mọi báo cáo chất lượng (gạo nhập kho, thóc nhập kho…).
 *
 * <p>Không đặt ở đây thứ gì riêng của một báo cáo. CLGNK đã chuyển sang engine (spec 003): mã và nghiệp vụ riêng
 * nằm ở cấu hình {@code REPORT_CONFIG} và package {@code PCK_RPT_QUALITY_RECEIPT}.</p>
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ReportQualityConstants {

    /** TYPE đợt nhập theo sheet BA "Danh mục dùng chung" (IMP_BATCH_PARAM: 1..5). */
    public static final String BATCH_DOMAIN_TYPE = "IMP_BATCH_PARAM";
    /** TYPE cũ (DOT1..DOT4) — chỉ ĐỌC trong lúc dữ liệu chưa chuyển sang {@link #BATCH_DOMAIN_TYPE}. */
    public static final String LEGACY_BATCH_DOMAIN_TYPE = "DOTNHAP";
    public static final int BATCH_CODE_MAX_LENGTH = 100;
    /** Độ dài tối đa của Lý do từ chối / Lý do hủy nhập ở popup (BA chung: 500 ký tự). */
    public static final int REASON_MAX_LENGTH = 500;

    /** Các trạng thái còn hiệu lực: đơn vị đã có bản ở một trong các trạng thái này thì không được lập trùng. */
    public static final Set<String> ACTIVE_APPROVAL_STATUSES = Set.of(
            ApprovalStatus.DRAFT,
            ApprovalStatus.PENDING,
            ApprovalStatus.APPROVED);

    /** Nguồn số liệu của biểu mẫu: dữ liệu hệ thống, báo cáo cấp dưới đã duyệt, hoặc chính bản đã lưu. */
    @NoArgsConstructor(access = AccessLevel.PRIVATE)
    public static final class Source {
        public static final String SYSTEM = "SYSTEM";
        public static final String SIGNED = "SIGNED";
        public static final String INSTANCE = "INSTANCE";
    }

    /** Tên tham số truyền vào biểu mẫu; nhóm {@code P_*} do service đặt, không nhận từ người dùng. */
    @NoArgsConstructor(access = AccessLevel.PRIVATE)
    public static final class Parameter {
        public static final String PERIOD_TYPE = "CHUKYBC";
        public static final String YEAR = "NAM";
        /** Mã đợt nhập từ danh mục {@link #BATCH_DOMAIN_TYPE}; lưu cùng {@code PARAM_JSON} của bản báo cáo. */
        public static final String BATCH = "DOT_NHAP";
        /** Tên hiện hành của mã đợt, dùng để hiển thị trên biểu mẫu; không lưu cùng bản báo cáo. */
        public static final String BATCH_NAME = "DOT_NHAP_NAME";
        public static final String ORG_ID = "P_DON_VI";
        public static final String SOURCE = "P_NGUON";
        public static final String INSTANCE_ID = "P_INSTANCE_ID";
        public static final String REPORT_NUMBER = "P_SO_BAO_CAO";
        public static final String CREATOR_LEVEL = "P_CAP_NGUOI_LAP";
        public static final String LOCATION = "P_DIA_DIEM";
        public static final String SIGNED_TITLE = "P_DA_KY";
        public static final String CREATOR_NAME = "P_TEN_NGUOI_LAP";
        /** Họ tên khối ký giữa (Trưởng phòng KTBQ / Trưởng ban KHCN). */
        public static final String CHECKER_NAME = "P_TEN_NGUOI_KIEM_TRA";
        /** Họ tên khối ký cuối (Thủ trưởng đơn vị / Trưởng điểm kho). */
        public static final String HEAD_NAME = "P_TEN_THU_TRUONG";
        /** Các dòng đơn vị ở đầu trái biểu mẫu, mỗi dòng cách nhau bằng ký tự xuống dòng. */
        public static final String HEADER_LINES = "P_DONG_DAU";
        public static final String SEQUENCE = "P_STT";
        public static final String ORG_CODE = "P_MA_DON_VI";
        public static final String DEPARTMENT_CODE = "P_MA_PHONG";
    }

    /** Cấp đơn vị theo {@code WAREHOUSE.WH_LEVEL}: Cục / Chi cục / Điểm kho / Kho. */
    @NoArgsConstructor(access = AccessLevel.PRIVATE)
    public static final class UnitLevel {
        public static final String DEPT = "DEPT";
        public static final String BRANCH = "BRANCH";
        public static final String SITE = "SITE";
        public static final String BUILDING = "BUILDING";
    }
}
