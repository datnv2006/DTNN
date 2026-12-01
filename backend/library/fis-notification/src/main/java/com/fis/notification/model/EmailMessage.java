package com.fis.notification.model;

import jakarta.validation.constraints.NotBlank;
import lombok.*;

import java.util.Collections;
import java.util.List;

/**
 * Represents an email to be sent. Supports plain text or HTML and attachments.
 *
 * @author Phuc Vu Minh
 * @since 28/10/2025
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class EmailMessage {
    
    /**
     * Primary recipients.
     */
    @Builder.Default
    private List<@NotBlank String> to = Collections.emptyList();
    
    /**
     * Carbon copy recipients.
     */
    @Builder.Default
    private List<@NotBlank String> cc = Collections.emptyList();
    
    /**
     * Blind carbon copy recipients.
     */
    @Builder.Default
    private List<@NotBlank String> bcc = Collections.emptyList();
    
    /**
     * Subject line.
     */
    @NotBlank
    private String subject;
    
    /**
     * Body content. Interpreted as HTML when html=true.
     */
    @NotBlank
    private String body;
    
    /**
     * If true, body is treated as HTML; otherwise as plain text.
     */
    @Builder.Default
    private boolean html = true;
    
    /**
     * Optional attachments.
     */
    @Singular
    private List<EmailAttachment> attachments;
}
