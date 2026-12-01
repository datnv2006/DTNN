package com.fis.file.constants;

/**
 * @author Phuc Vu Minh
 * @since 07/09/2025
 */
public enum FileStorageProvider {
    
    /**
     * MinIO server (S3-compatible).
     */
    MINIO(false),
    
    /**
     * AWS S3.
     */
    S3(false),
    
    /**
     * Ceph RADOS Gateway (RGW) — S3-compatible, served by {@code S3FileStorage}.
     *
     * <p>Mặc định bật path-style: RGW chỉ hiểu virtual-host style
     * ({@code http://<bucket>.host/key}) khi cụm có wildcard DNS và đã đặt {@code rgw_dns_name}.
     * Lab và phần lớn cài đặt nội bộ không có wildcard DNS, nên để mặc định {@code false} là mọi
     * request fail. Đặt {@code path-style: false} tường minh trong cấu hình nếu cụm prod có
     * wildcard DNS.</p>
     *
     * @since 22/08/2026
     */
    CEPH(true);
    
    private final boolean pathStyleByDefault;
    
    FileStorageProvider(boolean pathStyleByDefault) {
        this.pathStyleByDefault = pathStyleByDefault;
    }
    
    /**
     * Mặc định cho {@code path-style} khi cấu hình không khai tường minh.
     *
     * @return {@code true} nếu phương ngữ S3 của provider này cần path-style addressing
     */
    public boolean isPathStyleByDefault() {
        return pathStyleByDefault;
    }
}
