package com.fis.common.model;

import com.fis.common.enums.SortDirection;
import lombok.Data;

/**
 * @author Phuc Vu Minh
 * @since 29/07/2025
 */
@Data
public class SortField {
    
    /**
     * The name of the field to sort by.
     */
    private String field;
    
    /**
     * The direction of the sort (ASC or DESC).
     */
    private SortDirection direction = SortDirection.ASC;
}
