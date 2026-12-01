package com.fis.report.service.execution;

import com.fis.file.model.StoredObject;
import com.fis.file.service.FileStorageManager;
import com.fis.file.service.FileStorageService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.io.InputStream;

/**
 * Lớp mỏng bọc {@code library:fis-file} cho phân hệ báo cáo.
 *
 * <p>Bản gốc của repo {@code report-backend} tự viết một interface {@code FileStorage} + 2 cài đặt
 * (MinIO / ổ đĩa). Khi gộp vào đây thì bỏ hẳn — {@code fis-file} đã có sẵn MinIO/S3/Ceph, cấu hình
 * ở {@code backend.yml} khối {@code file.storages.*}.</p>
 *
 * <p><b>⚠ Bất đối xứng của {@code fis-file} mà lớp này tồn tại để che:</b> {@code put(...)} nhận
 * {@code basePath} và tự ghép tiền tố (cấu hình {@code base-path: report}), còn
 * {@code get/getStream/exists/delete} thì <b>KHÔNG</b> — chúng nhận thẳng khoá đầy đủ. Ghi
 * {@code template/config/1/x.jrxml} thì object nằm ở {@code report/template/config/1/x.jrxml};
 * đọc lại đúng chuỗi vừa truyền vào sẽ 404. Vì thế {@link #put} trả về
 * {@link StoredObject#getFullKey()} — <b>đó mới là khoá phải lưu xuống DB</b> và truyền lại cho
 * các thao tác đọc. Không có bước này thì mọi báo cáo đều lỗi "không đọc được template" (E2E
 * 2026-08-23 bắt được đúng lỗi này).</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ReportFileStorage {

    private final FileStorageManager storageManager;

    /**
     * Ghi nội dung theo object key tương đối.
     *
     * @return khoá ĐẦY ĐỦ (đã kèm {@code base-path}) — lưu chính chuỗi này xuống DB
     */
    public String put(String objectKey, byte[] content, String contentType) {
        StoredObject stored = storage().put(null, objectKey, content, contentType);
        return fullKeyOf(stored, objectKey);
    }

    /**
     * Ghi từ stream, không giữ toàn bộ nội dung trong RAM — dùng cho file kết quả lớn.
     * Bên gọi có trách nhiệm đóng {@code in}.
     *
     * @param size độ dài nội dung (byte); phải biết trước (vd {@code file.length()})
     * @return khoá ĐẦY ĐỦ (đã kèm {@code base-path})
     */
    public String put(String objectKey, InputStream in, long size, String contentType) {
        StoredObject stored = storage().putStream(null, objectKey, in, size, contentType);
        return fullKeyOf(stored, objectKey);
    }

    /** Đọc toàn bộ nội dung. {@code objectKey} phải là khoá ĐẦY ĐỦ do {@link #put} trả về. */
    public byte[] get(String objectKey) {
        return storage().get(null, objectKey);
    }

    /** Mở stream đọc; bên gọi có trách nhiệm đóng. Khoá ĐẦY ĐỦ. */
    public InputStream openStream(String objectKey) {
        return storage().getStream(null, objectKey);
    }

    public boolean exists(String objectKey) {
        return storage().exists(null, objectKey);
    }

    /** Xóa; không lỗi nếu object không tồn tại. */
    public void delete(String objectKey) {
        storage().delete(null, objectKey);
    }

    /** Tên provider đang dùng — phục vụ log/chẩn đoán. */
    public String provider() {
        return storage().getConfig().getProvider().name();
    }

    private String fullKeyOf(StoredObject stored, String fallback) {
        String fullKey = stored != null ? stored.getFullKey() : null;
        if (fullKey == null || fullKey.isBlank()) {
            // Provider nào không điền fullKey thì coi như không có base-path.
            log.warn("Kho lưu trữ không trả fullKey cho '{}' — dùng lại khoá tương đối", fallback);
            return fallback;
        }
        return fullKey;
    }

    private FileStorageService storage() {
        return storageManager.getDefault();
    }
}
