package com.fis.feed.model;

/**
 * Một bản ghi nguồn vừa đổi trong transaction. {@code ref} có thể null (DOC/REPORT: áp cho mọi cấu hình cùng loại,
 * reader tự lọc theo loại chứng từ/báo cáo); với TABLE {@code ref} = tên bảng vật lý HOA.
 */
public record FeedChange(String kind, String ref, String key, boolean deleted) {

    /** REPORT xoá cứng: {@code ref} = {@code #<REPORT_CONFIG_ID>} (mã báo cáo tra sau commit, không tra trong flush). */
    public static final String REPORT_CONFIG_REF_PREFIX = "#";
}
