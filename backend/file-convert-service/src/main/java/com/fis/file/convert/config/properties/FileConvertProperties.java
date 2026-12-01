package com.fis.file.convert.config.properties;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

import java.util.LinkedHashMap;
import java.util.Map;

@Data
@Configuration
@ConfigurationProperties(prefix = "file.convert")
public class FileConvertProperties {

    private Pdf pdf = new Pdf();

    @Data
    public static class Pdf {
        /**
         * Whether to export bookmarks/outlines into the PDF.
         */
        private Boolean exportBookmarks = Boolean.TRUE;

        /**
         * Whether to downsample images to reduce output size.
         */
        private Boolean reduceImageResolution = Boolean.TRUE;

        /**
         * Maximum image resolution (DPI) when downsampling is enabled.
         */
        @Min(72)
        @Max(600)
        private Integer maxImageResolution = 150;

        /**
         * Use lossless compression (PNG-like). If false, JPEG compression is used.
         */
        private Boolean useLosslessCompression = Boolean.FALSE;

        /**
         * JPEG quality (0..100). Only used when lossless=false.
         */
        @Min(0)
        @Max(100)
        private Integer quality = 90;

        /**
         * PDF version profile: 0=PDF 1.4, 1=PDF/A-1a, 2=PDF/A-2b, etc. (LibreOffice dependent).
         */
        private Integer selectPdfVersion;

        /**
         * Emit tagged PDF for accessibility.
         */
        private Boolean useTaggedPdf;

        /**
         * Embed standard fonts.
         */
        private Boolean embedStandardFonts;

        /**
         * Export notes/comments.
         */
        private Boolean exportNotes;

        /**
         * Keep form fields editable in output PDF.
         */
        private Boolean exportFormFields;

        /**
         * Build a filter-data map for JODConverter's {@code setFilterData(...)}.
         * <p>Keys must match LibreOffice PDF export filter names.</p>
         *
         * @return immutable-like map (in insertion order) with non-null entries only
         */
        public Map<String, Object> toFilterData() {
            Map<String, Object> m = new LinkedHashMap<>();
            put(m, "ExportBookmarks", exportBookmarks);
            put(m, "ReduceImageResolution", reduceImageResolution);
            put(m, "MaxImageResolution", maxImageResolution);
            put(m, "UseLosslessCompression", useLosslessCompression);
            put(m, "Quality", quality);
            put(m, "SelectPdfVersion", selectPdfVersion);
            put(m, "UseTaggedPDF", useTaggedPdf);
            put(m, "EmbedStandardFonts", embedStandardFonts);
            put(m, "ExportNotes", exportNotes);
            put(m, "ExportFormFields", exportFormFields);
            return m;
        }

        private void put(Map<String, Object> m, String k, Object v) {
            if (v != null) {
                m.put(k, v);
            }
        }
    }
}
