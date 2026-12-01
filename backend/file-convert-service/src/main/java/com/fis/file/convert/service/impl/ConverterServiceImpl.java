package com.fis.file.convert.service.impl;

import com.fis.file.convert.config.properties.FileConvertProperties;
import com.fis.file.convert.service.ConverterService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jodconverter.core.DocumentConverter;
import org.jodconverter.core.document.DefaultDocumentFormatRegistry;
import org.jodconverter.core.document.DocumentFamily;
import org.jodconverter.core.document.DocumentFormat;
import org.jodconverter.core.office.OfficeException;
import org.springframework.lang.NonNull;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.EnumSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@Slf4j
@Service
@RequiredArgsConstructor
public class ConverterServiceImpl implements ConverterService {

    private static final Set<DocumentFamily> PDF_FAMILIES =
            EnumSet.of(DocumentFamily.TEXT, DocumentFamily.SPREADSHEET, DocumentFamily.PRESENTATION, DocumentFamily.DRAWING);

    private final DocumentConverter converter;
    private final FileConvertProperties fileConvertProperties;

    @Override
    public byte[] convertToPdf(@NonNull InputStream in, @NonNull String fromExt) throws IOException, OfficeException {
        String src = normalizeExt(fromExt);
        Map<String, Object> filterData = fileConvertProperties.getPdf().toFilterData();
        DocumentFormat pdfFormat = buildPdfFormat(filterData);
        log.info("Convert stream [{}] -> pdf with FilterData={}", src, filterData);

        DocumentFormat input = resolveInputFormat(src);
        return convertStream(in, input, pdfFormat);
    }

    @Override
    public byte[] convert(@NonNull InputStream in, @NonNull String fromExt, @NonNull String toExt) throws IOException, OfficeException {
        String src = normalizeExt(fromExt);
        String tgt = normalizeExt(toExt);

        DocumentFormat target = DefaultDocumentFormatRegistry.getInstance().getFormatByExtension(tgt);
        if (target == null) {
            throw new IllegalArgumentException("Unsupported target extension: " + tgt);
        }
        return convert(in, src, target);
    }

    @Override
    public byte[] convert(@NonNull InputStream in, @NonNull String fromExt, @NonNull DocumentFormat targetFormat) throws IOException, OfficeException {
        String src = normalizeExt(fromExt);
        log.info("Convert stream [{}] -> '{}'", src, targetFormat.getExtension());

        DocumentFormat input = resolveInputFormat(src);
        return convertStream(in, input, targetFormat);
    }

    // region Internals

    private byte[] convertStream(InputStream in, DocumentFormat inputFormat, DocumentFormat targetFormat) throws IOException, OfficeException {
        try (ByteArrayOutputStream os = new ByteArrayOutputStream()) {
            if (inputFormat != null) {
                converter.convert(in).as(inputFormat).to(os).as(targetFormat).execute();
            } else {
                converter.convert(in).to(os).as(targetFormat).execute();
            }
            return os.toByteArray();
        }
    }

    /**
     * Build a PDF {@link DocumentFormat} with FilterData applied to all relevant families
     * (TEXT, SPREADSHEET, PRESENTATION, DRAWING).
     */
    private DocumentFormat buildPdfFormat(Map<String, Object> filterData) {
        DocumentFormat.Builder b = DocumentFormat.builder().from(DefaultDocumentFormatRegistry.PDF);
        for (DocumentFamily fam : PDF_FAMILIES) {
            // LibreOffice expects "FilterData" as a map on store properties.
            b.storeProperty(fam, "FilterData", filterData);
        }
        return b.build();
    }

    private String normalizeExt(String ext) {
        String s = ext == null ? "" : ext.trim();
        if (s.startsWith(".")) {
            s = s.substring(1);
        }
        return s.toLowerCase(Locale.ROOT);
    }

    private DocumentFormat resolveInputFormat(String fromExt) {
        if (fromExt == null || fromExt.isBlank()) {
            return null;
        }
        String e = fromExt.toLowerCase(Locale.ROOT);
        if ("txt".equals(e) || "json".equals(e) || "xml".equals(e) || "csv".equals(e)) {
            return DocumentFormat.builder()
                    .from(DefaultDocumentFormatRegistry.TXT)
                    .loadProperty("FilterOptions", "utf8")
                    .build();
        }
        return null;
    }

    // endregion
}
