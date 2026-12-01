package com.fis.approval.sign;

/**
 * Chỗ cắm ký số. Mỗi {@link SignMode} một cài đặt; {@link DocumentSignerRegistry} chọn — {@code ApprovalEngine}
 * <b>không</b> tự rẽ nhánh theo kiểu ký. Service tự cài (cần đọc file từ kho của nó).
 *
 * <p>Có dòng {@code ITG_ENDPOINT} ký số đang hoạt động thì kiểu PDF gọi API ký ({@link SignApiClient}), không qua
 * cài đặt của service — service không có cài đặt PDF nào vẫn ký được.</p>
 */
public interface DocumentSigner {

    SignMode mode();

    /**
     * Ký một lượt.
     *
     * @return khoá object của bản đã ký — {@code PDF} trả khoá MỚI, {@code HASH} trả lại khoá cũ
     */
    SignResult sign(SignRequest request);
}
