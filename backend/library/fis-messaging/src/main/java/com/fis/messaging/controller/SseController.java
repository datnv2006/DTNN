package com.fis.messaging.controller;

import com.fis.common.constants.ResponseCode;
import com.fis.core.http.ResponseBuilder;
import com.fis.messaging.model.request.SsePushRequest;
import com.fis.messaging.service.SseService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.lang.Nullable;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * @author Phuc Vu Minh
 * @since 10/11/2025
 */
@Slf4j
@RestController
@RequiredArgsConstructor
@RequestMapping("/messaging/sse")
@ConditionalOnProperty(prefix = "messaging.sse", name = "enabled", havingValue = "true")
@Tag(name = "Messaging SSE", description = "Subscribe to and push Server-Sent Events per username.")
public class SseController {
    
    private static final String TEXT_EVENT_STREAM_UTF8 = MediaType.TEXT_EVENT_STREAM_VALUE + ";charset=UTF-8";
    
    private final SseService sseService;
    
    @Operation(
            summary = "Subscribe SSE by username",
            description = "Open an SSE stream bound to a username. If `username` is omitted or blank, the server will resolve it from the security context.",
            responses = {
                    @ApiResponse(responseCode = ResponseCode.OK, description = "SSE stream opened",
                            content = @Content(mediaType = TEXT_EVENT_STREAM_UTF8)),
                    @ApiResponse(responseCode = ResponseCode.UNAUTHORIZED, description = "Username cannot be resolved", content = @Content),
                    @ApiResponse(responseCode = ResponseCode.INTERNAL_SERVER_ERROR, description = "Server error", content = @Content)
            }
    )
    @GetMapping(value = "/subscribe", produces = TEXT_EVENT_STREAM_UTF8)
    public SseEmitter subscribe(
            @Parameter(description = "Username to bind the stream. If null/blank, backend resolves from SecurityContext.")
            @RequestParam(name = "username", required = false) @Nullable String username,
            @Parameter(description = "Optional client-provided id to identify this emitter later.")
            @RequestParam(name = "emitterId", required = false) @Nullable String emitterId) {
        return sseService.subscribe(username, emitterId);
    }
    
    @Operation(
            summary = "Push an event to a username (default event name)",
            description = "Push a payload to all active emitters of the specified username using the default event name.",
            responses = {
                    @ApiResponse(responseCode = ResponseCode.NO_CONTENT, description = "Event queued/sent"),
                    @ApiResponse(responseCode = ResponseCode.BAD_REQUEST, description = "Validation error", content = @Content)
            }
    )
    @PostMapping("/push")
    public ResponseEntity<Object> push(@Valid @RequestBody SsePushRequest request) {
        sseService.sendToUser(request.getUsername(), request.getData());
        return ResponseBuilder.noContent();
    }
    
    @Operation(
            summary = "Push an event to a username (custom event name)",
            description = """
                    Push a payload to all active emitters of the specified username using a custom event name.
                    If the provided event name is null/blank, the service will fall back to the default event name.
                    """,
            responses = {
                    @ApiResponse(responseCode = ResponseCode.NO_CONTENT, description = "Event queued/sent"),
                    @ApiResponse(responseCode = ResponseCode.BAD_REQUEST, description = "Validation error", content = @Content)
            }
    )
    @PostMapping("/push/{eventName}")
    public ResponseEntity<Object> pushWithEvent(@Parameter(description = "Custom SSE event name")
                                                @PathVariable("eventName") String eventName,
                                                @Valid @RequestBody SsePushRequest request) {
        sseService.sendToUser(request.getUsername(), eventName, request.getData());
        return ResponseBuilder.noContent();
    }
    
    @Operation(
            summary = "Get active emitter count",
            description = "Return the number of active SSE connections for a username.",
            responses = {
                    @ApiResponse(responseCode = ResponseCode.OK, description = "Count returned",
                            content = @Content(schema = @Schema(implementation = Integer.class)))
            }
    )
    @GetMapping("/active")
    public ResponseEntity<Object> active(@Parameter(description = "Username to inspect")
                                         @RequestParam("username") String username) {
        return ResponseBuilder.ok(sseService.activeEmitters(username));
    }
    
    @Operation(
            summary = "Check if a username has any active subscribers",
            description = "Return true if the username currently has at least one active SSE subscriber.",
            responses = {
                    @ApiResponse(responseCode = "200", description = "Presence returned",
                            content = @Content(schema = @Schema(implementation = Boolean.class)))
            }
    )
    @GetMapping("/has-subscriber")
    public ResponseEntity<Object> hasSubscriber(@Parameter(description = "Username to check")
                                                @RequestParam("username") String username) {
        return ResponseBuilder.ok(sseService.hasSubscriber(username));
    }
    
    @Operation(
            summary = "Unsubscribe all streams of a username",
            description = """
                    Close and remove all active SSE connections bound to the given username.
                    If `username` is omitted/blank, the backend resolves it from the SecurityContext.
                    """,
            responses = {
                    @ApiResponse(responseCode = ResponseCode.NO_CONTENT, description = "Unsubscribed (or no active connections)"),
                    @ApiResponse(responseCode = ResponseCode.UNAUTHORIZED, description = "Username cannot be resolved", content = @Content)
            }
    )
    @DeleteMapping("/unsubscribe")
    public ResponseEntity<Object> unsubscribe(
            @Parameter(description = "Username to unbind. If null/blank, backend resolves from SecurityContext.")
            @RequestParam(name = "username", required = false) @Nullable String username) {
        sseService.unsubscribe(username);
        return ResponseBuilder.noContent();
    }
    
    @Operation(
            summary = "Unsubscribe exactly one stream by emitterId",
            description = """
                    Close and remove exactly one SSE connection identified by `emitterId`.
                    Username is NOT required; the server resolves it from the internal index.
                    """,
            responses = {
                    @ApiResponse(responseCode = ResponseCode.NO_CONTENT, description = "Emitter closed or no-op if not found")
            }
    )
    @DeleteMapping("/unsubscribe-one")
    public ResponseEntity<Object> unsubscribeOne(
            @Parameter(description = "Emitter id returned in init event (or provided at subscribe time).")
            @RequestParam("emitterId") String emitterId) {
        sseService.unsubscribeById(null, emitterId);
        return ResponseBuilder.noContent();
    }
}
