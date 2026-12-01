package com.fis.notification.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * @author Phuc Vu Minh
 * @since 28/10/2025
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class EmailAttachment {
    
    /**
     * Attachment file name (e.g., invoice.pdf).
     */
    private String filename;
    
    /**
     * MIME type (e.g., application/pdf).
     */
    private String contentType;
    
    /**
     * Binary content.
     */
    private byte[] data;
}
