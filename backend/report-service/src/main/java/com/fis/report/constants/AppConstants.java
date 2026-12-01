package com.fis.report.constants;

/**
 * Hằng số dùng chung toàn ứng dụng.
 */
public final class AppConstants {

    private AppConstants() {
    }

    /** Trạng thái bản ghi. */
    public static final class Status {
        public static final String ACTIVE = "1";
        public static final String INACTIVE = "0";

        private Status() {
        }
    }

    /** Định dạng xuất báo cáo hỗ trợ. */
    public static final class DocType {
        public static final String PDF = "pdf";
        public static final String XLSX = "xlsx";
        public static final String XLS = "xls";
        public static final String DOCX = "docx";
        public static final String CSV = "csv";
        public static final String HTML = "html";

        private DocType() {
        }
    }
}
