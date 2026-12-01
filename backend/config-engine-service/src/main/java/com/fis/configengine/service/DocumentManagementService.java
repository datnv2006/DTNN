package com.fis.configengine.service;

import com.fis.common.model.request.SearchRequest;
import com.fis.common.model.response.PageableResponse;
import com.fis.configengine.dto.DocumentManagementDto;
import com.fis.configengine.model.request.DocumentManagementFilterRequest;

import java.util.List;

/**
 * Danh sách Quản lý văn bản: gộp quyết định/công văn nhập ({@code QDNH}) và quyết định xuất ({@code QDXH}) vào một lưới.
 *
 * <p>Chỉ ĐỌC. Lập / sửa / xem / xóa / gửi duyệt đi qua API chứng từ động ({@code /business-minutes}) — màn thêm mới nhúng
 * form động nên mọi luật nhập liệu và duyệt nằm ở cấu hình chứng từ, không lặp lại ở đây.</p>
 */
public interface DocumentManagementService {

    /** Danh sách theo bộ lọc, mới nhất trước. */
    PageableResponse<DocumentManagementDto> search(SearchRequest<DocumentManagementFilterRequest> request);

    /** Đơn vị ban hành đã dùng — gợi ý cho bộ lọc. */
    List<String> listDonViBanHanh();
}
