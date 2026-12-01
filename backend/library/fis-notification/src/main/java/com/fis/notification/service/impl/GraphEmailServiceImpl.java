package com.fis.notification.service.impl;

import com.fis.core.helper.RestClientHelper;
import com.fis.notification.config.properties.GraphMailProperties;
import com.fis.notification.exception.EmailException;
import com.fis.notification.model.EmailAttachment;
import com.fis.notification.model.EmailMessage;
import com.fis.notification.service.EmailService;
import com.fis.notification.service.GraphTokenService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.NonNull;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;
import org.springframework.util.StringUtils;

import java.util.*;

/**
 * @author Phuc Vu Minh
 * @since 16/12/2025
 */
@Slf4j
@Service
@RequiredArgsConstructor
@ConditionalOnProperty({"mail-graph.tenant-id"})
public class GraphEmailServiceImpl implements EmailService {
    
    private final RestClientHelper rest;
    private final GraphTokenService tokenService;
    private final GraphMailProperties props;
    
    @Override
    public void send(EmailMessage message) {
        validate(message);
        
        String token = tokenService.getAccessToken();
        HttpHeaders headers = buildHeaders(token);
        Map<String, Object> payload = buildSendMailPayload(message);
        
        String url = props.getGraphBaseUrl() + "/users/{sender}/sendMail";
        
        try {
            ResponseEntity<Void> res = rest.postEntity(
                    url,
                    headers,
                    Map.of("sender", props.getSender()),
                    null,
                    payload,
                    Void.class
            );
            
            log.info("[mail-graph] sent subject='{}' to={}, status={}",
                    message.getSubject(), message.getTo(), res.getStatusCode());
        } catch (RuntimeException ex) {
            log.error("[mail-graph] send failed, subject='{}'", message.getSubject(), ex);
            throw new EmailException("Failed to send email via Microsoft Graph", ex);
        }
    }
    
    @Override
    public void sendAsync(EmailMessage message) {
        try {
            send(message);
        } catch (RuntimeException ex) {
            log.error("[mail-graph] async send failed, subject='{}'", message.getSubject(), ex);
        }
    }
    
    @Override
    public void validate(@NonNull EmailMessage msg) {
        EmailService.super.validate(msg);
        if (!StringUtils.hasText(props.getSender())) {
            throw new EmailException("mail-graph.sender must not be blank", null);
        }
    }
    
    // region Internals
    
    private HttpHeaders buildHeaders(String token) {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(token);
        headers.setContentType(MediaType.APPLICATION_JSON);
        return headers;
    }
    
    private Map<String, Object> buildSendMailPayload(EmailMessage msg) {
        Map<String, Object> message = new LinkedHashMap<>();
        message.put("subject", msg.getSubject());
        message.put("body", buildBody(msg));
        putRecipients(message, "toRecipients", msg.getTo());
        putRecipients(message, "ccRecipients", msg.getCc());
        putRecipients(message, "bccRecipients", msg.getBcc());
        putReplyTo(message);
        
        if (!CollectionUtils.isEmpty(msg.getAttachments())) {
            message.put("attachments", toGraphAttachments(msg.getAttachments()));
        }
        
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("message", message);
        payload.put("saveToSentItems", props.isSaveToSentItems());
        return payload;
    }
    
    private Map<String, Object> buildBody(EmailMessage msg) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("contentType", msg.isHtml() ? "HTML" : "Text");
        body.put("content", msg.getBody());
        return body;
    }
    
    private void putRecipients(Map<String, Object> message, String key, List<String> emails) {
        if (CollectionUtils.isEmpty(emails)) {
            return;
        }
        List<Map<String, Object>> recipients = new ArrayList<>();
        for (String email : emails) {
            if (!StringUtils.hasText(email)) {
                continue;
            }
            recipients.add(Map.of("emailAddress", Map.of("address", email)));
        }
        if (!recipients.isEmpty()) {
            message.put(key, recipients);
        }
    }
    
    private void putReplyTo(Map<String, Object> message) {
        if (!StringUtils.hasText(props.getReplyTo())) {
            return;
        }
        List<Map<String, Object>> replyTo = List.of(
                Map.of("emailAddress", Map.of("address", props.getReplyTo()))
        );
        message.put("replyTo", replyTo);
    }
    
    private List<Map<String, Object>> toGraphAttachments(List<EmailAttachment> attachments) {
        List<Map<String, Object>> result = new ArrayList<>();
        for (EmailAttachment att : attachments) {
            if (att == null) {
                continue;
            }
            String filename = StringUtils.hasText(att.getFilename()) ? att.getFilename() : "attachment";
            String contentBytes = Base64.getEncoder().encodeToString(att.getData());
            
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("@odata.type", "#microsoft.graph.fileAttachment");
            item.put("name", filename);
            
            if (StringUtils.hasText(att.getContentType())) {
                item.put("contentType", att.getContentType());
            }
            
            item.put("contentBytes", contentBytes);
            result.add(item);
        }
        return result;
    }
    
    // endregion
}
