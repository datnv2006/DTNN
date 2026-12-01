package com.fis.category.service;

import com.fis.category.dto.WarehouseAttachmentDto;
import org.springframework.web.multipart.MultipartFile;

import java.util.Arrays;
import java.util.List;
import java.util.Objects;

public interface WarehouseAttachmentService {
    /** Tải nhiều tệp đính kèm lên và liên kết chúng với kho được chỉ định. */
    List<WarehouseAttachmentDto> upload(Long warehouseId, List<MultipartFile> files);

    /** Lấy danh sách tệp đính kèm hiện có của một kho. */
    List<WarehouseAttachmentDto> list(Long warehouseId);

    /** Lấy tên, loại nội dung và dữ liệu nhị phân của một tệp để tải xuống. */
    DownloadedAttachment download(Long attachmentId);

    /** Xóa liên kết và xử lý tệp đính kèm theo quy tắc của hệ thống. */
    void delete(Long attachmentId);

    /** Lấy Sơ đồ kho của Nhà kho; chưa có trả null. */
    WarehouseAttachmentDto getLayout(Long warehouseId);

    /** Thay Sơ đồ kho của Nhà kho bằng file mới (PNG, JPG, PDF, tối đa 20 MB). */
    WarehouseAttachmentDto replaceLayout(Long warehouseId, MultipartFile file);

    /** Gỡ Sơ đồ kho của Nhà kho. */
    void deleteLayout(Long warehouseId);

    /** Gói thông tin và nội dung tệp được trả về cho thao tác tải xuống. */
    record DownloadedAttachment(String fileName, String contentType, byte[] content) {
        @Override
        public boolean equals(Object other) {
            if (this == other) {
                return true;
            }
            if (!(other instanceof DownloadedAttachment(var otherFileName, var otherContentType, var otherContent))) {
                return false;
            }
            return Objects.equals(fileName, otherFileName)
                    && Objects.equals(contentType, otherContentType)
                    && Arrays.equals(content, otherContent);
        }

        @Override
        public int hashCode() {
            int result = Objects.hash(fileName, contentType);
            return 31 * result + Arrays.hashCode(content);
        }

        @Override
        public String toString() {
            return "DownloadedAttachment[fileName=" + fileName + ", contentType=" + contentType
                    + ", contentHash=" + Arrays.hashCode(content) + "]";
        }
    }
}
