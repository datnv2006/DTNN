package com.fis.configengine.service.impl;

import com.fis.common.constants.ZoneIdConstants;
import com.fis.configengine.constants.AppConstants;
import com.fis.file.document.DocumentGenerator;
import com.fis.file.document.model.DocxFillData;
import com.fis.file.document.pdf.PdfConverter;
import com.fis.file.model.StoredObject;
import com.fis.file.service.FileStorageManager;
import com.fis.file.service.FileStorageService;
import com.fis.configengine.dto.DocHeaderDto;
import com.fis.configengine.dto.DocSignatureDto;
import com.fis.configengine.dto.DocRenderResultDto;
import com.fis.configengine.dto.DocRenderedFileDto;
import com.fis.configengine.dto.DocTemplateFieldConfigDto;
import com.fis.configengine.dto.DocTypeConfigDto;
import com.fis.configengine.entity.*;
import com.fis.configengine.model.mapper.DocHeaderMapper;
import com.fis.configengine.model.mapper.DocSignatureMapper;
import com.fis.configengine.repository.*;
import com.fis.configengine.service.DocContentService;
import com.fis.configengine.service.DocTemplateRenderService;
import com.fis.configengine.service.DocTypeConfigService;
import com.fis.configengine.service.UserDirectory;
import com.fis.core.helper.MessageHelper;
import com.fis.core.util.CoreUtils;
import jakarta.validation.ValidationException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.sf.jasperreports.engine.JRDataSource;
import net.sf.jasperreports.engine.JREmptyDataSource;
import net.sf.jasperreports.engine.JRException;
import net.sf.jasperreports.engine.JasperCompileManager;
import net.sf.jasperreports.engine.JasperExportManager;
import net.sf.jasperreports.engine.JasperFillManager;
import net.sf.jasperreports.engine.JasperPrint;
import net.sf.jasperreports.engine.JasperReport;
import net.sf.jasperreports.engine.data.JRMapCollectionDataSource;
import net.sf.jasperreports.engine.export.ooxml.JRDocxExporter;
import net.sf.jasperreports.export.SimpleExporterInput;
import net.sf.jasperreports.export.SimpleOutputStreamExporterOutput;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.lang.reflect.Method;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

import static com.fis.configengine.constants.AppConstants.*;

/**
 * Phase 2: Sinh văn bản từ mẫu MinIO.
 *
 * @author system
 * @since 2026-09-23
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional
public class DocTemplateRenderServiceImpl implements DocTemplateRenderService {

    private final DocTypeConfigService docTypeConfigService;
    private final DocHeaderRepository docHeaderRepository;
    private final DocAttrRepository docAttrRepository;
    private final DocGridAttrRepository docGridAttrRepository;
    private final DocSignatureRepository docSignatureRepository;
    private final DocumentRepository documentRepository;
    private final DocumentFileRepository documentFileRepository;
    private final DocumentLinkRepository documentLinkRepository;
    private final FileStorageManager fileStorageManager;
    private final DocumentGenerator documentGenerator;
    private final PdfConverter pdfConverter;
    private final MessageHelper messageHelper;
    private final UserDirectory userDirectory;
    private final DocOptionLabelResolver optionLabelResolver;
    private final DocHeaderMapper docHeaderMapper;
    private final DocSignatureMapper docSignatureMapper;
    private final DocHeaderAttrSync headerAttrSync;
    /** Khoá STORAGE=CONTENT (HTML vùng soạn thảo) — in ra văn bản thuần, không đọc thẳng DOC_ATTR được. */
    private final DocContentService docContentService;
    private final com.fis.configengine.service.quality.QualityDocumentService qualityDocuments;
    private final com.fis.configengine.service.DocTypePolicyService docTypePolicyService;

    private static final java.text.DecimalFormatSymbols NUMBER_SYMBOLS_VI =
            java.text.DecimalFormatSymbols.getInstance(java.util.Locale.forLanguageTag("vi-VN"));
    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern(DATE_FORMATTER_PATTERN);
    private static final DateTimeFormatter DATETIME_FORMATTER = DateTimeFormatter.ofPattern(DATE_TIME_FORMATTER_PATTERN);
    private static final java.util.regex.Pattern OPTION_LABEL_LOOKUP =
            java.util.regex.Pattern.compile("OPTION_LABEL\\([A-Za-z_]\\w*\\)");

    /**
     * Vòng đời văn bản theo cùng mô hình với {@code report-service} ({@code ReportApprovalService}):
     * <ul>
     *   <li>Dự thảo / Từ chối: văn bản sinh lại từ mẫu mỗi lần xem, chưa lưu gì;</li>
     *   <li>Gửi duyệt: ĐÓNG BĂNG — sinh một lần và lưu vào quản lý văn bản ({@link #renderAndStore});</li>
     *   <li>Ký trong hệ thống: mỗi cấp ký thì {@code ApprovalEngine} (library/fis-approval) ký số chồng lên
     *       PDF và ghi khoá tệp mới vào {@code DOC_HEADER.CURRENT_FILE_KEY} — giống {@code report-service};</li>
     *   <li>Từ sau khi trình (Chờ duyệt / Đã duyệt / Đã hủy): xem không sinh lại, trả bản ký số ở
     *       {@code CURRENT_FILE_KEY}; không có thì bản có chữ ký sinh từ mẫu (dữ liệu cũ), rồi bản đóng băng.</li>
     * </ul>
     * Người ký, thời điểm ký, lý do từ chối không in lại vào tệp mà đọc từ {@code DOC_SIGNATURE}
     * (timeline duyệt).
     *
     * <p>Nội dung popup được ACTION_POLICY cho sửa trước Đã duyệt: lưu một PDF mới để xem/in,
     * chuyển các liên kết PDF cũ sang HISTORY; chữ ký và PDF đã ký giữ nguyên theo phiên bản gốc.</p>
     *
     * <p>Trình duyệt bên ngoài hệ thống: xem văn bản trả tệp phê duyệt đã ký người dùng tải lên. Chứng từ đã trình
     * mà không có bản đóng băng nào (dữ liệu cũ thiếu tệp) vẫn phải xem được ở mọi trạng thái, nên
     * sinh từ mẫu. Dữ liệu đã khoá sửa từ lúc trình, nên bản sinh ra trùng nội dung đã duyệt.</p>
     *
     * <p>Định dạng tệp theo {@code DOC_TYPE.OUTPUT_FORMAT} admin chọn ở config-field: PDF ra PDF,
     * DOCX ra Word — dùng cho tải về / in.</p>
     *
     * <p>Transaction riêng: màn chi tiết biên bản gọi kèm, mẫu chưa cấu hình / sinh lỗi chỉ làm hỏng
     * phần văn bản, không kéo transaction của màn chi tiết sang rollback-only.</p>
     */
    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW, readOnly = true)
    public DocRenderedFileDto generate(Long docHeaderId) {
        log.info("Sinh văn bản từ mẫu: docHeaderId={}", docHeaderId);
        return resolve(loadHeader(docHeaderId), null);
    }

    /**
     * Như {@link #generate} nhưng luôn ra PDF: popup "Xem văn bản" nhúng tệp vào trình duyệt, mà
     * không phải trình duyệt nào cũng hiển thị được Word.
     */
    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW, readOnly = true)
    public DocRenderedFileDto generateForView(Long docHeaderId) {
        log.info("Sinh văn bản PDF để xem: docHeaderId={}", docHeaderId);
        DocRenderedFileDto file = resolve(loadHeader(docHeaderId), DocOutputFormat.PDF);
        // Ảnh (tệp phê duyệt bên ngoài chụp/scan) trình duyệt nhúng thẳng được; bộ chuyển PDF không nhận ảnh.
        if (isPdf(file.getFileName()) || isImage(file.getFileName())) {
            return file;
        }
        // Bản đóng băng của loại chứng từ xuất Word là .docx — chỉ đổi định dạng, nội dung vẫn là bản đã trình.
        String pdfFileName = toPdfFileName(file.getFileName());
        try {
            return new DocRenderedFileDto(pdfConverter.toPdf(file.getContent(), pdfFileName), pdfFileName);
        } catch (Exception e) {
            log.error("Không chuyển được văn bản sang PDF: docHeaderId={}", docHeaderId, e);
            throw new RuntimeException(messageHelper.getMessage("docRender.render.failed"), e);
        }
    }

    /**
     * Bản đóng băng nếu chứng từ đã trình và có bản đó; còn lại sinh từ mẫu.
     *
     * @param outputFormatOverride {@code null} = theo {@code DOC_TYPE.OUTPUT_FORMAT}
     */
    private DocRenderedFileDto resolve(DocHeader header, String outputFormatOverride) {
        if (!isRegenerable(header)) {
            Optional<DocRenderedFileDto> frozen = findFrozen(header);
            if (frozen.isPresent()) {
                return frozen.get();
            }
            log.info("Chứng từ {} ({}) không có bản đóng băng — sinh từ mẫu", header.getDocHeaderId(),
                    header.getApprovalStatus());
        }
        return renderFromTemplate(header, outputFormatOverride, null);
    }

    /** Chỉ chứng từ chưa trình (Dự thảo) hoặc bị trả về để sửa (Từ chối) mới được sinh lại từ mẫu. */
    private static boolean isRegenerable(DocHeader header) {
        String status = header.getApprovalStatus();
        return status == null || status.isBlank()
                || ApprovalStatus.DRAFT.equals(status) || ApprovalStatus.REJECTED.equals(status);
    }

    /**
     * Văn bản của vòng trình hiện tại: trình duyệt bên ngoài thì tệp phê duyệt đã ký tải lên; còn lại bản đã có chữ
     * ký tới cấp mới nhất nếu có, không thì bản đóng băng lúc gửi duyệt.
     */
    private Optional<DocRenderedFileDto> findFrozen(DocHeader header) {
        Long docHeaderId = header.getDocHeaderId();
        Optional<DocRenderedFileDto> external = loadExternalApprovalFile(header);
        if (external.isPresent()) {
            return external;
        }
        Optional<DocRenderedFileDto> signedByEngine = loadCurrentFile(header);
        if (signedByEngine.isPresent()) {
            return signedByEngine;
        }
        Optional<DocRenderedFileDto> signed = loadLinkedFile(docHeaderId, GENERATED_SIGNED_DOCUMENT_LINK_ROLE);
        return signed.isPresent() ? signed : loadLinkedFile(docHeaderId, GENERATED_DOCUMENT_LINK_ROLE);
    }

    /**
     * Trình duyệt bên ngoài hệ thống: văn bản của chứng từ là tệp phê duyệt đã ký người dùng tải lên
     * ({@code DOCUMENT_LINK.LINK_ROLE=EXTERNAL_APPROVAL}), không phải bản dựng lại từ mẫu (quy-uoc-ql-nk.md
     * "Trình duyệt bên ngoài hệ thống": Số văn bản · Ngày phê duyệt · Tệp văn bản phê duyệt đã ký). Áp mọi loại
     * chứng từ, cả nhập lẫn xuất. Nhiều tệp ⇒ ưu tiên PDF của lần gắn mới nhất. Chỉ chế độ {@code EXTERNAL}: chế độ
     * gửi ngoài rồi vẫn ký trong hệ thống (QLCL vật tư) có bản ký số riêng ở {@code CURRENT_FILE_KEY}.
     */
    private Optional<DocRenderedFileDto> loadExternalApprovalFile(DocHeader header) {
        if (!SignSubmitMode.EXTERNAL.equals(header.getSignSubmitMode())) {
            return Optional.empty();
        }
        List<DocumentFile> files = documentLinkRepository
                .findByObjectTypeAndObjectIdAndLinkRoleOrderByLinkIdDesc(DOC_HEADER_OBJECT_TYPE, header.getDocHeaderId(),
                        DocLinkRole.EXTERNAL_APPROVAL)
                .stream()
                .flatMap(link -> documentFileRepository.findByDocumentId(link.getDocumentId()).stream())
                .filter(file -> file.getFilePath() != null && !file.getFilePath().isBlank())
                .toList();
        Optional<DocumentFile> chosen = files.stream().filter(file -> isPdf(file.getFileName())).findFirst()
                .or(() -> files.stream().findFirst());
        if (chosen.isEmpty()) {
            return Optional.empty();
        }
        byte[] content = fileStorageManager.getDefault().get(null, chosen.get().getFilePath());
        if (content == null) {
            log.warn("Không đọc được tệp phê duyệt bên ngoài: docHeaderId={}, path={}", header.getDocHeaderId(),
                    chosen.get().getFilePath());
            return Optional.empty();
        }
        return Optional.of(new DocRenderedFileDto(content, chosen.get().getFileName()));
    }

    private Optional<DocRenderedFileDto> loadLinkedFile(Long docHeaderId, String linkRole) {
        DocumentFile file = documentLinkRepository
                .findByObjectTypeAndObjectIdAndLinkRoleOrderByLinkIdDesc(DOC_HEADER_OBJECT_TYPE, docHeaderId, linkRole)
                .stream()
                .findFirst()
                .flatMap(link -> documentFileRepository.findByDocumentId(link.getDocumentId()).stream().findFirst())
                .orElse(null);
        if (file == null) {
            return Optional.empty();
        }
        byte[] content = fileStorageManager.getDefault().get(null, file.getFilePath());
        if (content == null) {
            log.warn("Không đọc được văn bản đã đóng băng trên MinIO: {}", file.getFilePath());
            return Optional.empty();
        }
        return Optional.of(new DocRenderedFileDto(content, file.getFileName()));
    }

    /**
     * Bản ký số hiện hành của chứng từ ký trong hệ thống: {@code ApprovalEngine} ghi khoá tệp đã ký (dấu ký từng cấp)
     * vào {@code CURRENT_FILE_KEY}. Trước 10/10 "Xem văn bản" bỏ qua khoá này và trả bản sinh lại từ mẫu — không có
     * dấu ký số (khác báo cáo).
     */
    private Optional<DocRenderedFileDto> loadCurrentFile(DocHeader header) {
        String key = header.getCurrentFileKey();
        if (!(SignSubmitMode.INTERNAL.equals(header.getSignSubmitMode())
                || SignSubmitMode.EXT_SYSTEM.equals(header.getSignSubmitMode())) || key == null || key.isBlank()) {
            return Optional.empty();
        }
        byte[] content = fileStorageManager.getDefault().get(null, key);
        if (content == null) {
            log.warn("Không đọc được bản ký số hiện hành: docHeaderId={}, key={}", header.getDocHeaderId(), key);
            return Optional.empty();
        }
        return Optional.of(new DocRenderedFileDto(content, key.substring(key.lastIndexOf('/') + 1)));
    }

    private static boolean isPdf(String fileName) {
        return fileName != null && fileName.toLowerCase(Locale.ROOT).endsWith(".pdf");
    }

    private static boolean isImage(String fileName) {
        String name = fileName == null ? "" : fileName.toLowerCase(Locale.ROOT);
        return name.endsWith(".png") || name.endsWith(".jpg") || name.endsWith(".jpeg");
    }

    private static String toPdfFileName(String fileName) {
        if (fileName == null) {
            return "null.pdf";
        }
        int dot = fileName.lastIndexOf('.');
        return (dot > 0 ? fileName.substring(0, dot) : fileName) + ".pdf";
    }

    private DocHeader loadHeader(Long docHeaderId) {
        return docHeaderRepository.findActiveById(docHeaderId)
                .orElseThrow(() -> new ValidationException(messageHelper.getMessage("businessMinutes.notFound")));
    }

    /**
     * @param outputFormatOverride {@code null} = theo {@code DOC_TYPE.OUTPUT_FORMAT}; có giá trị thì
     *                             ép định dạng (xem văn bản luôn cần PDF)
     * @param signedSince          {@code null} = khối ký chỉ lấy người khai trên form (bản trình / xem
     *                             trước); có giá trị = thêm người đã ký từ mốc này (xem {@link #rosterByRole})
     */
    private DocRenderedFileDto renderFromTemplate(DocHeader header, String outputFormatOverride, LocalDateTime signedSince) {
        DocTypeConfigDto config = docTypeConfigService.fetch(header.getDocTypeCode());

        if (config.getTemplatePath() == null || config.getTemplatePath().isBlank()) {
            throw new ValidationException(messageHelper.getMessage("docRender.template.notConfigured", config.displayName()));
        }

        String outputFormat = outputFormatOverride != null ? outputFormatOverride : configuredOutputFormat(config);
        String templateEngine = config.getTemplateEngine() != null
                ? config.getTemplateEngine().toUpperCase() : TemplateEngine.DOCX;
        requireTemplateMatchesEngine(config, templateEngine);

        FileStorageService storage = fileStorageManager.getDefault();
        byte[] templateBytes = storage.get(null, config.getTemplatePath());
        if (templateBytes == null) {
            log.error("Mẫu in không tồn tại trên MinIO: {}", config.getTemplatePath());
            throw new IllegalStateException(messageHelper.getMessage("docRender.template.missing", config.displayName()));
        }
        log.info("Template loaded: {} bytes from {}", templateBytes.length, config.getTemplatePath());

        byte[] outputBytes = renderBytes(loadPrintData(header, signedSince), config, templateBytes, templateEngine,
                outputFormat, header.getDocNo() + ".pdf");

        String outputExt = DocOutputFormat.PDF.equals(outputFormat) ? ".pdf" : ".docx";
        return new DocRenderedFileDto(outputBytes, header.getDocNo() + outputExt);
    }

    private static String configuredOutputFormat(DocTypeConfigDto config) {
        return config.getOutputFormat() != null ? config.getOutputFormat().toUpperCase() : DocOutputFormat.DOCX;
    }

    /**
     * Ngữ cảnh tính khối điều kiện {@code if:<biểu thức>} của mẫu docx: thuộc tính DOC_ATTR + DIRECTION + METHOD; với chứng từ
     * khai ACTION_POLICY {@code headerKindInTemplate} (Biên bản lấy mẫu; chứng từ khác giữ ngữ cảnh cũ vì mẫu in chưa rà) cộng thêm {@code INSPECTION_KIND} đọc từ cột DOC_HEADER. Khoá này lưu ở
     * cột đầu chứng từ (STORAGE=HEADER) nên chứng từ đã lưu hầu như không còn bản sao trong DOC_ATTR; thiếu khoá thì bộ đánh
     * giá coi là rỗng và chọn nhầm khối (vd {@code INSPECTION_KIND IN ('', '0')} đúng cả với biên bản loại khác). Xem trước từ
     * form đã có khoá này trong attrs. Cột đầu chứng từ là nguồn đúng nên thắng bản sao cũ trong DOC_ATTR.
     */
    static Map<String, String> templateContext(DocHeader header, Map<String, String> attrMap, boolean headerKindInTemplate) {
        Map<String, String> context = new HashMap<>(attrMap);
        context.put("DIRECTION", header.getDirection());
        context.put("METHOD", header.getMethod());
        if (headerKindInTemplate
                && header.getInspectionKind() != null && !header.getInspectionKind().isBlank()) {
            context.put("INSPECTION_KIND", header.getInspectionKind().trim());
        }
        return context;
    }

    /** Điền dữ liệu vào mẫu theo bộ sinh và định dạng đã chọn. */
    private byte[] renderBytes(PrintData data, DocTypeConfigDto config, byte[] templateBytes, String templateEngine,
                              String outputFormat, String pdfFilename) {
        try {
            if (qualityDocuments != null) {
                Map<String,String> names = new HashMap<>();
                data.signMap().forEach((role, signature) -> {
                    if (SignResult.SIGNED.equals(signature.getSignResult()) && signature.getSignedAt() != null)
                        names.put(role, signature.getSignerName());
                });
                qualityDocuments.preparePrint(config, data.attrMap(), data.gridAttrMap(), names);
            }
            byte[] outputBytes;
            if (TemplateEngine.JASPER.equals(templateEngine)) {
                outputBytes = renderJasper(data, config, templateBytes, outputFormat);
                log.info("Jasper generated: {} bytes, outputFormat={}", outputBytes.length, outputFormat);
            } else {
                outputBytes = renderDocx(data, config, templateBytes, outputFormat, pdfFilename);
            }
            return outputBytes;
        } catch (Exception e) {
            log.error("Failed to generate document", e);
            throw new RuntimeException(messageHelper.getMessage("docRender.render.failed"), e);
        }
    }

    private byte[] renderDocx(PrintData data, DocTypeConfigDto config, byte[] templateBytes,
                              String outputFormat, String pdfFilename) throws Exception {
        byte[] selected = DocxTemplateBlocks.select(templateBytes, templateContext(data.header(), data.attrMap(),
                docTypePolicyService.headerKindInTemplate(data.header().getDocTypeCode(),
                        com.fis.configengine.service.DocConfiguredAccessService.context(data.header(), Map.of()))));
        DocxFillData fill = buildFillData(data, config);
        Map<String, String> richBlocks = new LinkedHashMap<>();
        for (DocTemplateFieldConfigDto field : config.getTemplateFields() == null
                ? List.<DocTemplateFieldConfigDto>of() : config.getTemplateFields()) {
            if (hasTransform(field, "HTML") && field.getGridKey() == null) {
                String marker = "DOC_RICH_" + UUID.randomUUID().toString().replace("-", "");
                String html = data.richContents().getOrDefault(field.getFieldKey(),
                        data.attrMap().getOrDefault(field.getFieldKey(), ""));
                fill.put(field.getPlaceholder(), marker);
                richBlocks.put(marker, html);
            }
        }
        if (richBlocks.isEmpty() && DocOutputFormat.PDF.equals(outputFormat)) {
            return documentGenerator.fillToPdf(selected, fill, pdfFilename);
        }
        byte[] outputBytes = DocxRichTextBlocks.insert(documentGenerator.fillDocx(selected, fill), richBlocks);
        if (DocOutputFormat.PDF.equals(outputFormat)) outputBytes = pdfConverter.toPdf(outputBytes, pdfFilename);
        return outputBytes;
    }

    /**
     * Dữ liệu điền mẫu: đọc từ CSDL (chứng từ đã lưu) hoặc dựng thẳng từ form (chưa lưu / đang sửa).
     * Cùng một dạng nên mọi đường sinh văn bản (DOCX, Jasper) dùng chung.
     */
    private record PrintData(DocHeader header,
                             Map<String, String> attrMap,
                             Map<String, Map<Integer, Map<String, String>>> gridAttrMap,
                             Map<String, DocSignature> signMap,
                             Map<String, String> richContents) {
    }

    private PrintData loadPrintData(DocHeader header, LocalDateTime signedSince) {
        Long docHeaderId = header.getDocHeaderId();
        List<DocAttr> attrs = docAttrRepository.findByDocHeaderId(docHeaderId);
        List<DocGridAttr> gridAttrs = docGridAttrRepository.findByDocHeaderIdOrderByGridKeyAscRowNoAsc(docHeaderId);
        List<DocSignature> signatures = docSignatureRepository
                .findByOwnerTableAndOwnerIdOrderBySignOrderAscIdAsc(DocOwnerTable.DOC_HEADER, docHeaderId);
        Map<String, String> attrMap = toAttrMap(attrs);
        attrMap.putAll(docContentService.getContentsAsText(docHeaderId));
        return new PrintData(header, attrMap, toGridAttrMap(gridAttrs), rosterByRole(signatures, signedSince),
                docContentService.getContents(docHeaderId));
    }

    /**
     * Dựng dữ liệu từ payload form, đúng cách {@code DocHeaderServiceImpl} dựng trước khi lưu: khoá STORAGE=HEADER
     * trong {@code attrs} chép sang cột đầu chứng từ, dòng lưới đánh số từ 1 như {@code DOC_GRID_ATTR.ROW_NO},
     * chữ ký là người khai trên form.
     */
    private PrintData payloadPrintData(DocHeaderDto dto) {
        Map<String, String> attrs = dto.getAttrs() == null ? new LinkedHashMap<>() : new LinkedHashMap<>(dto.getAttrs());
        headerAttrSync.applyToHeader(attrs, dto);
        DocHeader header = docHeaderMapper.toEntity(dto);
        DocWorkflowSupport.applyHeaderAttrs(header, attrs);

        Map<String, Map<Integer, Map<String, String>>> gridAttrMap = payloadGridAttrMap(dto);

        List<DocSignature> signatures = new ArrayList<>();
        if (dto.getSignatures() != null) {
            for (DocSignatureDto signature : dto.getSignatures()) {
                signatures.add(docSignatureMapper.toEntity(signature));
            }
        }
        Map<String, String> richContents = new LinkedHashMap<>();
        for (String key : docContentService.contentKeys(attrs.keySet())) {
            richContents.put(key, DocContentServiceImpl.sanitize(attrs.get(key)));
        }
        attrs.putAll(docContentService.contentsToText(attrs));
        return new PrintData(header, withoutNulls(attrs), gridAttrMap, rosterByRole(signatures, null), richContents);
    }

    /** Dòng lưới từ payload form, đánh số từ 1; bỏ khoá/giá trị null. */
    private static Map<String, Map<Integer, Map<String, String>>> payloadGridAttrMap(DocHeaderDto dto) {
        Map<String, Map<Integer, Map<String, String>>> gridAttrMap = new LinkedHashMap<>();
        if (dto.getGridAttrs() == null) {
            return gridAttrMap;
        }
        dto.getGridAttrs().forEach((gridKey, rows) -> {
            Map<Integer, Map<String, String>> byRow = new LinkedHashMap<>();
            int rowNo = 1;
            for (Map<String, String> row : rows == null ? List.<Map<String, String>>of() : rows) {
                byRow.put(rowNo++, withoutNulls(row));
            }
            gridAttrMap.put(gridKey, byRow);
        });
        return gridAttrMap;
    }

    private static Map<String, String> withoutNulls(Map<String, String> source) {
        Map<String, String> result = new HashMap<>();
        source.forEach((k, v) -> {
            if (k != null && v != null) {
                result.put(k, v);
            }
        });
        return result;
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW, readOnly = true)
    public DocRenderedFileDto previewFromPayload(DocHeaderDto dto) {
        if (dto == null || dto.getDocTypeCode() == null || dto.getDocTypeCode().isBlank()) {
            throw new ValidationException(messageHelper.getMessage("businessMinutes.validation.docTypeCode.required"));
        }
        log.info("Xem trước văn bản từ dữ liệu form: docTypeCode={}, docHeaderId={}", dto.getDocTypeCode(), dto.getDocHeaderId());
        DocTypeConfigDto config = docTypeConfigService.fetch(dto.getDocTypeCode());
        if (config.getTemplatePath() == null || config.getTemplatePath().isBlank()) {
            throw new ValidationException(messageHelper.getMessage("docRender.template.notConfigured", config.displayName()));
        }
        String templateEngine = config.getTemplateEngine() != null
                ? config.getTemplateEngine().toUpperCase() : TemplateEngine.DOCX;
        requireTemplateMatchesEngine(config, templateEngine);

        byte[] templateBytes = fileStorageManager.getDefault().get(null, config.getTemplatePath());
        if (templateBytes == null) {
            log.error("Mẫu in không tồn tại trên MinIO: {}", config.getTemplatePath());
            throw new IllegalStateException(messageHelper.getMessage("docRender.template.missing", config.displayName()));
        }
        // Xem trước nhúng vào trình duyệt nên luôn PDF; số chứng từ tự sinh chưa có thì để trống, không cấp số.
        String pdfFileName = config.getCode() + ".pdf";
        byte[] pdf = renderBytes(payloadPrintData(dto), config, templateBytes, templateEngine, DocOutputFormat.PDF, pdfFileName);
        return new DocRenderedFileDto(pdf, pdfFileName);
    }

    /**
     * Bộ sinh DOCX chỉ đọc tệp Word .docx có khoá ${...}; bộ sinh Jasper chỉ đọc thiết kế .jrxml.
     * Admin chọn bộ sinh lệch với tệp đã gán ở config-field thì báo rõ để sửa cấu hình, thay vì để
     * bộ sinh đọc hỏng tệp rồi trả lỗi chung chung.
     */
    private void requireTemplateMatchesEngine(DocTypeConfigDto config, String templateEngine) {
        String path = config.getTemplatePath().trim().toLowerCase(Locale.ROOT);
        String expectedExt = TemplateEngine.JASPER.equals(templateEngine) ? ".jrxml" : ".docx";
        if (!path.endsWith(expectedExt)) {
            log.warn("Mẫu in {} không khớp bộ sinh {}: {}", config.getCode(), templateEngine, config.getTemplatePath());
            throw new ValidationException(messageHelper.getMessage("docRender.template.engineMismatch",
                    config.displayName(), expectedExt));
        }
    }

    @Override
    public DocRenderResultDto renderAndStore(Long docHeaderId) {
        DocHeader header = loadHeader(docHeaderId);
        if (!isRegenerable(header)) {
            // Lỗi người dùng thao tác sai trạng thái (400), không phải lỗi hệ thống.
            throw new ValidationException(messageHelper.getMessage("docRender.frozen.cannotRegenerate"));
        }
        // Gửi lại sau khi bị Từ chối: bản trình và bản có chữ ký của vòng trước không còn hiệu lực,
        // thay bằng bản trình mới để mỗi vòng chỉ có một bộ văn bản.
        return replaceLinked(docHeaderId, renderFromTemplate(header, null, null), GENERATED_DOCUMENT_LINK_ROLE,
                List.of(GENERATED_DOCUMENT_LINK_ROLE, GENERATED_SIGNED_DOCUMENT_LINK_ROLE));
    }

    /** Lưu bản nội dung mới và giữ nguyên các tệp/chữ ký trước khi sửa trong lịch sử. */
    @Override
    public DocRenderResultDto refreshPendingPreview(Long id) {
        DocHeader header = loadHeader(id);
        if (!Set.of(ApprovalStatus.PENDING, ApprovalStatus.CANCELLED).contains(
                Objects.toString(header.getApprovalStatus(), ""))) {
            throw new ValidationException(messageHelper.getMessage("docRender.frozen.cannotRegenerate"));
        }
        DocRenderedFileDto rendered = renderFromTemplate(header, null, null);
        archivePreviewFiles(header);
        // A signature remains evidence for its original PDF/hash. Never copy it onto the edited PDF.
        // The next signing step uses the new CURRENT_FILE_KEY set by the content service.
        return storeFrozen(id, rendered, GENERATED_DOCUMENT_LINK_ROLE, fileStorageManager.getDefault());
    }

    private void archivePreviewFiles(DocHeader header) {
        Long id = header.getDocHeaderId();
        String current = header.getCurrentFileKey();
        boolean currentLinked = false;
        for (String role : List.of(GENERATED_DOCUMENT_LINK_ROLE, GENERATED_SIGNED_DOCUMENT_LINK_ROLE)) {
            for (DocumentLink link : documentLinkRepository
                    .findByObjectTypeAndObjectIdAndLinkRoleOrderByLinkIdDesc(DOC_HEADER_OBJECT_TYPE, id, role)) {
                currentLinked |= documentFileRepository.findByDocumentId(link.getDocumentId()).stream()
                        .anyMatch(file -> Objects.equals(current, file.getFilePath()));
                link.setLinkRole(role + "_HISTORY");
                documentLinkRepository.save(link);
            }
        }
        // The signing engine stores some signed files only in CURRENT_FILE_KEY, without a document link.
        if (current != null && !current.isBlank() && !currentLinked) {
            Document document = documentRepository.save(Document.builder()
                    .documentName(current.substring(current.lastIndexOf('/') + 1))
                    .documentType(GENERATE_DOCUMENT_TYPE).createdBy(CoreUtils.getUsername())
                    .createdAt(LocalDateTime.now(ZoneIdConstants.ASIA_HO_CHI_MINH)).build());
            documentFileRepository.save(DocumentFile.builder().documentId(document.getDocumentId())
                    .fileName(document.getDocumentName()).filePath(current)
                    .uploadedBy(CoreUtils.getUsername())
                    .uploadedAt(LocalDateTime.now(ZoneIdConstants.ASIA_HO_CHI_MINH)).build());
            documentLinkRepository.save(DocumentLink.builder().objectType(DOC_HEADER_OBJECT_TYPE).objectId(id)
                    .documentId(document.getDocumentId()).linkRole(GENERATED_SIGNED_DOCUMENT_LINK_ROLE + "_HISTORY")
                    .createdBy(CoreUtils.getUsername())
                    .createdAt(LocalDateTime.now(ZoneIdConstants.ASIA_HO_CHI_MINH)).build());
        }
    }

    private DocRenderResultDto replaceLinked(Long docHeaderId, DocRenderedFileDto rendered, String linkRole,
                                             List<String> replacedRoles) {
        FileStorageService storage = fileStorageManager.getDefault();
        List<DocumentLink> oldLinks = new ArrayList<>();
        for (String role : replacedRoles) {
            oldLinks.addAll(documentLinkRepository.findByObjectTypeAndObjectIdAndLinkRoleOrderByLinkIdDesc(
                    DOC_HEADER_OBJECT_TYPE, docHeaderId, role));
        }
        DocRenderResultDto result = storeFrozen(docHeaderId, rendered, linkRole, storage);
        removeFrozen(docHeaderId, oldLinks, storage);
        return result;
    }

    @Override
    public void discardGenerated(Long docHeaderId) {
        List<DocumentLink> links = new ArrayList<>();
        for (String role : List.of(GENERATED_DOCUMENT_LINK_ROLE, GENERATED_SIGNED_DOCUMENT_LINK_ROLE)) {
            links.addAll(documentLinkRepository.findByObjectTypeAndObjectIdAndLinkRoleOrderByLinkIdDesc(
                    DOC_HEADER_OBJECT_TYPE, docHeaderId, role));
        }
        if (!links.isEmpty()) {
            log.info("Bỏ văn bản của vòng trình trong hệ thống trước: docHeaderId={}, số bản={}", docHeaderId, links.size());
            removeFrozen(docHeaderId, links, fileStorageManager.getDefault());
        }
    }

    @Override
    public String currentFileKey(Long docHeaderId, String linkRole) {
        return documentLinkRepository
                .findByObjectTypeAndObjectIdAndLinkRoleOrderByLinkIdDesc(DOC_HEADER_OBJECT_TYPE, docHeaderId, linkRole)
                .stream()
                .findFirst()
                .flatMap(link -> documentFileRepository.findByDocumentId(link.getDocumentId()).stream().findFirst())
                .map(DocumentFile::getFilePath)
                .orElse(null);
    }

    private DocRenderResultDto storeFrozen(Long docHeaderId, DocRenderedFileDto rendered, String linkRole,
                                           FileStorageService storage) {
        byte[] outputBytes = rendered.getContent();
        String outputFilename = rendered.getFileName();
        try (InputStream is = new ByteArrayInputStream(outputBytes)) {
            StoredObject stored = storage.putAutoStream(null, null, GENERATED_DOCS_STORAGE_GROUP, is, outputBytes.length, outputFilename);
            log.info("File uploaded to MinIO: {}", stored.getFullKey());
            // MinIO không nằm trong transaction: transaction bị rollback (gửi duyệt bị chặn sau bước
            // này, bpm-service lỗi...) thì không còn dòng DB nào trỏ tới tệp vừa tải lên — xoá đi.
            onRollback(() -> deleteQuietly(storage, stored.getFullKey()));

            Document document = Document.builder()
                    .documentName(outputFilename)
                    .documentType(GENERATE_DOCUMENT_TYPE)
                    .createdBy(CoreUtils.getUsername())
                    .createdAt(LocalDateTime.now(ZoneIdConstants.ASIA_HO_CHI_MINH))
                    .build();
            document = documentRepository.save(document);

            DocumentFile documentFile = DocumentFile.builder()
                    .documentId(document.getDocumentId())
                    .fileName(outputFilename)
                    .filePath(stored.getFullKey())
                    .fileSize(stored.getSize())
                    .uploadedBy(CoreUtils.getUsername())
                    .uploadedAt(LocalDateTime.now(ZoneIdConstants.ASIA_HO_CHI_MINH))
                    .build();
            documentFile = documentFileRepository.save(documentFile);

            DocumentLink link = DocumentLink.builder()
                    .objectType(DOC_HEADER_OBJECT_TYPE)
                    .objectId(docHeaderId)
                    .documentId(document.getDocumentId())
                    .linkRole(linkRole)
                    .createdBy(CoreUtils.getUsername())
                    .createdAt(LocalDateTime.now(ZoneIdConstants.ASIA_HO_CHI_MINH))
                    .build();

            link = documentLinkRepository.save(link);
            log.info("DocumentLink created: id={}, documentId={}, fileId={}",
                    link.getLinkId(), document.getDocumentId(), documentFile.getFileId());

            return DocRenderResultDto.builder()
                    .documentId(document.getDocumentId())
                    .fileId(documentFile.getFileId())
                    .build();

        } catch (Exception e) {
            log.error("Failed to upload generated file to MinIO", e);
            throw new RuntimeException(messageHelper.getMessage("docRender.store.failed"), e);
        }
    }

    /**
     * Gỡ bản ghi DB ngay (cùng transaction), còn tệp trên MinIO chỉ xoá SAU commit: xoá trước mà
     * transaction rollback thì DB còn dòng trỏ tới tệp đã mất.
     */
    private void removeFrozen(Long docHeaderId, List<DocumentLink> oldLinks, FileStorageService storage) {
        List<String> filePaths = new ArrayList<>();
        for (DocumentLink link : oldLinks) {
            List<DocumentFile> files = documentFileRepository.findByDocumentId(link.getDocumentId());
            files.stream().map(DocumentFile::getFilePath).filter(Objects::nonNull).forEach(filePaths::add);
            documentFileRepository.deleteAll(files);
            documentLinkRepository.delete(link);
            documentRepository.deleteById(link.getDocumentId());
            log.info("Thay văn bản đã đóng băng cũ: docHeaderId={}, documentId={}", docHeaderId, link.getDocumentId());
        }
        if (!filePaths.isEmpty()) {
            onCommit(() -> filePaths.forEach(path -> deleteQuietly(storage, path)));
        }
    }

    private void deleteQuietly(FileStorageService storage, String path) {
        try {
            storage.delete(null, path, null);
        } catch (Exception e) {
            // Tệp mồ côi trên MinIO không làm sai nghiệp vụ; bản ghi DB mới là nguồn tra cứu.
            log.warn("Không xoá được văn bản trên MinIO: {}", path, e);
        }
    }

    /** Chạy sau khi transaction hiện tại commit; không ở trong transaction thì chạy ngay. */
    private static void onCommit(Runnable action) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            action.run();
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                action.run();
            }
        });
    }

    /** Chạy khi transaction hiện tại rollback; không ở trong transaction thì không có gì để hoàn tác. */
    private static void onRollback(Runnable action) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status == STATUS_ROLLED_BACK) {
                    action.run();
                }
            }
        });
    }

    @Override
    public DocxFillData buildFillData(Long docHeaderId, DocTypeConfigDto config) {
        return buildFillData(docHeaderId, config, null);
    }

    /**
     * @param signedSince {@code null} = bản trình / xem trước: chỉ khối ký khai trên form; có giá trị
     *                    = thêm người đã ký từ mốc này (xem {@link #rosterByRole})
     */
    private DocxFillData buildFillData(Long docHeaderId, DocTypeConfigDto config, LocalDateTime signedSince) {
        log.debug("Building DocxFillData for docHeaderId={}", docHeaderId);
        DocHeader header = docHeaderRepository.findActiveById(docHeaderId)
                .orElseThrow(() -> new RuntimeException("DocHeader not found: " + docHeaderId));
        return buildFillData(loadPrintData(header, signedSince), config);
    }

    private DocxFillData buildFillData(PrintData printData, DocTypeConfigDto config) {
        DocxFillData data = DocxFillData.create();
        DocHeader header = printData.header();
        Map<String, String> attrMap = printData.attrMap();
        Map<String, Map<Integer, Map<String, String>>> gridAttrMap = printData.gridAttrMap();
        Map<String, DocSignature> signMap = printData.signMap();
        DocOptionLabelResolver.Session optionLabels = optionLabelResolver.open(config.getCode());

        List<DocTemplateFieldConfigDto> templateFields = config.getTemplateFields();
        if (templateFields == null || templateFields.isEmpty()) {
            log.warn("Khong co templateFields trong config cua {}", config.getCode());
            return data;
        }

        Map<String, List<DocTemplateFieldConfigDto>> gridFields = templateFields.stream()
                .filter(f -> f.getGridKey() != null && !f.getGridKey().isBlank())
                .collect(Collectors.groupingBy(DocTemplateFieldConfigDto::getGridKey));

        List<DocTemplateFieldConfigDto> nonGridFields = templateFields.stream()
                .filter(f -> f.getGridKey() == null || f.getGridKey().isBlank())
                .toList();

        for (DocTemplateFieldConfigDto tf : nonGridFields) {
            String rawValue = withOptionLabel(optionLabels, tf, resolveFieldValue(tf, header, attrMap, signMap), attrMap, null);
            String finalValue = applyTransform(rawValue, tf);
            data.put(tf.getPlaceholder(), finalValue);
        }

        for (Map.Entry<String, List<DocTemplateFieldConfigDto>> gridEntry : gridFields.entrySet()) {
            String gridKey = gridEntry.getKey();
            Map<Integer, Map<String, String>> rowsMap = gridAttrMap.get(gridKey);
            List<DocTemplateFieldConfigDto> fieldsInGrid = putJoinedAndKeepRepeating(
                    gridEntry.getValue(), rowsMap, optionLabels, attrMap, data::put);
            if (fieldsInGrid.isEmpty()) {
                continue;
            }
            // Khai lưới cả khi không có dòng: mỗi bảng trong mẫu nhân dòng theo đúng lưới của nó (in được
            // nhiều lưới), lưới rỗng thì bảng để trống thay vì in nguyên ${...}.
            data.declareGrid(gridKey, fieldsInGrid.stream().map(DocTemplateFieldConfigDto::getPlaceholder).toList());
            addGridRows(data, gridKey, fieldsInGrid, rowsMap, optionLabels, attrMap);
        }

        log.debug("DocxFillData built: {} placeholders, {} rows", data.getPlaceholders().size(), data.getRows().size());
        return data;
    }

    /** Nhân dòng lưới theo thứ tự ROW_NO; lưới không có dòng thì bảng trong mẫu để trống (đã khai lưới ở caller). */
    private void addGridRows(DocxFillData data, String gridKey, List<DocTemplateFieldConfigDto> fieldsInGrid,
                             Map<Integer, Map<String, String>> rowsMap,
                             DocOptionLabelResolver.Session optionLabels, Map<String, String> attrMap) {
        if (rowsMap == null || rowsMap.isEmpty()) {
            log.debug("Luoi {} khong co dong nao", gridKey);
            return;
        }
        List<Integer> rowNos = new ArrayList<>(rowsMap.keySet());
        Collections.sort(rowNos);
        for (Integer rowNo : rowNos) {
            Map<String, String> rowData = rowsMap.get(rowNo);
            Map<String, String> rowPlaceholders = new LinkedHashMap<>();
            for (DocTemplateFieldConfigDto tf : fieldsInGrid) {
                rowPlaceholders.put(tf.getPlaceholder(), resolveGridCellValue(optionLabels, tf, rowNo, rowData, attrMap));
            }
            data.addGridRow(gridKey, rowPlaceholders);
        }
    }

    /**
     * Dòng {@code JOIN} của lưới → ghi giá trị đã ghép thành placeholder đầu văn bản qua {@code sink}; trả các dòng còn
     * lại (nhân dòng như cũ). Lưới chỉ có dòng JOIN → danh sách rỗng, không khai lưới để bảng trong mẫu không bị coi là
     * bảng lặp của nó.
     */
    private List<DocTemplateFieldConfigDto> putJoinedAndKeepRepeating(List<DocTemplateFieldConfigDto> fieldsInGrid,
                                                                      Map<Integer, Map<String, String>> rowsMap,
                                                                      DocOptionLabelResolver.Session optionLabels,
                                                                      Map<String, String> attrMap,
                                                                      java.util.function.BiConsumer<String, String> sink) {
        List<DocTemplateFieldConfigDto> repeating = new ArrayList<>();
        for (DocTemplateFieldConfigDto tf : fieldsInGrid) {
            if (DocTemplateGridJoin.isJoin(tf)) {
                sink.accept(tf.getPlaceholder(), DocTemplateGridJoin.join(tf, fieldsInGrid, rowsMap,
                        (f, rowNo, rowData) -> resolveGridCellValue(optionLabels, f, rowNo, rowData, attrMap)));
            } else {
                repeating.add(tf);
            }
        }
        return repeating;
    }

    /** Giá trị đã áp nhãn/biến đổi của một ô trong dòng lưới {@code rowNo}. */
    private String resolveGridCellValue(DocOptionLabelResolver.Session optionLabels, DocTemplateFieldConfigDto tf,
                                        Integer rowNo, Map<String, String> rowData, Map<String, String> attrMap) {
        String rawValue = null;
        if (TemplateFieldSourceKind.ATTR.equals(tf.getSourceKind())
                || TemplateFieldSourceKind.GRID_ATTR.equals(tf.getSourceKind())) {
            rawValue = rowData.get(tf.getFieldKey());
        }
        if (TemplateFieldTransform.ROW_INDEX.equals(tf.getTransform())) {
            rawValue = String.valueOf(rowNo);
        }
        rawValue = withOptionLabel(optionLabels, tf, rawValue, attrMap, rowData);
        return applyTransform(rawValue, tf);
    }

    /**
     * Ô người dùng để trống vẫn có dòng DOC_ATTR với VALUE NULL (Oracle lưu '' thành NULL). Bỏ các
     * dòng đó để ô trống in ra {@code DEFAULT_TEXT} như chưa nhập, thay vì làm hỏng cả văn bản.
     */
    private static Map<String, String> toAttrMap(List<DocAttr> attrs) {
        Map<String, String> result = new HashMap<>();
        for (DocAttr a : attrs) {
            if (a.getFieldKey() != null && a.getValue() != null) {
                result.putIfAbsent(a.getFieldKey(), a.getValue());
            }
        }
        return result;
    }

    /** Như {@link #toAttrMap}, theo lưới → số dòng → khoá; ô trống trong dòng lưới cũng bỏ qua. */
    private static Map<String, Map<Integer, Map<String, String>>> toGridAttrMap(List<DocGridAttr> gridAttrs) {
        Map<String, Map<Integer, Map<String, String>>> result = new LinkedHashMap<>();
        for (DocGridAttr g : gridAttrs) {
            if (g.getGridKey() == null || g.getRowNo() == null || g.getFieldKey() == null) {
                continue;
            }
            Map<String, String> row = result
                    .computeIfAbsent(g.getGridKey(), k -> new HashMap<>())
                    .computeIfAbsent(g.getRowNo(), k -> new HashMap<>());
            if (g.getValue() != null) {
                row.putIfAbsent(g.getFieldKey(), g.getValue());
            }
        }
        return result;
    }

    /**
     * Khối ký theo vai trò.
     * <ul>
     *   <li>Bản trình / xem trước ({@code signedSince=null}): chỉ khối ký khai trên form. Văn bản
     *       sinh khi chưa ai trong vòng hiện tại ký, nên dòng đã mang kết quả ký ({@code SIGN_RESULT}
     *       có giá trị) là của vòng trình trước — bỏ qua, không để tên người đã từ chối lọt vào bản
     *       trình mới.</li>
     *   <li>Bản có chữ ký ({@code signedSince} = lúc gửi duyệt vòng này): thêm người đã ký
     *       ({@code SIGNED}) có thời điểm ký từ mốc đó. Dòng {@code SIGNED} cũ hơn là của vòng trước
     *       (vai đó chưa ký lại) — bỏ qua.</li>
     * </ul>
     */
    private static Map<String, DocSignature> rosterByRole(List<DocSignature> signatures, LocalDateTime signedSince) {
        return signatures.stream()
                .filter(s -> s.getSignRole() != null)
                .filter(s -> s.getSignResult() == null || s.getSignResult().isBlank()
                        || (signedSince != null && SignResult.SIGNED.equals(s.getSignResult())
                            && s.getSignedAt() != null && !s.getSignedAt().isBefore(signedSince)))
                .collect(Collectors.toMap(DocSignature::getSignRole, s -> s, (a, b) -> a));
    }

    /**
     * Sinh văn bản từ mẫu {@code .jrxml} (DOC_TYPE.TEMPLATE_ENGINE=JASPER).
     */
    private byte[] renderJasper(PrintData printData, DocTypeConfigDto config,
                                byte[] templateBytes, String outputFormat) throws JRException {
        JasperReport compiled = JasperCompileManager.compileReport(new ByteArrayInputStream(templateBytes));

        DocHeader header = printData.header();
        Map<String, String> attrMap = printData.attrMap();
        Map<String, Map<Integer, Map<String, String>>> gridAttrMap = printData.gridAttrMap();
        Map<String, DocSignature> signMap = printData.signMap();
        DocOptionLabelResolver.Session optionLabels = optionLabelResolver.open(config.getCode());

        List<DocTemplateFieldConfigDto> templateFields = config.getTemplateFields() == null
                ? List.of() : config.getTemplateFields();

        Map<String, Object> parameters = new HashMap<>();
        for (DocTemplateFieldConfigDto tf : templateFields) {
            if (tf.getGridKey() != null && !tf.getGridKey().isBlank()) {
                continue;
            }
            String rawValue = withOptionLabel(optionLabels, tf, resolveFieldValue(tf, header, attrMap, signMap), attrMap, null);
            parameters.put(jasperName(tf.getPlaceholder()), applyTransform(rawValue, tf));
        }

        Map<String, List<DocTemplateFieldConfigDto>> gridFields = templateFields.stream()
                .filter(f -> f.getGridKey() != null && !f.getGridKey().isBlank())
                .collect(Collectors.groupingBy(DocTemplateFieldConfigDto::getGridKey));

        JRDataSource mainDataSource = new JREmptyDataSource(1);
        boolean firstGrid = true;
        for (Map.Entry<String, List<DocTemplateFieldConfigDto>> gridEntry : gridFields.entrySet()) {
            Map<Integer, Map<String, String>> rowsMap = gridAttrMap.getOrDefault(gridEntry.getKey(), Map.of());
            List<DocTemplateFieldConfigDto> repeating = putJoinedAndKeepRepeating(gridEntry.getValue(), rowsMap,
                    optionLabels, attrMap, (placeholder, value) -> parameters.put(jasperName(placeholder), value));
            if (repeating.isEmpty() || DocTemplateGridJoin.onlyFeedsJoin(gridEntry.getValue())) {
                continue;
            }
            JRDataSource ds = buildJasperGridDataSource(repeating, rowsMap, optionLabels, attrMap);
            if (firstGrid) {
                mainDataSource = ds;
                firstGrid = false;
            } else {
                parameters.put(JASPER_GRID_PARAM_PREFIX + gridEntry.getKey(), ds);
            }
        }

        JasperPrint print = JasperFillManager.fillReport(compiled, parameters, mainDataSource);

        if (DocOutputFormat.PDF.equals(outputFormat)) {
            return JasperExportManager.exportReportToPdf(print);
        }
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        JRDocxExporter exporter = new JRDocxExporter();
        exporter.setExporterInput(new SimpleExporterInput(print));
        exporter.setExporterOutput(new SimpleOutputStreamExporterOutput(baos));
        exporter.exportReport();
        return baos.toByteArray();
    }

    private JRDataSource buildJasperGridDataSource(List<DocTemplateFieldConfigDto> fieldsInGrid,
                                                    Map<Integer, Map<String, String>> rowsMap,
                                                    DocOptionLabelResolver.Session optionLabels,
                                                    Map<String, String> attrMap) {
        List<Integer> rowNos = new ArrayList<>(rowsMap.keySet());
        Collections.sort(rowNos);

        List<Map<String, ?>> rows = new ArrayList<>();
        for (Integer rowNo : rowNos) {
            Map<String, String> rowData = rowsMap.get(rowNo);
            Map<String, Object> rowValues = new LinkedHashMap<>();
            for (DocTemplateFieldConfigDto tf : fieldsInGrid) {
                rowValues.put(jasperName(tf.getPlaceholder()), resolveGridCellValue(optionLabels, tf, rowNo, rowData, attrMap));
            }
            rows.add(rowValues);
        }
        return new JRMapCollectionDataSource(rows);
    }

    /**
     * Tên tham số/field trong .jrxml ứng với một dòng {@code DOC_TEMPLATE_FIELD}. PLACEHOLDER khai
     * theo cú pháp mẫu Word ({@code ${SO_BIEN_BAN}}) nhưng Jasper không tham chiếu được tên chứa
     * {@code ${}} ({@code $P{${SO_BIEN_BAN}}} bị cắt ở dấu {@code }} đầu tiên), nên bỏ vỏ đi: cùng một
     * cấu hình ánh xạ dùng được cho cả hai bộ sinh, mẫu Jasper viết {@code $P{SO_BIEN_BAN}}.
     */
    static String jasperName(String placeholder) {
        String name = placeholder == null ? "" : placeholder.trim();
        if (name.startsWith("${") && name.endsWith("}")) {
            name = name.substring(2, name.length() - 1).trim();
        }
        return name;
    }

    /** Biến đổi có tên {@code name} (một mình hoặc ghép: {@code OPTION_LABEL+UPPER}) — chuỗi biến đổi tách theo {@code +}. */
    private static boolean hasTransform(DocTemplateFieldConfigDto tf, String name) {
        String transform = tf.getTransform();
        if (transform == null || transform.isBlank()) {
            return false;
        }
        for (String step : transform.split("\\" + TemplateFieldTransform.COMBINE_SEPARATOR)) {
            if (name.equals(step.trim())) {
                return true;
            }
        }
        return false;
    }

    /**
     * {@code OPTION_LABEL}: đổi mã/ID của ô chọn thành nhãn trước khi áp các biến đổi còn lại. Tham số của câu SQL nguồn
     * lấy từ trường của chứng từ; ô trong lưới thì dòng đó đè lên (ô Lô kho theo Ngăn kho cùng dòng).
     *
     * @param rowData dữ liệu dòng lưới, {@code null} với ô ở vùng đầu form
     */
    private static String withOptionLabel(DocOptionLabelResolver.Session optionLabels, DocTemplateFieldConfigDto tf,
                                          String value, Map<String, String> attrMap, Map<String, String> rowData) {
        String lookupKey = null;
        if (tf.getTransform() != null) {
            for (String step : tf.getTransform().split("\\" + TemplateFieldTransform.COMBINE_SEPARATOR)) {
                String lookup = step.trim();
                if (OPTION_LABEL_LOOKUP.matcher(lookup).matches()) {
                    lookupKey = lookup.substring("OPTION_LABEL(".length(), lookup.length() - 1);
                    break;
                }
            }
        }
        if (lookupKey == null && !hasTransform(tf, TemplateFieldTransform.OPTION_LABEL)) {
            return value;
        }
        Map<String, String> params = new HashMap<>(attrMap);
        if (rowData != null) {
            params.putAll(rowData);
        }
        if (lookupKey != null) {
            // A dictionary key supplies the SQL/API/AP_DOMAIN lookup; no business SQL belongs in the renderer.
            params.put("OPTION_VALUE", value);
            return optionLabels.label(lookupKey, null, value, params);
        }
        return optionLabels.label(tf.getFieldKey(), tf.getGridKey(), value, params);
    }

    private String resolveFieldValue(DocTemplateFieldConfigDto tf, DocHeader header,
                                     Map<String, String> attrMap, Map<String, DocSignature> signMap) {
        String sourceKind = tf.getSourceKind();
        String fieldKey = tf.getFieldKey();
        if (fieldKey == null || fieldKey.isBlank()) {
            return tf.getDefaultText();
        }
        try {
            return switch (sourceKind) {
                case TemplateFieldSourceKind.HEADER -> getHeaderFieldValue(header, fieldKey);
                // DEFAULT_TEXT is presentation fallback, not a source ID to send into lookup SQL.
                case TemplateFieldSourceKind.ATTR -> attrMap.get(fieldKey);
                case TemplateFieldSourceKind.SIGNATURE -> {
                    // Role alone keeps the established signer-name mapping. A position must come
                    // from that same signature snapshot, including delegated/deputy signers.
                    boolean position = fieldKey.endsWith(".POSITION");
                    String role = position ? fieldKey.substring(0, fieldKey.length() - ".POSITION".length()) : fieldKey;
                    DocSignature sig = signMap.get(role);
                    if (sig == null) {
                        yield null;
                    }
                    yield position ? sig.getPosition() : sig.getSignerName();
                }
                case TemplateFieldSourceKind.SYSTEM -> getSystemValue(fieldKey);
                default -> {
                    log.warn("Unknown sourceKind: {}", sourceKind);
                    yield tf.getDefaultText();
                }
            };
        } catch (Exception e) {
            log.error("Error resolving field {} from {}", fieldKey, sourceKind, e);
            return tf.getDefaultText();
        }
    }

    private String getHeaderFieldValue(DocHeader header, String columnName) {
        try {
            String propertyName = java.util.Arrays.stream(DocHeader.class.getDeclaredFields())
                    .filter(field -> field.isAnnotationPresent(jakarta.persistence.Column.class)
                            && columnName.equals(field.getAnnotation(jakarta.persistence.Column.class).name()))
                    .map(java.lang.reflect.Field::getName).findFirst().orElse(null);
            String getterName = "get" + (propertyName == null ? toCamelCase(columnName)
                    : Character.toUpperCase(propertyName.charAt(0)) + propertyName.substring(1));
            java.lang.reflect.Method getter = DocHeader.class.getMethod(getterName);
            Object val = getter.invoke(header);
            if (val == null) return null;
            // Trả ISO thô (String.valueOf dùng LocalDate/LocalDateTime#toString), KHÔNG tự format dd/MM/yyyy
            // ở đây — applyTransform() là nơi DUY NHẤT quyết định hiển thị cuối cùng, vì formatPattern/
            // transform=DATE_VI đều parse giá trị theo ISO. Format sẵn ở đây từng làm 2 chỗ đó parse ISO
            // thất bại âm thầm (dd/MM/yyyy không phải ISO), trả nguyên giá trị sai định dạng.
            return String.valueOf(val);
        } catch (Exception e) {
            log.error("Cannot get header field: {}", columnName, e);
            return null;
        }
    }

    private String getSystemValue(String key) {
        // ISO thô, cùng lý do như getHeaderFieldValue() — applyTransform() mới quyết định hiển thị cuối cùng.
        return switch (key) {
            case TemplateFieldSystemKey.CURRENT_DATE -> java.time.LocalDate.now(ZoneIdConstants.ASIA_HO_CHI_MINH).toString();
            case TemplateFieldSystemKey.CURRENT_DATETIME -> LocalDateTime.now(ZoneIdConstants.ASIA_HO_CHI_MINH).toString();
            case TemplateFieldSystemKey.CURRENT_USER -> userDirectory.displayName(userDirectory.currentUsername());
            default -> {
                log.warn("Unknown SYSTEM key: {}", key);
                yield null;
            }
        };
    }

    /** Một bước của TRANSFORM (đã trim): MARK:&lt;giá trị&gt; đánh dấu khi bằng, còn lại đổi chữ/số/ngày; bước lạ giữ nguyên. */
    private String applyTransformStep(String value, String step) {
        if (step.startsWith(TemplateFieldTransform.MARK_PREFIX)) {
            return markIfEquals(value, step.substring(TemplateFieldTransform.MARK_PREFIX.length()));
        }
        return switch (step) {
            case TemplateFieldTransform.UPPER -> value.toUpperCase();
            case TemplateFieldTransform.LOWER -> value.toLowerCase();
            case TemplateFieldTransform.NUMBER_TO_WORDS -> convertNumberToWords(value);
            case "NUMBER_TO_TEXT" -> convertQuantityToWords(value);
            case TemplateFieldTransform.DATE_VI -> convertDateToVietnamese(value);
            case TemplateFieldTransform.OPTION_LABEL -> value;
            default -> {
                log.debug("Unhandled transform: {}", step);
                yield value;
            }
        };
    }

    private String applyTransform(String value, DocTemplateFieldConfigDto tf) {
        if (value == null || value.isBlank()) {
            return tf.getDefaultText() != null ? tf.getDefaultText() : "";
        }
        String result = value;
        boolean hasFormatPattern = tf.getFormatPattern() != null && !tf.getFormatPattern().isBlank();
        if (hasFormatPattern) {
            result = applyFormatPattern(result, tf.getFormatPattern());
        }
        String transform = tf.getTransform();
        if (transform != null && !transform.isBlank()) {
            // Ghép bằng "+", áp từ trái sang phải. OPTION_LABEL đã xử lý trước (withOptionLabel) nên ở đây giữ nguyên.
            boolean valueStep = false;
            for (String step : transform.split("\\" + TemplateFieldTransform.COMBINE_SEPARATOR)) {
                if (DocTemplateGridJoin.isJoinStep(step)) {
                    continue; // ghép dòng lưới làm ở DocTemplateGridJoin; mỗi ô vẫn áp các bước còn lại
                }
                valueStep = true;
                result = applyTransformStep(result, step.trim());
            }
            if (valueStep) {
                return result;
            }
        }
        // Không formatPattern, không transform (hoặc chỉ có JOIN): field HEADER/SYSTEM giờ trả ISO thô (xem getHeaderFieldValue/
        // getSystemValue) — mặc định hiển thị dd/MM/yyyy thay vì in thẳng chuỗi ISO ra văn bản. Field không
        // phải ngày (vd tên người, số lượng) parse ISO thất bại, trả nguyên giá trị, không ảnh hưởng.
        return hasFormatPattern ? result : formatIsoDateIfApplicable(result);
    }

    /** {@code MARK:<expected>}: "X" khi giá trị ô bằng {@code expected} (bỏ khoảng trắng thừa, không phân biệt hoa thường), ngược lại rỗng. */
    private static String markIfEquals(String value, String expected) {
        return value.trim().equalsIgnoreCase(expected.trim()) ? TemplateFieldTransform.MARK_SYMBOL : "";
    }

    private String formatIsoDateIfApplicable(String value) {
        try {
            return java.time.LocalDate.parse(value).format(DATE_FORMATTER);
        } catch (Exception ignored) {
            // Không phải ngày ISO — thử ngày giờ
        }
        try {
            return LocalDateTime.parse(value).format(DATETIME_FORMATTER);
        } catch (Exception ignored) {
            // Không phải ngày giờ ISO — giữ nguyên giá trị
        }
        return value;
    }

    /**
     * Số theo pattern ({@code #,##0.00}) nhưng ký tự nhóm/thập phân cố định kiểu vi-VN (1.234,50) — không phụ thuộc
     * locale JVM của container. DecimalFormat không thread-safe nên tạo mới mỗi lần; symbols được clone khi truyền vào.
     */
    static String formatNumber(String pattern, java.math.BigDecimal num) {
        return new java.text.DecimalFormat(pattern, NUMBER_SYMBOLS_VI).format(num);
    }

    private String applyFormatPattern(String value, String pattern) {
        try {
            return LocalDateTime.parse(value).format(DateTimeFormatter.ofPattern(pattern));
        } catch (Exception ignored) {
            // Not an ISO date-time; try a date or numeric value below.
        }
        try {
            java.time.LocalDate date = java.time.LocalDate.parse(value);
            return date.format(DateTimeFormatter.ofPattern(pattern));
        } catch (Exception ignored) {
            // Không phải ngày — thử định dạng số
        }
        try {
            java.math.BigDecimal num = new java.math.BigDecimal(value);
            return formatNumber(pattern, num);
        } catch (Exception ignored) {
            // Không phải số — giữ nguyên giá trị
        }
        return value;
    }

    /** Đọc số tiền bằng chữ (DOC_TEMPLATE_FIELD.TRANSFORM=NUMBER_TO_WORDS, xem thiet-ke-database.md §8). */
    private String convertNumberToWords(String value) {
        try {
            BigDecimal amount = new BigDecimal(value.replaceAll("[,\\s]", ""));
            boolean negative = amount.signum() < 0;
            long integerPart = amount.abs().setScale(0, RoundingMode.DOWN).longValueExact();
            String words = integerPart == 0 ? VIETNAMESE_DIGIT_WORDS.get(0) : readIntegerAsWords(integerPart);
            String result = Character.toUpperCase(words.charAt(0)) + words.substring(1) + " đồng";
            return negative ? "Âm " + Character.toLowerCase(result.charAt(0)) + result.substring(1) : result;
        } catch (Exception e) {
            log.error("Khong the chuyen so thanh chu: {}", value, e);
            return value;
        }
    }

    /** Quantities retain their fractional part and get their unit from the template. */
    private String convertQuantityToWords(String value) {
        try {
            BigDecimal quantity = new BigDecimal(value.trim()).stripTrailingZeros();
            String[] parts = quantity.abs().toPlainString().split("\\.");
            long integer = new BigDecimal(parts[0]).longValueExact();
            String words = integer == 0 ? VIETNAMESE_DIGIT_WORDS.get(0) : readIntegerAsWords(integer);
            if (parts.length == 2) {
                words += " phẩy " + parts[1].chars().mapToObj(c -> VIETNAMESE_DIGIT_WORDS.get(c - '0'))
                        .collect(Collectors.joining(" "));
            }
            if (quantity.signum() < 0) words = "âm " + words;
            return Character.toUpperCase(words.charAt(0)) + words.substring(1);
        } catch (NumberFormatException | ArithmeticException e) {
            log.warn("Không đọc được số lượng bằng chữ: {}", value);
            return value;
        }
    }

    private String readIntegerAsWords(long number) {
        List<Integer> groups = new ArrayList<>();
        long n = number;
        do {
            groups.add((int) (n % 1000));
            n /= 1000;
        } while (n > 0);

        StringBuilder sb = new StringBuilder();
        boolean started = false;
        for (int i = groups.size() - 1; i >= 0; i--) {
            int group = groups.get(i);
            if (group == 0) {
                continue;
            }
            sb.append(readGroupOfThree(group, started));
            sb.append(i < VIETNAMESE_NUMBER_UNIT_GROUPS.size() ? VIETNAMESE_NUMBER_UNIT_GROUPS.get(i) : "");
            sb.append(" ");
            started = true;
        }
        return sb.toString().trim().replaceAll("\\s+", " ");
    }

    /** @param padHundred true nếu nhóm này không phải nhóm 3 số có nghĩa đầu tiên (cần "không trăm" để giữ hàng số). */
    private String readGroupOfThree(int number, boolean padHundred) {
        int hundred = number / 100;
        int remainder = number % 100;
        int tens = remainder / 10;
        int unit = remainder % 10;

        StringBuilder sb = new StringBuilder();
        if (hundred > 0) {
            sb.append(VIETNAMESE_DIGIT_WORDS.get(hundred)).append(" trăm ");
        } else if (padHundred) {
            sb.append("không trăm ");
        }
        sb.append(readTensAndUnit(tens, unit, hundred > 0 || padHundred));
        return sb.toString().trim();
    }

    /** Hai số cuối của nhóm 3 số; {@code afterHundred} = đã đọc hàng trăm ⇒ "linh" khi hàng chục bằng 0. */
    private static String readTensAndUnit(int tens, int unit, boolean afterHundred) {
        if (tens == 0) {
            if (unit == 0) {
                return "";
            }
            return (afterHundred ? "linh " : "") + (unit == 5 ? "năm" : VIETNAMESE_DIGIT_WORDS.get(unit));
        }
        String tensWord = tens == 1 ? "mười" : VIETNAMESE_DIGIT_WORDS.get(tens) + " mươi";
        String unitWord = readUnitAfterTens(tens, unit);
        return unitWord.isEmpty() ? tensWord : tensWord + " " + unitWord;
    }

    /** Hàng đơn vị sau hàng chục: 1 = "một" sau "mười", "mốt" sau "mươi"; 5 = "lăm". */
    private static String readUnitAfterTens(int tens, int unit) {
        return switch (unit) {
            case 0 -> "";
            case 5 -> "lăm";
            case 1 -> tens == 1 ? "một" : "mốt";
            default -> VIETNAMESE_DIGIT_WORDS.get(unit);
        };
    }

    private String convertDateToVietnamese(String value) {
        try {
            java.time.LocalDate date = java.time.LocalDate.parse(value);
            return String.format(VIETNAMESE_DATE_FORMAT,
                    date.getDayOfMonth(), date.getMonthValue(), date.getYear());
        } catch (Exception e) {
            log.error("Cannot parse date: {}", value, e);
            return value;
        }
    }

    private String toCamelCase(String snakeCase) {
        StringBuilder sb = new StringBuilder();
        boolean nextUpper = true;
        for (char c : snakeCase.toCharArray()) {
            if (c == '_') {
                nextUpper = true;
            } else {
                sb.append(nextUpper ? Character.toUpperCase(c) : Character.toLowerCase(c));
                nextUpper = false;
            }
        }
        return sb.toString();
    }
}
