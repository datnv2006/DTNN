package com.fis.category.service;

import com.fis.category.model.response.GoodsWithAttrResponse;
import org.springframework.web.multipart.MultipartFile;

import java.util.Arrays;
import java.util.List;
import java.util.Objects;

public interface GoodsAttachmentService {
    /** Tải file lên, lưu vào Storage & tạo liên kết DOCUMENT_LINK với Goods */
    List<GoodsWithAttrResponse.GoodsAttachmentRes> uploadAttachments(Long goodsId, String content, List<MultipartFile> files);

    /** Lấy danh sách file đính kèm của 1 Hàng hóa */
    List<GoodsWithAttrResponse.GoodsAttachmentRes> getAttachments(Long goodsId);

    /** Tải file đầu tiên thuộc document đính kèm của Goods. */
    DownloadedAttachment download(Long documentId);

    /** Xóa liên kết file đính kèm */
    void deleteAttachment(Long attachmentId);

    record DownloadedAttachment(String fileName, String contentType, byte[] content) {
        @Override
        public boolean equals(Object other) {
            return this == other || other instanceof DownloadedAttachment(
                    String otherFileName, String otherContentType, byte[] otherContent)
                    && Objects.equals(fileName, otherFileName)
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
            return "DownloadedAttachment[fileName=" + fileName
                    + ", contentType=" + contentType
                    + ", contentLength=" + (content == null ? 0 : content.length)
                    + ", contentHash=" + Arrays.hashCode(content) + "]";
        }
    }
}
