package com.fis.common.util;

import com.fis.common.model.Pagination;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import java.util.Collection;

/**
 * @author Phuc Vu Minh
 * @since 29/07/2025
 */
@Slf4j
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class PaginationUtils {
    
    // region Basic Helpers
    
    /**
     * Returns the page number from {@link Pagination}, or 0 if null.
     *
     * @param pagination the {@link Pagination} object, may be null.
     * @return the page number, or 0 if {@code pagination} is null.
     */
    public static int getPageNumber(Pagination pagination) {
        return pagination != null ? pagination.getPage() : 0;
    }
    
    /**
     * Returns the page size from {@link Pagination}, data size, or 0 if both are null.
     *
     * @param data       the data collection, may be null.
     * @param pagination the {@link Pagination} object, may be null.
     * @return the page size, data size, or 0.
     */
    public static int getPageSize(Collection<?> data, Pagination pagination) {
        if (pagination != null) {
            return pagination.getSize();
        }
        if (data != null) {
            return data.size();
        }
        return 0;
    }
    
    /**
     * Calculates the total number of pages based on the total elements and page size.
     *
     * @param totalElements the total number of elements.
     * @param pageSize      the number of elements per page; must be greater than 0.
     * @return the total number of pages, or 0 if {@code pageSize} is 0.
     */
    public static int getTotalPages(long totalElements, int pageSize) {
        return pageSize == 0 ? 0 : (int) Math.ceil((double) totalElements / (double) pageSize);
    }
    
    /**
     * Returns the number of elements in the given collection, or 0 if the collection is null.
     *
     * @param data the collection to evaluate, may be null.
     * @return the size of the collection, or 0 if {@code data} is null.
     */
    public static int getNumberOfElements(Collection<?> data) {
        return data != null ? data.size() : 0;
    }
    
    // endregion
}
