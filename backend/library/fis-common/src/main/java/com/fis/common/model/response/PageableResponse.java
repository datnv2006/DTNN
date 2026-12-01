package com.fis.common.model.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * @author Phuc Vu Minh
 * @since 29/07/2025
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class PageableResponse<T> {
    
    /**
     * The list of data items on the current page.
     */
    private List<T> content;
    
    /**
     * The current page number (0-based index).
     */
    private int pageNumber;
    
    /**
     * The size of the page (number of items per page).
     */
    private int pageSize;
    
    /**
     * The total number of pages available.
     */
    private int totalPages;
    
    /**
     * The total number of records available.
     */
    private long totalElements;
    
    /**
     * The number of items on the current page.
     */
    private int numberOfElements;
}
