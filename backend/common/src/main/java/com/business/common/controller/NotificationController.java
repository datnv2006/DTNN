package com.business.common.controller;

import com.fis.common.constants.ResponseCode;
import com.fis.common.constants.ResponseDescription;
import com.fis.common.model.request.SearchRequest;
import com.fis.core.http.ResponseBuilder;
import com.fis.core.util.CoreUtils;
import com.business.common.model.request.NotificationFilter;
import com.business.common.model.request.NotifyRequest;
import com.business.common.model.request.TestSendNotificationRequest;
import com.business.common.service.NotificationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.*;

/**
 * @author Phuc Vu Minh
 * @since 05/11/2025
 */
@Slf4j
@RestController
@RequiredArgsConstructor
@RequestMapping("/notification")
@Tag(name = "Notification", description = "Provides REST endpoints to send business notifications.")
public class NotificationController {

    private final NotificationService notificationService;

    @Operation(summary = "Send notification", description = """
            Accepts a NotifyRequest describing the business event, channels, recipients,
            and RabbitMQ routing information, then forwards it to the NotificationService.
            """, responses = {
            @ApiResponse(responseCode = ResponseCode.NO_CONTENT, description = ResponseDescription.NO_CONTENT),
            @ApiResponse(responseCode = ResponseCode.BAD_REQUEST, description = "Validation error", content = @Content),
            @ApiResponse(responseCode = ResponseCode.INTERNAL_SERVER_ERROR, description = "Server error", content = @Content(schema = @Schema(implementation = String.class)))
    })
    @PostMapping("/send")
    public ResponseEntity<Object> sendNotification(@Valid @RequestBody NotifyRequest request) {
        if (!StringUtils.hasText(request.getCorrelationId())) {
            request.setCorrelationId(CoreUtils.getRequestId());
        }

        notificationService.send(request);
        return ResponseBuilder.noContent();
    }

    @PostMapping("/find-all")
    public ResponseEntity<Object> findAll(@RequestBody SearchRequest<NotificationFilter> request) {
        return ResponseBuilder.ok(notificationService.findAll(request));
    }

    @PostMapping("/unread-count")
    public ResponseEntity<Object> unreadCount(@RequestBody NotificationFilter request) {
        return ResponseBuilder.ok(notificationService.getUnreadCount(request));
    }

    @PostMapping("/{id}/read")
    public ResponseEntity<Object> markRead(@PathVariable("id") Long id) {
        notificationService.markAsRead(id);
        return ResponseBuilder.ok();
    }

    @PostMapping("/test/send")
    public ResponseEntity<Object> sendTest(@RequestBody TestSendNotificationRequest request) {
        notificationService.sendTestNotification(request);
        return ResponseBuilder.ok();
    }
}
