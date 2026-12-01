package com.fis.inventory.model.request;

import lombok.Data;

import java.util.List;

/** In thẻ (Mẫu 08-KTBQ): các thẻ đã chọn, khoá {@code key} lấy từ danh sách tra cứu. */
@Data
public class LotCardPrintRequest {
    private Long goodsCategoryId;
    private List<String> keys;
}
