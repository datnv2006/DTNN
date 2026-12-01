package com.fis.configengine.service.approval;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fis.approval.model.ApprovalOutcome;
import com.fis.approval.store.SignatureRow;
import com.fis.approval.store.SignatureStore;
import com.fis.bpm.client.service.WorkflowStartService;
import com.fis.configengine.constants.AppConstants;
import com.fis.configengine.entity.DocHeader;
import com.fis.configengine.repository.DocHeaderRepository;
import com.fis.configengine.service.DocAttrService;
import com.fis.configengine.service.DocTypePolicyService;
import com.fis.integration.service.EndpointConfigService;
import com.fis.integration.spi.SecretResolver;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HexFormat;
import java.util.List;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import com.fis.configengine.service.StockPostingService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * QLVB gọi lại khi có kết quả ký (đẩy đi bằng {@link DocExtSignService}). Thân request JSON:
 * <pre>{"ref":"DOC_HEADER:636","extRef":"QLVB-…","result":"APPROVED|REJECTED","docNo":"12/QĐ-…",
 *  "signDate":"2026-10-12","signedFileKey":"…pdf","reason":"…"}</pre>
 * Header {@value #SIGNATURE_HEADER} = hex(HMAC-SHA256(thân request, khoá)) — khoá = {@code CREDENTIAL_ENC} (đã giải mã)
 * của CHÍNH điểm kết nối gửi đi của loại chứng từ ⇒ không cần token Keycloak, khoá không nằm trong repo.
 *
 * <p>Đã duyệt: file đã ký thành {@code CURRENT_FILE_KEY}, số/ngày văn bản vào {@code EXT_APPROVAL_NO/DATE}, 1 dòng
 * {@code DOC_SIGNATURE} SIGN_SIDE=EXTERNAL, kết thúc instance Flowable như duyệt ngoài. Trả lại: Từ chối + lý do ở
 * {@code DOC_SIGNATURE}. Gọi lại lần 2 cho chứng từ đã xử lý ⇒ 409 (không đổi gì). Chưa có hợp đồng API QLVB thật —
 * định dạng này do hệ thống mình đặt (DEV: QLVB giả trong {@code fake-sign-service}).</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DocExtSignCallbackService {

    public static final String SIGNATURE_HEADER = "X-Signature";
    static final String RESULT_APPROVED = "APPROVED";
    static final String RESULT_REJECTED = "REJECTED";
    /** Khoá bước ghi vào {@code DOC_SIGNATURE.SIGN_ROLE} cho kết quả từ QLVB. */
    static final String SIGN_STEP = "EXT_SYSTEM";
    private static final String SIDE_EXTERNAL = "EXTERNAL";

    private final DocHeaderRepository docHeaderRepository;
    private final DocExtSignService extSignService;
    private final EndpointConfigService endpointConfigService;
    private final SecretResolver secretResolver;
    private final SignatureStore signatureStore;
    private final DocApprovalEngineAdapter approvalAdapter;
    private final StockPostingService stockPostingService;
    private final WorkflowStartService workflowStartService;
    private final ObjectMapper objectMapper;
    private final DocTypePolicyService docTypePolicyService;
    private final DocAttrService docAttrService;

    @Transactional
    public String handle(String rawBody, String signature) {
        JsonNode body = parse(rawBody);
        DocHeader entity = docHeaderRepository.findByIdForUpdate(docHeaderIdOf(text(body, "ref")))
                .orElseThrow(() -> fail(HttpStatus.NOT_FOUND, "Không tìm thấy chứng từ " + text(body, "ref")));
        String endpoint = extSignService.endpointOf(entity);
        if (endpoint == null) {
            throw fail(HttpStatus.BAD_REQUEST, "Loại chứng từ " + entity.getDocTypeCode() + " không cấu hình ký qua hệ thống thứ 3");
        }
        verify(rawBody, signature, endpoint);

        String extRef = text(body, "extRef");
        if (!AppConstants.SignSubmitMode.EXT_SYSTEM.equals(entity.getSignSubmitMode())
                || !AppConstants.ApprovalStatus.PENDING.equals(entity.getApprovalStatus())
                || entity.getExtSendRef() != null && extRef != null && !entity.getExtSendRef().equals(extRef)) {
            throw fail(HttpStatus.CONFLICT, "Chứng từ " + entity.getDocNo() + " không ở trạng thái chờ kết quả ký của mã " + extRef);
        }
        String result = text(body, "result");
        if (RESULT_APPROVED.equalsIgnoreCase(result)) {
            approve(entity, body);
        } else if (RESULT_REJECTED.equalsIgnoreCase(result)) {
            reject(entity, text(body, "reason"));
        } else {
            throw fail(HttpStatus.BAD_REQUEST, "result phải là APPROVED hoặc REJECTED");
        }
        docHeaderRepository.save(entity);
        log.info("Kết quả ký từ {} cho {} ({}): {}", endpoint, entity.getDocNo(), extRef, result);
        return entity.getApprovalStatus();
    }

    private void approve(DocHeader entity, JsonNode body) {
        String signedFileKey = text(body, "signedFileKey");
        String docNo = text(body, "docNo");
        if (signedFileKey == null || docNo == null) {
            throw fail(HttpStatus.BAD_REQUEST, "Đã duyệt phải kèm signedFileKey và docNo");
        }
        String signDate = text(body, "signDate");
        entity.setCurrentFileKey(signedFileKey);
        entity.setExtApprovalNo(docNo);
        entity.setExtApprovalDate(signDate == null ? LocalDate.now(ZoneId.systemDefault()) : LocalDate.parse(signDate.substring(0, 10)));
        if (docTypePolicyService.externalDocNo(entity.getDocTypeCode())) {
            adoptExternalDocNo(entity, docNo);
        }
        approvalAdapter.apply(entity, new ApprovalOutcome(ApprovalOutcome.State.APPROVED, null, null, List.of()));
        stockPostingService.sync(entity);
        recordSignature(entity, SignatureRow.RESULT_SIGNED, null);
        // Như duyệt ngoài (01/10): Flowable cũng phải ghi nhận đã xong — start + kết thúc ngay để lịch sử có dấu vết.
        var ended = workflowStartService.endByBusinessKey(businessKey(entity), "EXT_SYSTEM_APPROVED|" + docNo,
                entity.getProcessKey(), approvalAdapter.processVariables(entity));
        if (!ended.getProcessInstanceIds().isEmpty()) {
            entity.setProcessInstanceId(ended.getProcessInstanceIds().get(0));
        }
    }

    /**
     * ACTION_POLICY {@code externalDocNo} (QDNH — quan-ly-van-ban.md: số văn bản do QLVB cấp khi duyệt): số QLVB thay số tạm
     * cấp lúc lưu, ở cả DOC_HEADER lẫn bản chép DOC_ATTR.DOC_NO. Chưa duyệt thì chưa có chứng từ con trỏ tới số này. Số đã
     * thuộc chứng từ khác cùng chiều ⇒ giữ số tạm + WARN, không chặn kết quả duyệt (số QLVB vẫn ở EXT_APPROVAL_NO).
     */
    private void adoptExternalDocNo(DocHeader entity, String docNo) {
        if (docNo.equals(entity.getDocNo())) {
            return;
        }
        boolean taken = docHeaderRepository.findByDirectionAndDocNoOrderByDocHeaderIdDesc(entity.getDirection(), docNo)
                .stream().anyMatch(other -> !other.getDocHeaderId().equals(entity.getDocHeaderId())
                        && AppConstants.Status.isActive(other.getStatus()));
        if (taken) {
            log.warn("Số văn bản QLVB {} đã thuộc chứng từ khác — giữ số {} cho chứng từ {}", docNo, entity.getDocNo(),
                    entity.getDocHeaderId());
            return;
        }
        log.info("Số văn bản QLVB {} thay số tạm {} (chứng từ {})", docNo, entity.getDocNo(), entity.getDocHeaderId());
        entity.setDocNo(docNo);
        docAttrService.upsertAttrs(entity.getDocHeaderId(), java.util.Map.of("DOC_NO", docNo));
    }

    private void reject(DocHeader entity, String reason) {
        String why = reason == null ? "Hệ thống quản lý văn bản trả lại" : reason;
        approvalAdapter.apply(entity, new ApprovalOutcome(ApprovalOutcome.State.REJECTED, null, null, List.of()));
        stockPostingService.sync(entity);
        recordSignature(entity, SignatureRow.RESULT_REJECTED, why);
    }

    private void recordSignature(DocHeader entity, String result, String reason) {
        signatureStore.saveSignature(AppConstants.DocOwnerTable.DOC_HEADER, entity.getDocHeaderId(), SignatureRow.builder()
                .signRole(SIGN_STEP).signSide(SIDE_EXTERNAL).signResult(result).rejectReason(reason)
                .signerName("Hệ thống quản lý văn bản").certificateNo(entity.getExtSendRef()).build(), "qlvb-callback");
    }

    /** HMAC-SHA256 của nguyên thân request, so hằng thời gian. Endpoint chưa khai khoá ⇒ từ chối, không bỏ qua. */
    private void verify(String rawBody, String signature, String endpoint) {
        String stored = endpointConfigService.resolve(endpoint).getCredentialEnc();
        String secret = stored == null ? null : secretResolver.resolve(stored);
        if (secret == null || secret.isBlank()) {
            throw fail(HttpStatus.UNAUTHORIZED, "Điểm kết nối " + endpoint + " chưa khai khoá ký callback (CREDENTIAL_ENC)");
        }
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] expected = HexFormat.of().formatHex(mac.doFinal(rawBody.getBytes(StandardCharsets.UTF_8)))
                    .getBytes(StandardCharsets.US_ASCII);
            byte[] actual = signature == null ? new byte[0] : signature.trim().toLowerCase().getBytes(StandardCharsets.US_ASCII);
            if (!MessageDigest.isEqual(expected, actual)) {
                throw fail(HttpStatus.UNAUTHORIZED, "Chữ ký callback không khớp");
            }
        } catch (java.security.GeneralSecurityException e) {
            throw new IllegalStateException("Không tính được HMAC-SHA256", e);
        }
    }

    private JsonNode parse(String rawBody) {
        try {
            return objectMapper.readTree(rawBody == null ? "" : rawBody);
        } catch (Exception e) {
            throw fail(HttpStatus.BAD_REQUEST, "Thân request không phải JSON");
        }
    }

    private static Long docHeaderIdOf(String ref) {
        String prefix = AppConstants.DocOwnerTable.DOC_HEADER + ":";
        if (ref == null || !ref.startsWith(prefix)) {
            throw fail(HttpStatus.BAD_REQUEST, "ref phải dạng " + prefix + "<id>");
        }
        try {
            return Long.valueOf(ref.substring(prefix.length()));
        } catch (NumberFormatException e) {
            throw fail(HttpStatus.BAD_REQUEST, "ref không hợp lệ: " + ref);
        }
    }

    private static String businessKey(DocHeader entity) {
        return AppConstants.DocOwnerTable.DOC_HEADER + ":" + entity.getDocHeaderId();
    }

    private static String text(JsonNode body, String field) {
        JsonNode n = body.get(field);
        return n == null || n.isNull() || n.asText().isBlank() ? null : n.asText().trim();
    }

    private static ResponseStatusException fail(HttpStatus status, String message) {
        return new ResponseStatusException(status, message);
    }
}
