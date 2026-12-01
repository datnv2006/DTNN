package com.fis.inventory.config;

import jakarta.annotation.PostConstruct;
import org.apache.poi.openxml4j.util.ZipSecureFile;
import org.apache.poi.util.IOUtils;
import org.springframework.context.annotation.Configuration;

/**
 * Giới hạn POI cho các file Excel người dùng tải lên (Nhập từ file của màn Bộ/Ngành…): chặn zip-bomb / file giải nén phình
 * quá lớn. Đặt riêng cho inventory-service, không sửa thư viện dùng chung.
 */
@Configuration
public class ExcelSecurityConfig {

    /** Một mục trong gói .xlsx sau khi giải nén tối đa 50MB (mặc định POI: 4GB). */
    public static final long MAX_ENTRY_SIZE = 50L * 1024 * 1024;
    /** Tỉ lệ nén tối thiểu chấp nhận được (nén quá mạnh ⇒ nghi zip-bomb); mặc định POI 0.01. */
    public static final double MIN_INFLATE_RATIO = 0.02;
    /** Mảng byte lớn nhất POI được cấp phát khi đọc file. */
    public static final int MAX_BYTE_ARRAY = 50 * 1024 * 1024;

    @PostConstruct
    void limitPoi() {
        ZipSecureFile.setMaxEntrySize(MAX_ENTRY_SIZE);
        ZipSecureFile.setMinInflateRatio(MIN_INFLATE_RATIO);
        IOUtils.setByteArrayMaxOverride(MAX_BYTE_ARRAY);
    }
}
