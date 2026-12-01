package com.fis.approval.sim;

/**
 * Phần RIÊNG của từng luồng (chứng từ động / báo cáo / sổ bảo quản) mà {@link SimSignService} cần — service nào cũng cài
 * một bản, còn bước mạng + kiểm bản ký nằm chung ở {@link SimSignService}.
 *
 * <p>Ranh giới giao dịch: mỗi hàm dưới đây TỰ mở transaction của nó (bean của luồng phải có {@code @Transactional});
 * {@link SimSignService} không giữ transaction nào nên các lời gọi mạng nằm ngoài transaction DB (ĐT §8.2).</p>
 */
public interface SimSignFlow {

    /** {@code DOC_SIGNATURE.OWNER_TABLE} của luồng — dùng đối chiếu mã giao dịch đã lưu cho văn bản nào. */
    String ownerTable();

    /**
     * Kiểm người gọi được ký bước hiện tại của văn bản {@code id} (sai ⇒ {@link SimSignException} 403) và văn bản ở
     * trạng thái ký được (sai ⇒ 409). Văn bản không có / ngoài phạm vi dữ liệu ⇒ 404.
     */
    SimSignContext prepare(Long id);

    /** Trạng thái hiện tại của văn bản cho lần lưu lặp (idempotent). Người gọi phải xem được văn bản, không thì 404. */
    SimSignSaved current(Long id, String maGiaoDich);

    /**
     * Trong transaction + KHOÁ dòng: ghi {@code signedFileKey} thành file hiện hành, hoàn thành bước qua
     * {@code ApprovalEngine.approveWithSignedFile}, lưu trạng thái. Hai request cùng {@code extRef} đến đồng thời ⇒ sau
     * khi khoá, request sau thấy {@code EXT_REF} đã có và trả bản đã lưu (file của request đó không được dùng).
     *
     * <p>{@code expectedSourceRef} = {@code sourceRef} của giao dịch: dưới khoá phải dựng lại bước đang mở của người gọi
     * + file hiện hành và đòi khớp, không thì 409 {@code SIM_DOCUMENT_CHANGED} (engine làm việc này).</p>
     */
    SimSignSaved complete(Long id, String expectedSourceRef, String signedFileKey, String extRef, String certSerial);
}
