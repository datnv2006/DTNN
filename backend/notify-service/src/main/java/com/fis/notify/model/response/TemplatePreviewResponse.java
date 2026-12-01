package com.fis.notify.model.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TemplatePreviewResponse {

    private String title;
    private String body;

    /** HTML / TEXT — FE quyết định render bằng innerHTML hay text thuần. */
    private String contentType;
    /** Đường dẫn đã render (kể cả khi sai luật — để người soạn thấy mình gõ ra gì). */
    private String renderedLink;
    /** Lý do đường dẫn bị bỏ; null = hợp lệ hoặc không có. Lỗi link KHÔNG làm hỏng xem trước tiêu đề/nội dung. */
    private String linkError;

    /**
     * Lỗi cú pháp FreeMarker, nếu có. KHÔNG ném exception: người dùng đang gõ dở thì template sai
     * cú pháp là chuyện thường — trả lỗi vào đây để màn hình hiện nhẹ nhàng, không đỏ toàn trang.
     */
    private String error;
}
