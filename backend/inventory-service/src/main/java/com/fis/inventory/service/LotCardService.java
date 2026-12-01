package com.fis.inventory.service;

import com.fis.common.model.request.SearchRequest;
import com.fis.common.model.response.PageableResponse;
import com.fis.inventory.dto.LotCardDto;
import com.fis.inventory.model.request.LotCardFilterRequest;
import com.fis.inventory.model.request.LotCardPrintRequest;

import java.util.List;

/** Thẻ lô hàng (the-lo-hang.md) — tra cứu + in, chỉ đọc. */
public interface LotCardService {

    /** Danh sách thẻ theo Loại hàng × khoảng Ngày bắt đầu nhập × nút kho, phân trang đếm từ 1. */
    PageableResponse<LotCardDto> search(SearchRequest<LotCardFilterRequest> request);

    /** Dữ liệu in các thẻ đã chọn (kèm ảnh mã QR), theo thứ tự khoá gửi lên; thẻ ngoài phạm vi dữ liệu bị bỏ. */
    List<LotCardDto> print(LotCardPrintRequest request);
}
