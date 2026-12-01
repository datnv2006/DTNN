package com.fis.category.service;

import com.fis.category.dto.EndpointConfigDto;
import com.fis.category.model.request.EndpointConfigFilterRequest;
import com.fis.category.model.response.EndpointSummaryRes;
import com.fis.category.model.response.EndpointUsageRes;
import com.fis.common.model.request.SearchRequest;
import com.fis.common.model.response.PageableResponse;

import java.util.List;

/**
 * Quản trị danh mục Điểm kết nối (ITG_ENDPOINT).
 *
 * <p>Khác với {@code com.fis.integration.service.EndpointConfigService} của thư viện — cái đó phục
 * vụ lúc GỌI (đọc cấu hình, cache, gọi thử) và vẫn giữ nguyên cho import-service dùng. Đây là màn
 * danh mục: tìm kiếm, lọc, phân trang, và các luật kiểm tra của người khai.
 *
 * @author system
 * @since 2026-09-23
 */
public interface EndpointConfigCatalogService {

    EndpointConfigDto getById(Long id);

    PageableResponse<EndpointConfigDto> search(SearchRequest<EndpointConfigFilterRequest> request);

    EndpointConfigDto create(EndpointConfigDto dto);

    EndpointConfigDto update(EndpointConfigDto dto);

    /**
     * Xóa mềm (ACTIVE = 0) — không xóa cứng vì chỗ khác đang trỏ vào bằng CODE. Điểm còn được trỏ
     * tới thì chặn.
     *
     * @return mã điểm vừa xóa, để thông báo "Đã xoá {mã}"
     */
    String deactivate(Long id);

    /** Nguồn dropdown: các điểm đang hoạt động, lọc theo loại nếu truyền. */
    List<EndpointConfigDto> getActive(String endpointType);

    /** Chi tiết "Dùng ở": những chỗ đang trỏ vào điểm này bằng mã. */
    List<EndpointUsageRes> getUsedBy(Long id);

    /** Dòng tổng cuối bảng: đếm cả danh mục, chia nội bộ / bên thứ 3. */
    EndpointSummaryRes getSummary();
}
