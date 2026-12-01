package com.fis.file.convert.controller;

import com.fis.common.constants.ResponseCode;
import com.fis.core.http.ResponseBuilder;
import com.fis.file.convert.service.ConverterService;
import com.fis.file.util.ContentTypeUtils;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.io.FilenameUtils;
import org.jodconverter.core.office.OfficeException;
import org.springframework.http.*;
import org.springframework.lang.NonNull;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Objects;

@Slf4j
@RestController
@RequiredArgsConstructor
@RequestMapping("/convert")
@Tag(name = "File Convert", description = "Convert Office documents to PDF or other formats.")
public class ConverterController {

    private final ConverterService converterService;

    @Operation(
            summary = "Convert to PDF",
            description = "Accepts a single file and returns a PDF. The source extension is derived from the filename.",
            responses = {
                    @ApiResponse(
                            responseCode = ResponseCode.OK,
                            description = "PDF bytes",
                            content = @Content(mediaType = MediaType.APPLICATION_PDF_VALUE,
                                    schema = @Schema(type = "string", format = "binary")))
            }
    )
    @PostMapping(value = "/pdf", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<Object> convertToPdf(
            @Parameter(description = "Source file to convert", required = true, in = ParameterIn.DEFAULT)
            @RequestPart("file") MultipartFile file,
            @Parameter(description = "Optional output filename. Defaults to source base name with .pdf")
            @RequestParam(name = "filename", required = false) String outName) throws IOException, OfficeException {
        String srcName = safeName(file.getOriginalFilename());
        String fromExt = extOf(srcName);
        String outFile = StringUtils.hasText(outName) ? ensureExt(outName, "pdf") : baseNamePlus(srcName, "pdf");

        byte[] data;
        try (InputStream in = file.getInputStream()) {
            data = converterService.convertToPdf(in, fromExt);
        }

        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, asAttachment(outFile))
                .contentType(MediaType.APPLICATION_PDF)
                .body(data);
    }

    @Operation(
            summary = "Convert to any extension",
            description = "Accepts a single file and converts it to the given target extension (e.g., pdf, html, txt, odt).",
            responses = {
                    @ApiResponse(
                            responseCode = ResponseCode.OK,
                            description = "Binary content",
                            content = @Content(mediaType = MediaType.APPLICATION_OCTET_STREAM_VALUE,
                                    schema = @Schema(type = "string", format = "binary")))
            }
    )
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<Object> convertToFormat(
            @Parameter(description = "Source file to convert", required = true)
            @RequestPart("file") MultipartFile file,
            @Parameter(description = "Target format/extension without dot (e.g., pdf, html, txt, odt).", required = true)
            @RequestParam("format") String format,
            @Parameter(description = "Optional output filename. Defaults to source base name with target extension.")
            @RequestParam(name = "filename", required = false) String outName) throws IOException, OfficeException {
        String srcName = safeName(file.getOriginalFilename());
        String fromExt = extOf(srcName);
        String targetExt = normalizeExt(format);
        if (!StringUtils.hasText(targetExt)) {
            return ResponseBuilder.badRequest("format is blank");
        }

        String outFile = StringUtils.hasText(outName) ? ensureExt(outName, targetExt) : baseNamePlus(srcName, targetExt);

        byte[] data;
        try (InputStream in = file.getInputStream()) {
            data = converterService.convert(in, fromExt, targetExt);
        }

        String ct = ContentTypeUtils.detect(data, outFile);
        MediaType media = mediaTypeOrOctet(ct);
        boolean inline = isInlineSupported(media);
        String cd = inline ? inlineDisposition(outFile) : asAttachment(outFile);

        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, cd)
                .contentType(media)
                .body(data);
    }

    // region Internals

    private String safeName(String name) {
        return StringUtils.hasText(name) ? name : "file";
    }

    private String extOf(String filename) {
        String ext = FilenameUtils.getExtension(safeName(filename));
        return StringUtils.hasText(ext) ? ext : "bin";
    }

    private String ensureExt(String filename, String ext) {
        String fn = filename.trim();
        String target = ext.trim();
        if (!fn.toLowerCase().endsWith("." + target.toLowerCase())) {
            return FilenameUtils.getBaseName(fn) + "." + target;
        }
        return fn;
    }

    private String baseNamePlus(String filename, String newExt) {
        String base = FilenameUtils.getBaseName(safeName(filename));
        return base + "." + newExt;
    }

    private String normalizeExt(@NonNull String ext) {
        String s = ext.trim();
        if (s.startsWith(".")) {
            s = s.substring(1);
        }
        return s.toLowerCase();
    }

    private String asAttachment(String filename) {
        return ContentDisposition.attachment()
                .filename(filename, StandardCharsets.UTF_8)
                .build().toString();
    }

    private String inlineDisposition(String filename) {
        return ContentDisposition.inline()
                .filename(filename, StandardCharsets.UTF_8)
                .build().toString();
    }

    private boolean isInlineSupported(MediaType type) {
        String ct = type.toString();
        return ct.startsWith("image/") || MediaType.APPLICATION_PDF_VALUE.equals(ct)
                || ct.startsWith("text/") || MediaType.TEXT_HTML_VALUE.equals(ct)
                || "application/xhtml+xml".equals(ct);
    }

    private MediaType mediaTypeOrOctet(String contentType) {
        if (!StringUtils.hasText(contentType)) {
            return MediaType.APPLICATION_OCTET_STREAM;
        }
        try {
            return Objects.requireNonNullElse(MediaType.parseMediaType(contentType), MediaType.APPLICATION_OCTET_STREAM);
        } catch (InvalidMediaTypeException ex) {
            log.warn("Invalid Content-Type '{}', fallback to application/octet-stream", contentType);
            return MediaType.APPLICATION_OCTET_STREAM;
        }
    }

    // endregion
}
