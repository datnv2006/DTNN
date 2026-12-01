package com.fis.notification.service;

import com.fis.notification.exception.EmailException;
import com.fis.notification.model.EmailMessage;
import org.springframework.lang.NonNull;
import org.springframework.util.CollectionUtils;
import org.springframework.util.StringUtils;

/**
 * Sends emails synchronously or asynchronously.
 *
 * @author Phuc Vu Minh
 * @since 28/10/2025
 */
public interface EmailService {
    
    /**
     * Send email synchronously. Throws runtime exception if sending fails.
     *
     * @param message email payload
     */
    void send(EmailMessage message);
    
    /**
     * Trigger async email sending. Fire-and-forget; failures are logged.
     *
     * @param message email payload
     */
    void sendAsync(EmailMessage message);
    
    default void validate(@NonNull EmailMessage msg) {
        boolean hasAnyRecipient = !CollectionUtils.isEmpty(msg.getTo())
                || !CollectionUtils.isEmpty(msg.getCc())
                || !CollectionUtils.isEmpty(msg.getBcc());
        
        if (!hasAnyRecipient) {
            throw new EmailException("No recipients provided", null);
        }
        if (!StringUtils.hasText(msg.getSubject())) {
            throw new EmailException("Subject must not be blank", null);
        }
        if (!StringUtils.hasText(msg.getBody())) {
            throw new EmailException("Body must not be blank", null);
        }
    }
}
