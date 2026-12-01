package com.fis.configengine.service.approval;

import com.fis.approval.model.ApprovalTarget;
import com.fis.configengine.constants.AppConstants;
import com.fis.configengine.dto.DocTypeConfigDto;
import com.fis.configengine.entity.DocHeader;
import com.fis.configengine.service.DocTemplateRenderService;
import com.fis.configengine.service.DocTypeConfigService;
import com.fis.core.helper.MessageHelper;
import com.fis.core.util.CoreUtils;
import com.fis.integration.model.IntegrationResult;
import com.fis.integration.service.IntegrationService;
import jakarta.validation.ValidationException;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * Gửi chứng từ sang hệ thống thứ 3 KÝ (QLVB) — hanx 12/10: loại chứng từ khai {@code DOC_TYPE.EXT_SIGN_ENDPOINT} thì
 * Gửi duyệt gửi thẳng văn bản đi, KHÔNG chạy chuỗi ký trong hệ thống; QLVB gọi lại
 * {@link DocExtSignCallbackService} trả file đã ký ⇒ Đã duyệt.
 *
 * <p>Gọi qua {@code fis-integration} theo dòng {@code ITG_ENDPOINT} (URL, body FreeMarker, trích kết quả, xác thực đều ở
 * dòng đó) — chưa có API QLVB thật nên DEV trỏ QLVB giả trong {@code fake-sign-service}; có API thật thì sửa dòng cấu
 * hình. Biến {@code input} cho template: {@code ref, docHeaderId, docNo, docTypeCode, docTypeName, fileKey, sender,
 * callbackUrl}. {@code RESPONSE_EXTRACT} trích {@value #RESULT_KEY} = mã hồ sơ bên QLVB (không có thì để trống).</p>
 */
@Slf4j
@Service
public class DocExtSignService {

    static final String RESULT_KEY = "extRef";

    private final DocTypeConfigService docTypeConfigService;
    private final DocTemplateRenderService docTemplateRenderService;
    private final IntegrationService integrationService;
    private final MessageHelper messageHelper;
    private final String callbackUrl;

    public DocExtSignService(DocTypeConfigService docTypeConfigService,
                             DocTemplateRenderService docTemplateRenderService,
                             IntegrationService integrationService, MessageHelper messageHelper,
                             @Value("${approval.ext-sign.callback-url:http://config-engine-service-api:8104/api/qlvb/callback}")
                             String callbackUrl) {
        this.docTypeConfigService = docTypeConfigService;
        this.docTemplateRenderService = docTemplateRenderService;
        this.integrationService = integrationService;
        this.messageHelper = messageHelper;
        this.callbackUrl = callbackUrl;
    }

    /** Mã điểm kết nối ký QLVB của loại chứng từ, {@code null} = ký trong hệ thống. */
    public String endpointOf(DocHeader entity) {
        if (entity.getDocTypeCode() == null) {
            return null;
        }
        String code = docTypeConfigService.fetch(entity.getDocTypeCode()).getExtSignEndpoint();
        return code == null || code.isBlank() ? null : code.trim();
    }

    /**
     * Bước 1 — sinh văn bản (đóng băng bản trình) và trả khoá file. PHẢI gọi khi chứng từ còn Dự thảo/Từ chối:
     * {@code renderAndStore} từ chối dựng lại khi đã Chờ duyệt ("đã chốt"). 14/10 chèn đặt Chờ duyệt (để giữ hàng)
     * vào TRƯỚC lúc dựng ⇒ mọi lần gửi QLVB lỗi "đã chốt" tới 28/10 — nên tách 2 bước.
     */
    public String prepare(DocHeader entity) {
        DocTypeConfigDto config = docTypeConfigService.fetch(entity.getDocTypeCode());
        if (config.getRequireApproval() == null || config.getRequireApproval() != 1) {
            throw new ValidationException(
                    messageHelper.getMessage("businessMinutes.submit.approvalNotRequired", config.displayName()));
        }
        docTemplateRenderService.renderAndStore(entity.getDocHeaderId());
        String fileKey = docTemplateRenderService.currentFileKey(entity.getDocHeaderId(),
                AppConstants.GENERATED_DOCUMENT_LINK_ROLE);
        if (fileKey == null) {
            throw new ValidationException(messageHelper.getMessage("businessMinutes.extSign.noFile", config.displayName()));
        }
        return fileKey;
    }

    /**
     * Bước 2 — gửi bản {@code fileKey} (từ {@link #prepare}) sang QLVB. Ghi lên entity: Chờ duyệt, {@code SIGN_SUBMIT_MODE =
     * EXT_SYSTEM}, mã hồ sơ QLVB, thời điểm gửi, {@code CURRENT_FILE_KEY} = bản đã gửi. Service gọi tự lưu entity.
     * Gửi lỗi ⇒ ném lỗi, transaction rollback, chứng từ giữ nguyên Dự thảo/Từ chối.
     */
    public void send(DocHeader entity, String fileKey) {
        DocTypeConfigDto config = docTypeConfigService.fetch(entity.getDocTypeCode());
        String endpoint = config.getExtSignEndpoint().trim();

        Map<String, Object> input = new LinkedHashMap<>();
        input.put("ref", ApprovalTarget.businessKey(AppConstants.DocOwnerTable.DOC_HEADER, entity.getDocHeaderId()));
        input.put("docHeaderId", entity.getDocHeaderId());
        input.put("docNo", entity.getDocNo());
        input.put("docTypeCode", entity.getDocTypeCode());
        input.put("docTypeName", config.displayName());
        input.put("fileKey", fileKey);
        input.put("sender", CoreUtils.getUsername());
        input.put("callbackUrl", callbackUrl);

        IntegrationResult result = integrationService.execute(endpoint, input);
        if (result == null || !result.isSuccess()) {
            String detail = result == null ? "-" : result.getErrorCode() + " - " + result.getErrorMessage();
            log.error("Gửi {} sang hệ thống ký ({}) lỗi: {}", entity.getDocNo(), endpoint, detail);
            throw new ValidationException(messageHelper.getMessage("businessMinutes.extSign.sendFailed", detail));
        }
        Object ref = result.getData() == null ? null : result.getData().get(RESULT_KEY);

        entity.setSignSubmitMode(AppConstants.SignSubmitMode.EXT_SYSTEM);
        entity.setCurrentFileKey(fileKey);
        entity.setExtSendRef(ref == null || ref.toString().isBlank() ? null : ref.toString().trim());
        entity.setExtSentAt(LocalDateTime.now(ZoneId.systemDefault()));
        entity.setExtApprovalNo(null);
        entity.setExtApprovalDate(null);
        entity.setApprovalStatus(AppConstants.ApprovalStatus.PENDING);
        log.info("Đã gửi {} sang hệ thống ký {} — mã hồ sơ {}", entity.getDocNo(), endpoint, entity.getExtSendRef());
    }
}
