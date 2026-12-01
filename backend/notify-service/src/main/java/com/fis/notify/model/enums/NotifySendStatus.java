package com.fis.notify.model.enums;

/**
 * Trạng thái một lượt gửi. Lưu vào Mongo dưới dạng CHUỖI (không phải ordinal) — thêm trạng thái
 * mới hoặc xoá trạng thái cũ không làm lệch dữ liệu đã ghi.
 *
 * <p><b>Nguyên tắc: không có trạng thái nào nghĩa là "chắc là xong".</b> Mọi nhánh không gửi
 * được đều có mã riêng kèm lý do, vì màn tra log là chỗ duy nhất người vận hành nhìn thấy engine
 * này làm gì. Bốn nhánh KHÔNG-GỬI dưới đây từng là chỗ dễ im lặng nhất.
 *
 * @since 2026-09-10
 */
public enum NotifySendStatus {

    /** Đã đưa cho bên gửi và bên gửi nhận. Với SMS/FCM: gateway trả OK — KHÔNG bảo đảm máy nhận. */
    SENT,

    /** Bên gửi trả lỗi, hoặc ném exception. {@code errorMessage} có lý do. */
    FAILED,
    /**
     * Lỗi tạm thời, ĐANG chờ gửi lại tự động ở {@code nextRetryAt} (từ 2026-10-14). Hết lượt thì thành
     * {@link #FAILED}. Xem {@code NotifyRetryPolicy}.
     */
    RETRYING,

    /**
     * Không tìm được template hiệu lực cho (đơn vị × module × kênh × sự kiện).
     * <p>KHÔNG phải lỗi hệ thống — thường là chưa cấu hình. Nhưng cũng KHÔNG được im lặng bỏ qua:
     * bên phát sự kiện tin là thông báo đã đi.
     */
    NO_TEMPLATE,

    /**
     * Template vỡ khi render (thiếu {@code </#if>}, thiếu biến, bị SAFER_RESOLVER chặn).
     * <p>Cố ý KHÔNG gửi: template vỡ mà vẫn gửi là gửi rác kèm {@code ${...}} chưa thay cho người
     * nhận thật. {@code errorMessage} giữ nguyên văn lỗi FreeMarker để người soạn sửa được.
     */
    RENDER_ERROR,

    /**
     * Có template, render xong, nhưng không có địa chỉ dùng được cho kênh này.
     * <p>Ví dụ: kênh EMAIL mà {@code recipientType=PHONE}. Engine KHÔNG tự tra danh bạ người dùng
     * (đó là việc của bên phát sự kiện — nó biết ngữ cảnh); nên nhánh này là "bên gửi truyền sai
     * loại định danh", cần đọc được ở màn tra log để sửa chỗ phát sự kiện.
     */
    NO_ADDRESS,

    /**
     * Kênh chưa dựng được đường gửi trên môi trường hiện tại.
     * <p>Trước 13/10 áp cho MOBILE khi môi trường chưa khai credential FCM. Nay credential theo từng app
     * ({@code NTF_CLIENT_APP}) nên MOBILE trả {@code NO_ADDRESS} (chưa khai app) hoặc {@code FAILED} (app
     * thiếu credential); giá trị giữ lại để đọc được các dòng log cũ.
     */
    UNSUPPORTED_CHANNEL
}
