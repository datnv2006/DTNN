package com.fis.file.convert.service;

import org.jodconverter.core.document.DocumentFormat;
import org.jodconverter.core.office.OfficeException;
import org.springframework.lang.NonNull;

import java.io.IOException;
import java.io.InputStream;

public interface ConverterService {

    /**
     * Convert an input stream to PDF.
     *
     * @param in      input stream (caller manages lifecycle)
     * @param fromExt source extension without dot (e.g., "docx", "xlsx")
     * @return byte[] of the generated PDF
     * @throws IOException if reading the stream fails
     * @throws OfficeException if the conversion fails
     */
    byte[] convertToPdf(@NonNull InputStream in, @NonNull String fromExt) throws IOException, OfficeException;

    /**
     * Convert an input stream to any target extension.
     *
     * @param in      input stream (caller manages lifecycle)
     * @param fromExt source extension without dot (e.g., "docx")
     * @param toExt   target extension without dot (e.g., "pdf", "html")
     * @return byte[] of the converted document
     * @throws IOException if reading the stream fails
     * @throws OfficeException if the conversion fails or the target format is unsupported
     */
    byte[] convert(@NonNull InputStream in, @NonNull String fromExt, @NonNull String toExt) throws IOException, OfficeException;

    /**
     * Low-level variant using a specific {@link DocumentFormat} as the target.
     *
     * @param in           input stream (caller manages lifecycle)
     * @param fromExt      source extension
     * @param targetFormat JODConverter {@link DocumentFormat}
     * @return byte[] of the converted document
     * @throws IOException if reading the stream fails
     * @throws OfficeException if the conversion fails
     */
    byte[] convert(@NonNull InputStream in, @NonNull String fromExt, @NonNull DocumentFormat targetFormat) throws IOException, OfficeException;
}
