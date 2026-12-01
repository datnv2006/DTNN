package com.fis.file.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * @author Phuc Vu Minh
 * @since 10/09/2025
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ObjectIdentifier {
    
    private String key;
    private String versionId;
}
