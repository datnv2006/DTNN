package com.business.common.dto;

import lombok.Builder;
import lombok.Singular;
import lombok.Value;

import java.util.Map;

/**
 * Yêu cầu cấp số chứng từ cho {@link com.business.common.service.DocNumberingService}.
 *
 * <p>Ngữ cảnh người lập (Chi cục, Phòng, đơn vị đếm) đọc từ view {@code V_DOC_NO_USER_CONTEXT} theo
 * {@link #username}. Nơi gọi được GHI ĐÈ từng thành phần qua {@link #tokens} — vd Sổ bảo quản lấy Chi cục
 * theo vị trí kho của sổ, biên bản truyền {@code DiemKho}/{@code Ngan}/{@code Lo} theo chứng từ.</p>
 */
@Value
@Builder
public class DocNumberingRequest {

    /** Mã loại chứng từ ({@code DOC_TYPE.DOC_TYPE_CODE}). Bắt buộc. */
    String docTypeCode;

    /** Tên đăng nhập người lập — tra view ngữ cảnh. Rỗng thì chỉ dùng {@link #tokens} và giá trị tạm. */
    String username;

    /** Đơn vị trục đếm ({@code DOC_NO_COUNTER.WAREHOUSE_ID}); null = lấy theo view. */
    Long counterUnitId;

    /** Giá trị thành phần do nơi gọi cung cấp, ưu tiên hơn view (khóa: ChiCuc, Phong, DiemKho, Ngan, Lo…). */
    @Singular
    Map<String, String> tokens;
}
