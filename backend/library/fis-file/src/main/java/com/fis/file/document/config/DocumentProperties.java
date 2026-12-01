package com.fis.file.document.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * Configuration for document generation (DOCX -> PDF via the LibreOffice file-convert service).
 *
 * <pre>
 * fis:
 *   document:
 *     pdf:
 *       libreoffice:
 *         base-url: http://host:8090
 *         convert-endpoint: /convert/pdf
 * </pre>
 */
@Data
@Configuration
@ConfigurationProperties(prefix = "fis.document")
public class DocumentProperties {

    private Pdf pdf = new Pdf();

    @Data
    public static class Pdf {
        private LibreOffice libreoffice = new LibreOffice();
    }

    @Data
    public static class LibreOffice {
        /** Base URL of the file-convert service, e.g. {@code http://10.15.24.72:8090}. */
        private String baseUrl;
        /** Convert-to-PDF endpoint path appended to {@link #baseUrl}. */
        private String convertEndpoint = "/convert/pdf";
    }
}
