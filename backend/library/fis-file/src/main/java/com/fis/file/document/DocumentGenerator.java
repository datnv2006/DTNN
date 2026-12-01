package com.fis.file.document;

import com.fis.file.document.model.DocxFillData;
import com.fis.file.document.pdf.PdfConverter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.docx4j.openpackaging.exceptions.Docx4JException;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import java.io.IOException;

/**
 * Single entry point for template-based document generation.
 *
 * <p>Reusable across every biên bản — a caller only supplies the .docx template bytes and a
 * {@link DocxFillData} of key/value pairs (plus optional repeating rows). Two operations:
 * <ul>
 *     <li>{@link #fillDocx} — fill the template and return the .docx.</li>
 *     <li>{@link #fillToPdf} — fill the template and convert the result to PDF.</li>
 * </ul>
 */
@Slf4j
@Service
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "fis.document", name = "enabled", havingValue = "true", matchIfMissing = true)
public class DocumentGenerator {

    private final DocxTemplateFiller filler;
    private final PdfConverter pdfConverter;

    /**
     * Fill a DOCX template with the given data.
     *
     * @param templateBytes raw .docx template bytes
     * @param data          placeholders + optional repeating table rows
     * @return filled .docx bytes
     */
    public byte[] fillDocx(byte[] templateBytes, DocxFillData data) throws IOException, Docx4JException {
        return filler.fill(templateBytes, data);
    }

    /**
     * Fill a DOCX template and convert the result to PDF using the configured engine
     * (FOP by default, LibreOffice over HTTP when enabled).
     *
     * @param templateBytes raw .docx template bytes
     * @param data          placeholders + optional repeating table rows
     * @param pdfFilename   logical output name (used by the remote converter; may be null)
     * @return PDF bytes
     */
    public byte[] fillToPdf(byte[] templateBytes, DocxFillData data, String pdfFilename)
            throws IOException, Docx4JException {
        byte[] docx = filler.fill(templateBytes, data);
        return pdfConverter.toPdf(docx, pdfFilename);
    }
}
