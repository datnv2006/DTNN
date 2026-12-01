package com.fis.common.model.request;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fis.common.model.Pagination;
import com.fis.common.model.SortField;
import lombok.Data;

import java.util.List;

/**
 * @author Phuc Vu Minh
 * @since 29/07/2025
 */
@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class SearchRequest<T> {
    
    /**
     * The data to search for (generic type).
     */
    private T filter;
    
    /**
     * Pagination information.
     */
    private Pagination pagination;
    
    /**
     * The list of fields to sort by, along with their sort direction.
     */
    private List<SortField> sorts;
}
