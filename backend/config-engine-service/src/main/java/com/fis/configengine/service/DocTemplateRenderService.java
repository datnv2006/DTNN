package com.fis.configengine.service;

import com.fis.file.document.model.DocxFillData;
import com.fis.configengine.dto.DocHeaderDto;
import com.fis.configengine.dto.DocRenderResultDto;
import com.fis.configengine.dto.DocRenderedFileDto;
import com.fis.configengine.dto.DocTypeConfigDto;

/**
 * Dịch vụ Phase 2 — sinh chứng từ DOCX/PDF từ mẫu MinIO dựa vào cấu hình config-field.
 *
 * <p>Luồng: tải mẫu từ MinIO → xây {@code DocxFillData} từ {@code (DocHeader, DocAttr, DocSignature,
 * System)} theo {@code DocTypeConfigDto.templateFields} → gọi {@code DocumentGenerator}. Xem trước
 * dừng ở đây ({@link #generate}); gửi duyệt thì lưu tiếp MinIO + {@code DocumentLink} ({@link #renderAndStore}).</p>
 *
 * @author system
 * @since 2026-09-23
 */
public interface DocTemplateRenderService {

    /**
     * Sinh văn bản từ mẫu MinIO ({@code DOC_TYPE.templatePath} + {@code DOC_TEMPLATE_FIELD}) để
     * XEM TRƯỚC — không lưu MinIO, không ghi {@code DOCUMENT}/{@code DOCUMENT_FILE}/{@code DOCUMENT_LINK}.
     * Người dùng xem trước bao nhiêu lần cũng không phát sinh bản ghi trong quản lý văn bản.
     *
     * @param docHeaderId ID biên bản
     * @throws RuntimeException nếu không tìm thấy chứng từ, loại chứng từ chưa cấu hình mẫu, hoặc sinh thất bại
     */
    DocRenderedFileDto generate(Long docHeaderId);

    /**
     * Như {@link #generate} nhưng luôn trả PDF, dùng cho popup "Xem văn bản" ở màn chi tiết biên bản
     * (không phải trình duyệt nào cũng hiển thị được Word). Tải về / in vẫn theo {@link #generate}.
     *
     * @param docHeaderId ID biên bản
     */
    DocRenderedFileDto generateForView(Long docHeaderId);

    /**
     * Xem trước văn bản từ dữ liệu ĐANG NHẬP trên form — chứng từ chưa lưu hoặc đang sửa chưa lưu. Dựng văn bản như
     * lúc lưu nhưng KHÔNG ghi CSDL/MinIO và không cấp số chứng từ; luôn trả PDF.
     *
     * @param dto payload giống lúc lưu: {@code docTypeCode}, {@code attrs}, {@code gridAttrs}, {@code signatures}
     * @throws RuntimeException loại chứng từ chưa gắn mẫu, tệp mẫu không còn trên MinIO, hoặc sinh văn bản thất bại
     */
    DocRenderedFileDto previewFromPayload(DocHeaderDto dto);

    /**
     * Sinh văn bản rồi LƯU vào quản lý văn bản (MinIO + {@code DOCUMENT}/{@code DOCUMENT_FILE} +
     * {@code DOCUMENT_LINK} vai {@code GENERATED_DOCUMENT}). Chỉ gọi khi chốt bản đưa đi duyệt
     * (gửi duyệt ký trong hệ thống), không gọi cho xem trước.
     *
     * @param docHeaderId ID biên bản
     * @return {@code documentLinkId}/{@code documentId}/{@code fileId} vừa tạo — FE tải lại qua
     *         {@code GET /documents/files/{fileId}/download}
     */
    DocRenderResultDto renderAndStore(Long docHeaderId);

    /** Đổi nội dung popup của bản Chờ duyệt / Đã hủy; giữ các PDF và chữ ký cũ trong lịch sử. */
    DocRenderResultDto refreshPendingPreview(Long docHeaderId);


    /**y
     * Bỏ văn bản sinh ra của vòng trình trong hệ thống trước (bản trình + bản có chữ ký). Dùng khi
     * chứng từ bị Từ chối rồi trình lại bên ngoài hệ thống: vòng cũ không còn hiệu lực, không bỏ thì
     * "Xem văn bản" trả bản cũ dở dang chữ ký và tệp nằm lại MinIO mãi.
     *
     * @param docHeaderId ID biên bản
     */
    void discardGenerated(Long docHeaderId);

    /**
     * Khoá object đầy đủ (MinIO/Ceph) của văn bản đã gắn vào {@code docHeaderId} theo vai
     * {@code linkRole} gần nhất. {@code ApprovalEngine} cần fileKey để ký PDF chồng lên file, nên
     * sau {@link #renderAndStore} service gọi hàm này để biết khoá vừa sinh.
     *
     * @param docHeaderId ID biên bản
     * @param linkRole    vai liên kết ({@code GENERATED_DOCUMENT} / {@code GENERATED_SIGNED_DOCUMENT})
     * @return khoá object, hoặc {@code null} nếu chưa có
     */
    String currentFileKey(Long docHeaderId, String linkRole);

    /**
     * Xây đối tượng {@code DocxFillData} từ dữ liệu chứng từ và cấu hình template fields.
     *
     * @param docHeaderId ID biên bản
     * @param config      cấu hình loại chứng từ (đã load {@code templateFields})
     * @return dữ liệu điền mẫu
     */
    DocxFillData buildFillData(Long docHeaderId, DocTypeConfigDto config);
}
