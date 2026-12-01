package com.fis.report.model;

import java.util.Locale;

/** Định dạng xuất báo cáo (dùng chung viewer N-S và API dịch vụ E-W). */
public enum ExportFormat {

    PDF("pdf", "application/pdf"),
    XLSX("xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"),
    XLS("xls", "application/vnd.ms-excel"),
    DOCX("docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document"),
    CSV("csv", "text/csv; charset=UTF-8"),
    HTML("html", "text/html; charset=UTF-8");

    private final String ext;
    private final String mimeType;

    ExportFormat(String ext, String mimeType) {
        this.ext = ext;
        this.mimeType = mimeType;
    }

    public String ext() {
        return ext;
    }

    public String mimeType() {
        return mimeType;
    }

    /** Parse tên định dạng (không phân biệt hoa thường); null nếu không hợp lệ. */
    public static ExportFormat fromString(String value) {
        if (value == null) {
            return null;
        }
        try {
            return ExportFormat.valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
