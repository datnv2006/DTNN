package com.fis.file.document.pdf;

/**
 * Converts a DOCX byte stream to PDF. Implementations are selected via
 * {@code fis.document.pdf.engine}.
 */
public interface PdfConverter {

    /**
     * @param docxBytes source .docx bytes
     * @param filename  logical filename (used by remote converters; ignored in-process)
     * @return PDF bytes
     */
    byte[] toPdf(byte[] docxBytes, String filename);
}
