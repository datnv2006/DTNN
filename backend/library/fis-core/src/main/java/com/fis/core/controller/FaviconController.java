package com.fis.core.controller;

import io.swagger.v3.oas.annotations.Hidden;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * @author Phuc Vu Minh
 * @since 14/08/2025
 */
@Hidden
@RestController
public class FaviconController {
    
    @GetMapping("favicon.ico")
    public void favicon() {
        // No-op
    }
}
