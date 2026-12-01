package com.fis.feed.model;

import java.util.Set;

/** Hằng của spec chốt: loại nguồn, chỗ đặt trường trong bản tin, tên cố định. */
public final class FeedKind {

    public static final String DOC = "DOC";
    public static final String TABLE = "TABLE";
    public static final String REPORT = "REPORT";
    public static final Set<String> KINDS = Set.of(DOC, TABLE, REPORT);

    public static final String SLOT_MAIN = "MAIN";
    public static final String SLOT_DATA = "DATA";
    public static final String SLOT_GRID = "GRID";
    public static final Set<String> SLOTS = Set.of(SLOT_MAIN, SLOT_DATA, SLOT_GRID);

    /** GRID_KEY cố định của số liệu {@code REPORT_INSTANCE_ATTR}. */
    public static final String REPORT_ROWS = "ROWS";

    /** Tên trường cố định của bản tin — TARGET_NAME không được trùng. */
    public static final Set<String> RESERVED_NAMES = Set.of(
            "bang", "ma_nguon", "khoa_nguon", "phien_ban", "ngay_cap_nhat_nguon",
            "da_xoa", "trang_thai_nguon", "du_lieu", "so_dong");

    private FeedKind() {
    }
}
