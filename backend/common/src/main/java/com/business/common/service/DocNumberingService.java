package com.business.common.service;

import com.business.common.dto.DocNumberingRequest;

/**
 * Cấp số chứng từ DÙNG CHUNG mọi service (anh Hà 05/10): nguyên tắc ở {@code DOC_TYPE.NUMBERING_RULE},
 * số thứ tự ở {@code DOC_NO_COUNTER} (mỗi loại chứng từ × đơn vị một dãy), giá trị Chi cục/Phòng theo
 * người lập ở view {@code V_DOC_NO_USER_CONTEXT}.
 */
public interface DocNumberingService {

    /**
     * Cấp số mới — mỗi lời gọi tăng bộ đếm 1 đơn vị.
     *
     * @return số đã sinh; {@code null} nếu không có loại chứng từ {@code docTypeCode} (nơi gọi tự chọn số dự phòng)
     */
    String next(DocNumberingRequest request);
}
