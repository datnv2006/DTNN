package com.fis.inventory.controller;

import com.fis.common.model.request.SearchRequest;
import com.fis.core.http.ResponseBuilder;
import com.fis.inventory.model.request.LotCardFilterRequest;
import com.fis.inventory.model.request.LotCardPrintRequest;
import com.fis.inventory.service.LotCardService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Thẻ lô hàng (Lưu kho → Thẻ lô hàng, the-lo-hang.md) — chỉ đọc. Cần đăng nhập như mọi API của service
 * ({@code backend.security.require-authentication}); phạm vi theo phân quyền dữ liệu kho của người gọi.
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/lot-card")
@Tag(name = "LotCardController", description = "Thẻ lô hàng — tra cứu và in Mẫu 08-KTBQ")
public class LotCardController {

    private final LotCardService service;

    @PostMapping("/search")
    @Operation(summary = "Danh sách thẻ lô hàng theo Loại hàng, khoảng Ngày bắt đầu nhập, nút kho",
            description = "filter.goodsCategoryId bắt buộc; fromDate/toDate (yyyy-MM-dd) lọc Ngày bắt đầu nhập của thẻ; "
                    + "warehouseId = nút cây kho (lấy cả nút con). Trang đếm từ 1, tối đa 100 dòng/trang.")
    public ResponseEntity<Object> search(@RequestBody SearchRequest<LotCardFilterRequest> request) {
        return ResponseBuilder.ok(service.search(request));
    }

    @PostMapping("/print")
    @Operation(summary = "Dữ liệu in các thẻ đã chọn (Mẫu 08-KTBQ) kèm ảnh mã QR",
            description = "keys = khoá thẻ từ danh sách (tối đa 100). Thẻ ngoài phạm vi dữ liệu của người gọi bị bỏ.")
    public ResponseEntity<Object> print(@RequestBody LotCardPrintRequest request) {
        return ResponseBuilder.ok(service.print(request));
    }
}
