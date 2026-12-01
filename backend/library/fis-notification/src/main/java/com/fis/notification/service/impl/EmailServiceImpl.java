package com.fis.notification.service.impl;

import com.fis.notification.config.properties.EmailProperties;
import com.fis.notification.exception.EmailException;
import com.fis.notification.model.EmailAttachment;
import com.fis.notification.model.EmailMessage;
import com.fis.notification.service.EmailService;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.mail.MailProperties;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;
import org.springframework.util.StringUtils;

import java.io.ByteArrayInputStream;
import java.io.UnsupportedEncodingException;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * @author Phuc Vu Minh
 * @since 28/10/2025
 */
@Slf4j
@Service
@RequiredArgsConstructor
@ConditionalOnProperty({"spring.mail.host"})
public class EmailServiceImpl implements EmailService {
    
    private final JavaMailSender mailSender;
    private final EmailProperties emailProps;
    private final MailProperties serverProps;
    
    @Override
    public void send(EmailMessage message) {
        validate(message);
        try {
            MimeMessage mime = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(
                    mime,
                    hasAttachments(message),
                    StandardCharsets.UTF_8.name()
            );
            
            applyFrom(helper);
            applyReplyTo(helper);
            applyRecipients(helper, message);
            helper.setSubject(message.getSubject());
            helper.setText(message.getBody(), message.isHtml());
            
            applyAttachments(helper, message.getAttachments());
            
            mailSender.send(mime);
            log.info("[mail] sent subject='{}' to={}", message.getSubject(), message.getTo());
        } catch (Exception ex) {
            log.error("[mail] send failed, subject='{}'", message.getSubject(), ex);
            throw new EmailException("Failed to send email", ex);
        }
    }
    
    @Override
    public void sendAsync(EmailMessage message) {
        try {
            send(message);
        } catch (RuntimeException ex) {
            log.error("[mail] async send failed, subject='{}'", message.getSubject(), ex);
        }
    }
    
    // region Internals
    
    private boolean hasAttachments(EmailMessage msg) {
        List<EmailAttachment> atts = msg.getAttachments();
        return atts != null && !atts.isEmpty();
    }
    
    private void applyFrom(MimeMessageHelper helper) throws MessagingException, UnsupportedEncodingException {
        String fromCandidate;
        
        if (emailProps.isPreferAuthUserAsFrom() && StringUtils.hasText(serverProps.getUsername())) {
            fromCandidate = serverProps.getUsername();
        } else if (StringUtils.hasText(emailProps.getFrom())) {
            fromCandidate = emailProps.getFrom();
        } else {
            fromCandidate = serverProps.getUsername();
        }
        
        if (!StringUtils.hasText(fromCandidate)) {
            throw new EmailException("'From' cannot be resolved (username/from is blank)");
        }
        
        String personal = StringUtils.hasText(emailProps.getPersonal()) ? emailProps.getPersonal() : null;
        
        if (StringUtils.hasText(personal)) {
            helper.setFrom(new InternetAddress(fromCandidate, personal));
        } else {
            helper.setFrom(fromCandidate);
        }
    }
    
    private void applyReplyTo(MimeMessageHelper helper) throws MessagingException {
        if (StringUtils.hasText(emailProps.getReplyTo())) {
            helper.setReplyTo(emailProps.getReplyTo());
        }
    }
    
    private void applyRecipients(MimeMessageHelper helper, EmailMessage msg) throws MessagingException {
        if (!CollectionUtils.isEmpty(msg.getTo())) {
            helper.setTo(msg.getTo().toArray(String[]::new));
        }
        if (!CollectionUtils.isEmpty(msg.getCc())) {
            helper.setCc(msg.getCc().toArray(String[]::new));
        }
        if (!CollectionUtils.isEmpty(msg.getBcc())) {
            helper.setBcc(msg.getBcc().toArray(String[]::new));
        }
    }
    
    private void applyAttachments(MimeMessageHelper helper, List<EmailAttachment> attachments) throws MessagingException {
        if (CollectionUtils.isEmpty(attachments)) {
            return;
        }
        for (EmailAttachment att : attachments) {
            // ContentType may be null; MimeMessageHelper can infer for common cases
            helper.addAttachment(att.getFilename(), () -> new ByteArrayInputStream(att.getData()), att.getContentType());
        }
    }
    
    // endregion
}
