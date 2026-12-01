package com.fis.configengine.controller;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fis.configengine.model.request.TestHubCustomerRequest;
import com.fis.core.http.ResponseBuilder;
import com.fis.file.document.DocumentGenerator;
import com.fis.file.document.model.DocxFillData;
import com.fis.integration.exception.IntegrationException;
import com.fis.integration.model.request.EndpointDto;
import com.fis.integration.service.EndpointConfigService;
import com.fis.integration.service.IntegrationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.docx4j.openpackaging.exceptions.Docx4JException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Hub test cấu hình tích hợp qua thư viện fis-integration, gọi tới mock Mountebank
 * (địa chỉ lấy từ cấu hình {@code test-hub.mountebank-base-url}). Tự seed 2 endpoint config rồi gọi thử POST (nhiều trường
 * request/response) và GET (nhiều trường response).
 *
 * @author system
 * @since 2026-07-22
 */
@Slf4j
@RestController
@RequiredArgsConstructor
@RequestMapping("/test-hub")
@Tag(name = "TestHubController", description = "Test cấu hình tích hợp fis-integration ↔ Mountebank")
public class TestHubController {

    private static final String CODE_CREATE = "MB_CUSTOMER_CREATE";
    private static final String CODE_GET = "MB_CUSTOMER_GET";

    private final IntegrationService integrationService;
    private final EndpointConfigService endpointConfigService;
    private final DocumentGenerator documentGenerator;
    private final ObjectMapper objectMapper;

    /** Địa chỉ Mountebank; để trống thì /seed-config từ chối chạy (không còn IP cứng trong code). */
    @Value("${test-hub.mountebank-base-url:}")
    private String mbBaseUrl;

    @PostMapping("/seed-config")
    @Operation(summary = "Tạo/đảm bảo 2 endpoint config trỏ tới Mountebank (idempotent)")
    public ResponseEntity<Object> seedConfig() {
        if (!StringUtils.hasText(mbBaseUrl)) {
            throw new IllegalStateException("Chưa cấu hình test-hub.mountebank-base-url");
        }
        List<String> result = List.of(
                ensureEndpoint(buildCreateConfig()),
                ensureEndpoint(buildGetConfig()));
        return ResponseBuilder.ok(result);
    }

    @PostMapping("/customer")
    @Operation(summary = "Gọi POST tạo khách hàng qua fis-integration (nhiều trường)")
    public ResponseEntity<Object> createCustomer(@RequestBody TestHubCustomerRequest req) {
        Map<String, Object> input = new HashMap<>();
        input.put("code", req.getCode());
        input.put("name", req.getName());
        input.put("dob", req.getDob());
        input.put("gender", req.getGender());
        input.put("email", req.getEmail());
        input.put("phone", req.getPhone());
        input.put("idNo", req.getIdNo());
        input.put("accountType", req.getAccountType());
        input.put("balance", req.getBalance());
        input.put("currency", req.getCurrency());
        return ResponseBuilder.ok(integrationService.execute(CODE_CREATE, input));
    }

    @GetMapping("/customer/{id}")
    @Operation(summary = "Gọi GET thông tin khách hàng qua fis-integration (nhiều trường)")
    public ResponseEntity<Object> getCustomer(@PathVariable Long id) {
        return ResponseBuilder.ok(integrationService.execute(CODE_GET, Map.of("id", id)));
    }

    @GetMapping("/configs")
    @Operation(summary = "Xem danh sách endpoint config để đối chiếu")
    public ResponseEntity<Object> listConfigs() {
        return ResponseBuilder.ok(endpointConfigService.list(0, 50));
    }

    // region Document generation (fis-file DocumentGenerator)

    @PostMapping(value = "/doc/docx", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Fill template .docx rồi trả về .docx (test DocumentGenerator.fillDocx)")
    public ResponseEntity<byte[]> fillDocx(
            @Parameter(description = "Template .docx", required = true)
            @RequestPart("file") MultipartFile template,
            @Parameter(description = "JSON: {\"placeholders\":{...},\"rows\":[{...}]}")
            @RequestPart(value = "data", required = false) String dataJson) throws IOException, Docx4JException {
        byte[] docx = documentGenerator.fillDocx(template.getBytes(), parsePayload(dataJson));
        String name = baseName(template.getOriginalFilename()) + "-filled.docx";
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, attachment(name))
                .contentType(MediaType.parseMediaType(
                        "application/vnd.openxmlformats-officedocument.wordprocessingml.document"))
                .body(docx);
    }

    @PostMapping(value = "/doc/pdf", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Fill template .docx rồi convert PDF (test DocumentGenerator.fillToPdf)")
    public ResponseEntity<byte[]> fillPdf(
            @Parameter(description = "Template .docx", required = true)
            @RequestPart("file") MultipartFile template,
            @Parameter(description = "JSON: {\"placeholders\":{...},\"rows\":[{...}]}")
            @RequestPart(value = "data", required = false) String dataJson) throws IOException, Docx4JException {
        String name = baseName(template.getOriginalFilename()) + ".pdf";
        byte[] pdf = documentGenerator.fillToPdf(template.getBytes(), parsePayload(dataJson), name);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, inline(name))
                .contentType(MediaType.APPLICATION_PDF)
                .body(pdf);
    }

    /** Parse {@code {"placeholders":{...},"rows":[{...}]}} into {@link DocxFillData}. */
    @SuppressWarnings("unchecked")
    private DocxFillData parsePayload(String dataJson) throws JsonProcessingException {
        DocxFillData data = DocxFillData.create();
        if (!StringUtils.hasText(dataJson)) {
            return data;
        }
        Map<String, Object> root = objectMapper.readValue(dataJson, Map.class);
        Object placeholders = root.get("placeholders");
        if (placeholders instanceof Map<?, ?> map) {
            data.putAll((Map<String, ?>) map);
        }
        Object rows = root.get("rows");
        if (rows instanceof List<?> list) {
            for (Object row : list) {
                if (row instanceof Map<?, ?> rowMap) {
                    data.addRow((Map<String, ?>) rowMap);
                }
            }
        }
        return data;
    }

    private String baseName(String filename) {
        if (!StringUtils.hasText(filename)) {
            return "document";
        }
        int dot = filename.lastIndexOf('.');
        return dot > 0 ? filename.substring(0, dot) : filename;
    }

    private String attachment(String filename) {
        return ContentDisposition.attachment().filename(filename, StandardCharsets.UTF_8).build().toString();
    }

    private String inline(String filename) {
        return ContentDisposition.inline().filename(filename, StandardCharsets.UTF_8).build().toString();
    }

    // endregion

    // region Config builders

    /** Tạo config nếu chưa có; bỏ qua nếu trùng mã (idempotent). */
    private String ensureEndpoint(EndpointDto dto) {
        try {
            endpointConfigService.create(dto);
            return dto.getCode() + ": CREATED";
        } catch (IntegrationException ex) {
            if ("DUPLICATE_CODE".equals(ex.getCode())) {
                endpointConfigService.evictCache(dto.getCode());
                return dto.getCode() + ": EXISTS";
            }
            throw ex;
        }
    }

    private EndpointDto buildCreateConfig() {
        return EndpointDto.builder()
                .code(CODE_CREATE)
                .name("Mountebank - tạo khách hàng (POST)")
                .baseUrl(mbBaseUrl)
                .path("/api/test-hub/customer")
                .httpMethod("POST")
                .contentType("application/json")
                .requestTemplate("""
                        {"customerCode":"${input.code}","fullName":"${input.name}",\
                        "dateOfBirth":"${input.dob}","gender":"${input.gender}",\
                        "email":"${input.email}","phone":"${input.phone}",\
                        "idNumber":"${input.idNo}","accountType":"${input.accountType}",\
                        "initialBalance":${input.balance},"currency":"${input.currency}"}""")
                .responseExtract("""
                        {"id":"$.data.customerId","customerCode":"$.data.customerCode",\
                        "accountNo":"$.data.accountNo","accountType":"$.data.accountType",\
                        "balance":"$.data.balance","currency":"$.data.currency",\
                        "status":"$.data.status","segment":"$.data.segment",\
                        "riskLevel":"$.data.riskLevel","createdAt":"$.data.createdAt"}""")
                .resultCheck("$.status")
                .authType("NONE")
                .active(1)
                .build();
    }

    private EndpointDto buildGetConfig() {
        return EndpointDto.builder()
                .code(CODE_GET)
                .name("Mountebank - lấy khách hàng (GET)")
                .baseUrl(mbBaseUrl)
                .path("/api/test-hub/customer/${input.id}")
                .httpMethod("GET")
                .responseExtract("""
                        {"id":"$.data.customerId","customerCode":"$.data.customerCode",\
                        "fullName":"$.data.fullName","dateOfBirth":"$.data.dateOfBirth",\
                        "gender":"$.data.gender","email":"$.data.email","phone":"$.data.phone",\
                        "accountNo":"$.data.accountNo","accountType":"$.data.accountType",\
                        "balance":"$.data.balance","currency":"$.data.currency",\
                        "status":"$.data.status","segment":"$.data.segment",\
                        "riskLevel":"$.data.riskLevel"}""")
                .resultCheck("$.status")
                .authType("NONE")
                .active(1)
                .build();
    }

    // endregion
}
