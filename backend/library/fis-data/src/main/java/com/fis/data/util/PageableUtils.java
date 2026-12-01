package com.fis.data.util;

import com.fis.common.model.Pagination;
import com.fis.common.model.SortField;
import com.fis.common.model.request.SearchRequest;
import com.fis.common.model.response.PageableResponse;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.lang.NonNull;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/**
 * Utilities to build {@link Pageable} from pagination and sort inputs.
 *
 * <p>Behavior:</p>
 * <ul>
 *   <li>If {@code pagination == null} and sort is empty → {@link Pageable#unpaged()}.</li>
 *   <li>If {@code pagination == null} and sort is present → unpaged {@link Pageable} that still carries the sort.</li>
 *   <li>If pagination is present → create {@link PageRequest} with/without sort accordingly.</li>
 * </ul>
 *
 * <p>This avoids fake "page=0,size=MAX_INT" when no pagination is requested, while still applying sorting.</p>
 *
 * <p>Example:</p>
 * <pre>{@code
 * Pageable p1 = PageableUtils.build(request); // From SearchRequest (pagination + sorts)
 * Pageable p2 = PageableUtils.build(pagination, sorts, alias, allowed); // From raw pieces
 * Pageable p3 = PageableUtils.mergeSort(existingPageable, extraSort); // Append extra sort
 * }</pre>
 *
 * @author Phuc Vu Minh
 * @since 17/09/2025
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class PageableUtils {
    
    // region Public Builders (SearchRequest + Alias/Whitelist)
    
    /**
     * Build Pageable from {@link SearchRequest}, honoring alias/whitelist via {@link JpaOrderUtils}.
     *
     * @param req           request containing pagination & sorts (nullable)
     * @param fieldAlias    external→entity mapping (nullable)
     * @param allowedFields whitelist of allowed fields (nullable)
     * @return pageable as per rules
     */
    public static Pageable build(SearchRequest<?> req,
                                 Map<String, String> fieldAlias,
                                 Set<String> allowedFields) {
        if (req == null) {
            return Pageable.unpaged();
        }
        Sort sort = JpaOrderUtils.buildSort(req, fieldAlias, allowedFields);
        return build(req.getPagination(), sort);
    }
    
    /**
     * Build Pageable from {@link SearchRequest} without alias/whitelist.
     */
    public static Pageable build(SearchRequest<?> req) {
        if (req == null) {
            return Pageable.unpaged();
        }
        Sort sort = JpaOrderUtils.buildSort(req);
        return build(req.getPagination(), sort);
    }
    
    // endregion
    
    // region Public Builders (Pagination + SortField List)
    
    /**
     * Build Pageable from pagination and SortField list with alias/whitelist.
     */
    public static Pageable build(Pagination pagination,
                                 List<SortField> sorts,
                                 Map<String, String> fieldAlias,
                                 Set<String> allowedFields) {
        Sort sort = JpaOrderUtils.buildSort(sorts, fieldAlias, allowedFields);
        return build(pagination, sort);
    }
    
    /**
     * Build Pageable from pagination and SortField list without alias/whitelist.
     */
    public static Pageable build(Pagination pagination, List<SortField> sorts) {
        Sort sort = JpaOrderUtils.buildSort(sorts);
        return build(pagination, sort);
    }
    
    // endregion
    
    // region Core Builder (Pagination + Sort)
    
    /**
     * Core builder that combines pagination and sort according to the rules.
     *
     * @param pagination pagination info (nullable)
     * @param sort       sort (nullable → treated as {@link Sort#unsorted()})
     */
    public static Pageable build(Pagination pagination, Sort sort) {
        Sort effective = (sort == null) ? Sort.unsorted() : sort;
        
        // No pagination requested
        if (pagination == null) {
            if (effective.isUnsorted()) {
                return Pageable.unpaged();
            }
            return new UnpagedSorted(effective);
        }
        
        // Sanitize pagination
        int page = Math.max(0, pagination.getPage());
        int size = pagination.getSize();
        
        // Invalid size -> treat as unpaged (but keep sort if present)
        if (size <= 0) {
            if (effective.isUnsorted()) {
                return Pageable.unpaged();
            }
            return new UnpagedSorted(effective);
        }
        
        // Proper PageRequest with or without sort
        if (effective.isUnsorted()) {
            return PageRequest.of(page, size);
        }
        return PageRequest.of(page, size, effective);
    }
    
    // endregion
    
    // region Utilities
    
    /**
     * Merge an extra {@link Sort} into an existing {@link Pageable}.
     * <p>If base is unpaged → returns an unpaged pageable that carries the merged sort.</p>
     */
    public static Pageable mergeSort(Pageable base, Sort extra) {
        Sort extraSafe = (extra == null) ? Sort.unsorted() : extra;
        
        if (base == null || base.isUnpaged()) {
            return build(null, extraSafe);
        }
        
        Sort merged = base.getSort().and(extraSafe);
        if (merged.isUnsorted()) {
            return PageRequest.of(base.getPageNumber(), base.getPageSize());
        }
        return PageRequest.of(base.getPageNumber(), base.getPageSize(), merged);
    }
    
    // endregion
    
    // region PageableResponse Converters
    
    /**
     * Convert a Page of entities into a PageableResponse of DTOs using a mapper.
     *
     * @param page       the Page result
     * @param mapperFunc function to map entity -> DTO
     * @param <E>        entity type
     * @param <D>        dto type
     * @return a PageableResponse with mapped content
     */
    public static <E, D> PageableResponse<D> toPageableResponseWithItemMapper(Page<E> page, Function<E, D> mapperFunc) {
        List<D> content = page.getContent().stream()
                .map(mapperFunc)
                .toList();
        return buildResponse(page, content);
    }
    
    /**
     * Convert a Page of entities into a PageableResponse using a mapper that accepts a List.
     *
     * @param page         the Page result
     * @param listMapperFn function to map entity list -> dto list
     * @param <E>          entity type
     * @param <D>          dto type
     * @return a PageableResponse with mapped content
     */
    public static <E, D> PageableResponse<D> toPageableResponseWithListMapper(
            Page<E> page, Function<List<E>, List<D>> listMapperFn) {
        List<D> content = listMapperFn.apply(page.getContent());
        return buildResponse(page, content);
    }
    
    /**
     * Convert a Page into a PageableResponse without mapping (entity == DTO).
     *
     * @param page the Page result
     * @param <T>  type of both entity and dto
     * @return a PageableResponse with the same content type
     */
    public static <T> PageableResponse<T> toPageableResponse(Page<T> page) {
        return buildResponse(page, page.getContent());
    }
    
    /**
     * Convert a List into a PageableResponse without mapping.
     *
     * @param data list of items (may be null)
     * @param <T>  element type
     * @return PageableResponse containing all items
     */
    public static <T> PageableResponse<T> toPageableResponse(List<T> data) {
        List<T> safeData = data == null ? List.of() : data;
        int size = safeData.size();
        
        return PageableResponse.<T>builder()
                .content(safeData)
                .totalElements(size)
                .totalPages(size == 0 ? 0 : 1)
                .pageNumber(0)
                .pageSize(size)
                .numberOfElements(safeData.size())
                .build();
    }
    
    /**
     * Convert a List into a PageableResponse using an item-mapper.
     *
     * @param data   source list
     * @param mapper function to map each element
     * @param <E>    entity type
     * @param <D>    dto type
     * @return PageableResponse containing mapped items
     */
    public static <E, D> PageableResponse<D> toPageableResponseWithItemMapper(List<E> data, Function<E, D> mapper) {
        List<E> safeData = data == null ? List.of() : data;
        List<D> mapped = safeData.stream()
                .map(mapper)
                .toList();
        return toPageableResponse(mapped);
    }
    
    /**
     * Convert a List into a PageableResponse using a list-mapper.
     * (ví dụ: mapper.toDtos(List<E>))
     *
     * @param data       source list
     * @param listMapper function mapping list -> list
     * @param <E>        entity type
     * @param <D>        dto type
     * @return PageableResponse containing mapped items
     */
    public static <E, D> PageableResponse<D> toPageableResponseWithListMapper(
            List<E> data, Function<List<E>, List<D>> listMapper) {
        List<E> safeData = data == null ? List.of() : data;
        List<D> mapped = listMapper.apply(safeData);
        return toPageableResponse(mapped);
    }
    
    // endregion
    
    // region Internals
    
    private static <D> PageableResponse<D> buildResponse(Page<?> page, List<D> content) {
        return PageableResponse.<D>builder()
                .content(content)
                .totalElements(page.getTotalElements())
                .totalPages(page.getTotalPages())
                .pageNumber(page.getNumber())
                .pageSize(page.getSize())
                .numberOfElements(page.getNumberOfElements())
                .build();
    }
    
    /**
     * Unpaged Pageable that still carries a {@link Sort}.
     * <p>Frameworks will not apply limit/offset (isPaged=false) but can still apply sorting.</p>
     */
    private record UnpagedSorted(Sort sort) implements Pageable {
        
        private UnpagedSorted(Sort sort) {
            this.sort = (sort == null) ? Sort.unsorted() : sort;
        }
        
        @Override
        public int getPageNumber() {
            // Not used when unpaged.
            return 0;
        }
        
        @Override
        public int getPageSize() {
            // Not used when unpaged.
            return Integer.MAX_VALUE;
        }
        
        @Override
        public long getOffset() {
            return 0;
        }
        
        @NonNull
        @Override
        public Sort getSort() {
            return this.sort;
        }
        
        @NonNull
        @Override
        public Pageable next() {
            return this;
        }
        
        @NonNull
        @Override
        public Pageable previousOrFirst() {
            return this;
        }
        
        @NonNull
        @Override
        public Pageable first() {
            return this;
        }
        
        @NonNull
        @Override
        public Pageable withPage(int pageNumber) {
            // Remains unpaged; page number is ignored.
            return this;
        }
        
        @Override
        public boolean hasPrevious() {
            return false;
        }
    }
    
    // endregion
}
