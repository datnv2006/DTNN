package com.fis.file.document.pdf;

import com.fis.core.helper.RestClientHelper;
import com.fis.file.document.config.DocumentProperties;
import com.fis.security.util.SecurityUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.Map;

/**
 * High-fidelity DOCX -> PDF converter that delegates to a LibreOffice-backed file-convert
 * service over HTTP. Uses LibreOffice rendering to preserve layout of complex documents.
 *
 * <p>Mirrors the {@code file-convert-service} contract: multipart POST with a {@code file}
 * part and {@code fromExt=docx}, returning PDF bytes.
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "fis.document", name = "enabled", havingValue = "true", matchIfMissing = true)
public class LibreOfficeHttpPdfConverter implements PdfConverter {

    private final RestClientHelper restClientHelper;
    private final DocumentProperties properties;

    @Override
    public byte[] toPdf(byte[] docxBytes, String filename) {
        if (docxBytes == null || docxBytes.length == 0) {
            throw new IllegalArgumentException("docxBytes is null or empty");
        }
        DocumentProperties.LibreOffice cfg = properties.getPdf().getLibreoffice();
        if (cfg.getBaseUrl() == null || cfg.getBaseUrl().isBlank()) {
            throw new IllegalStateException("fis.document.pdf.libreoffice.base-url is not configured");
        }

        String url = cfg.getBaseUrl() + cfg.getConvertEndpoint();
        String name = (filename == null || filename.isBlank()) ? "document.docx" : filename;
        log.info("Converting docx -> pdf (LibreOffice HTTP): {} -> {}", name, url);

        HttpHeaders headers = new HttpHeaders();
        String token = resolveBearerToken();
        if (token != null && !token.isBlank()) {
            headers.setBearerAuth(token);
        }

        Map<String, Object> otherParts = new HashMap<>();
        String fromExt = "docx";
        if (name.contains(".")) {
            fromExt = name.substring(name.lastIndexOf('.') + 1).toLowerCase();
        }
        otherParts.put("fromExt", fromExt);

        byte[] pdf = restClientHelper.postMultipartFile(
                url, headers, "file", name, docxBytes,
                MediaType.APPLICATION_OCTET_STREAM, otherParts, byte[].class);

        log.info("Converted docx -> pdf (LibreOffice HTTP), size: {} bytes", pdf != null ? pdf.length : 0);
        return pdf;
    }

    private String resolveBearerToken() {
        try {
            return SecurityUtils.getTokenString();
        } catch (Exception e) {
            log.debug("No bearer token available for file-convert call: {}", e.getMessage());
            return null;
        }
    }
}
