package com.fis.feed.schema;

import java.util.Map;
import java.util.Optional;

/** Nguồn sự thật về bảng/cột (data dictionary). Tách interface để test dùng CSDL nhúng không có USER_TAB_COLUMNS. */
public interface ColumnCatalog {

    /** TÊN CỘT HOA → DATA_TYPE; rỗng nếu bảng không tồn tại. {@code table} là tên đã chuẩn hoá. */
    Map<String, String> columns(String table);

    /** Cột khoá chính nếu bảng có khoá chính MỘT cột. */
    Optional<String> primaryKey(String table);

    /** Quên cache. */
    void refresh();
}
