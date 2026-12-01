package com.fis.approval.sim;

import com.fis.file.model.StoredObject;
import com.fis.file.service.FileStorageManager;
import com.fis.file.service.FileStorageService;
import java.util.Locale;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/**
 * Đọc file hiện hành và ghi bản đã ký bằng kho file của CHÍNH service ({@code fis-file}, storage mặc định).
 * Bản đã ký luôn là object MỚI (UUID), không ghi đè file cũ — ghi đè là mất khả năng chứng minh ai ký lên nội dung nào.
 *
 * <p>{@code put} nhận khoá tương đối và tự ghép {@code base-path}; đọc/xoá thì nhận khoá ĐẦY ĐỦ ⇒ phải lưu xuống DB
 * {@link StoredObject#getFullKey()} (xem {@code ReportFileStorage} của report-service).</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SimSignFiles {

    private final FileStorageManager storageManager;

    public byte[] read(String fullKey) {
        try {
            byte[] content = storage().get(null, fullKey);
            if (content == null || content.length == 0) {
                throw new SimSignException(HttpStatus.CONFLICT, "SIM_NO_FILE", "approval.sim.noFile");
            }
            return content;
        } catch (SimSignException e) {
            throw e;
        } catch (RuntimeException e) {
            log.error("Không đọc được file ký {}: {}", fullKey, e.getMessage());
            throw new SimSignException(HttpStatus.CONFLICT, "SIM_NO_FILE", "approval.sim.noFile");
        }
    }

    /** @return khoá ĐẦY ĐỦ của object vừa ghi */
    public String writeNew(String ownerTable, Long ownerId, byte[] pdf) {
        String relative = "sim-signed/" + ownerTable.toLowerCase(Locale.ROOT) + "/" + ownerId + "/"
                + UUID.randomUUID() + ".pdf";
        StoredObject stored = storage().put(null, relative, pdf, "application/pdf");
        String full = stored == null ? null : stored.getFullKey();
        return full == null || full.isBlank() ? relative : full;
    }

    /** Dọn object mồ côi khi bước hoàn thành lỗi; lỗi dọn chỉ ghi log. */
    public void deleteQuietly(String fullKey) {
        try {
            storage().delete(null, fullKey);
        } catch (RuntimeException e) {
            log.warn("Không dọn được file ký mồ côi {}: {}", fullKey, e.getMessage());
        }
    }

    private FileStorageService storage() {
        return storageManager.getDefault();
    }
}
