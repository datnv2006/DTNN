package com.fis.common.model;

import lombok.Data;

/**
 * @author Phuc Vu Minh
 * @since 29/07/2025
 */
@Data
public class Pagination {
    
    /**
     * The page number for pagination (0-based index).
     */
    private int page = 0;
    
    /**
     * The size of each page for pagination.
     */
    private int size = 10;
}
