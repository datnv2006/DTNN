package com.fis.report.utils;

import com.fis.common.model.Pagination;
import com.fis.common.model.request.SearchRequest;
import com.fis.data.util.JpaOrderUtils;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.util.CollectionUtils;

/**
 * Dựng {@link Pageable} từ {@link SearchRequest} theo quy ước phân trang của FE DTNN.
 *
 * <p><b>Vì sao không dùng thẳng {@code com.fis.data.util.PageableUtils}:</b> lớp đó coi
 * {@code pagination.page} là <b>0-based</b>, còn FE của hệ này gửi <b>1-based</b>
 * (CLAUDE.md §13 — "BẪY"). 4 service nghiệp vụ hiện trừ 1 tại chỗ trong từng phương thức
 * search; report-service có 8 API search nên gom về một chỗ để không sót.</p>
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class SearchPageUtils {

    private static final int DEFAULT_SIZE = 10;

    /** Trần số phần tử mỗi trang — chặn client ép DB trả khối lượng lớn. */
    private static final int MAX_SIZE = 1000;

    /**
     * @param request     request tìm kiếm (có thể null)
     * @param defaultSort sort dùng khi client không gửi {@code sorts}
     */
    public static Pageable toPageable(SearchRequest<?> request, Sort defaultSort) {
        Pagination pagination = request != null ? request.getPagination() : null;

        int page = 0;
        int size = DEFAULT_SIZE;
        if (pagination != null) {
            // FE gửi trang bắt đầu từ 1; Spring Data đếm từ 0.
            page = Math.max(0, pagination.getPage() - 1);
            size = pagination.getSize() > 0 ? Math.min(pagination.getSize(), MAX_SIZE) : DEFAULT_SIZE;
        }

        Sort sort = defaultSort != null ? defaultSort : Sort.unsorted();
        if (request != null && !CollectionUtils.isEmpty(request.getSorts())) {
            sort = JpaOrderUtils.buildSort(request.getSorts());
        }

        return sort.isUnsorted() ? PageRequest.of(page, size) : PageRequest.of(page, size, sort);
    }
}
