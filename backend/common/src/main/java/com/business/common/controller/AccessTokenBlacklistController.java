package com.business.common.controller;

import com.fis.common.constants.ResponseCode;
import com.fis.core.http.ResponseBuilder;
import com.business.common.service.AccessTokenBlacklistService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * @author Phuc Vu Minh
 * @since 11/12/2025
 */
@Slf4j
@RestController
@RequiredArgsConstructor
@RequestMapping("/auth/token")
@Tag(name = "Token Management", description = "APIs for checking and blacklisting access tokens.")
public class AccessTokenBlacklistController {
    
    private final AccessTokenBlacklistService accessTokenBlacklistService;
    
    @Operation(
            summary = "Blacklist current access token",
            description = """
                    Validate current access token from SecurityContext and store its identifier in Redis
                    so that API gateway/resource server can reject it later.
                    """,
            responses = {
                    @ApiResponse(
                            responseCode = ResponseCode.NO_CONTENT,
                            description = "Token blacklisted successfully (no content returned)"
                    ),
                    @ApiResponse(
                            responseCode = ResponseCode.BAD_REQUEST,
                            description = "Invalid state (no JWT, no exp, or already expired)"
                    ),
                    @ApiResponse(
                            responseCode = ResponseCode.UNAUTHORIZED,
                            description = "Unauthorized (missing or invalid access token)"
                    )
            }
    )
    @PostMapping("/blacklist")
    public ResponseEntity<Object> blacklistCurrentToken() {
        accessTokenBlacklistService.blacklistCurrentAccessToken();
        return ResponseBuilder.noContent();
    }
}
