package com.fis.configengine.service.approval;

import com.fis.approval.engine.ApprovalMethodPolicy;
import com.fis.approval.sign.SignApiClient;
import com.fis.approval.sim.SimSignEndpoint;
import com.fis.approval.store.SignatureRow;
import com.fis.configengine.constants.AppConstants;
import com.fis.configengine.dto.DocTypeConfigDto;
import com.fis.configengine.entity.DocHeader;
import com.fis.configengine.repository.DocHeaderRepository;
import com.fis.configengine.service.DocConfiguredAccessService;
import com.fis.configengine.service.DocTypeConfigService;
import com.fis.configengine.service.DocTypePolicyService;
import com.fis.configengine.service.DocTypePolicyService.ApprovalMethodConfig;
import com.fis.configengine.service.impl.DocWorkflowSupport;
import com.fis.core.helper.MessageHelper;
import jakarta.validation.ValidationException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * Hình thức ký/duyệt của MỘT loại chứng từ (hanx 27/10): luật {@code ACTION_POLICY.approvalMethods} ∩ hình thức đang
 * khả dụng. Cấu hình chỉ quyết định form HIỆN lựa chọn nào; người dùng chọn 1 mỗi lần, máy chủ kiểm lại ở đây.
 *
 * <ul>
 *   <li>{@code SIM} — {@code ITG_ENDPOINT SIGN_SIM} ACTIVE; {@code USB} — chưa có bản cài đặt ⇒ luôn bị lọc;
 *       {@code REMOTE} — {@code SIGN_PDF} ACTIVE (lỗi đọc DB ⇒ coi là không khả dụng); {@code EXTERNAL} — duyệt bên
 *       ngoài, luôn khả dụng.</li>
 *   <li>Chưa khai {@code approvalMethods}: ký trong hệ thống = SIM nếu SIM bật, ngược lại REMOTE; kèm EXTERNAL
 *       (hành vi trước 27/10).</li>
 *   <li>Loại chứng từ có {@code EXT_SIGN_ENDPOINT} (QLVB): {@code submitModes=[EXT_SYSTEM, EXTERNAL]} — EXT_SYSTEM là
 *       mặc định, EXTERNAL (duyệt ngoài + upload) LUÔN là đường dự phòng bất kể {@code approvalMethods} (hanx 27/10);
 *       không có hình thức ký trong hệ thống.</li>
 *   <li>{@code applyWhen} của luật tính theo NGỮ CẢNH ĐẦY ĐỦ của chứng từ (cột đầu + trường động), cùng cách các luật
 *       khác trong config-engine.</li>
 * </ul>
 */
@Service
@RequiredArgsConstructor
public class DocApprovalMethodService {

    public static final String SIM = "SIM";
    public static final String USB = "USB";
    public static final String REMOTE = "REMOTE";
    public static final String EXTERNAL = "EXTERNAL";

    private final DocTypePolicyService policies;
    private final DocTypeConfigService docTypeConfigService;
    private final DocHeaderRepository repo;
    private final SimSignEndpoint simEndpoint;
    private final SignApiClient signApi;
    private final MessageHelper messages;
    private final DocWorkflowSupport workflow;

    /**
     * @param submitModes       {@code INTERNAL}/{@code EXTERNAL}; loại có QLVB: {@code EXT_SYSTEM, EXTERNAL} (thứ tự = ưu
     *                          tiên, phần tử đầu là mặc định)
     * @param signMethods       hình thức ký trong hệ thống đã ∩ khả dụng, giữ thứ tự cấu hình; rỗng với loại có QLVB
     * @param defaultSignMethod chọn sẵn, null nếu {@code signMethods} rỗng
     * @param pinOnWeb          PIN gõ trên web (bản giả sign-service) — chỉ có nghĩa với SIM
     * @param externalStaysPending gửi duyệt {@code EXTERNAL} xong chứng từ vẫn Chờ duyệt và đi tiếp các bước ký trong hệ
     *                          thống (ACTION_POLICY.externalStaysPending) ⇒ form phải hỏi người ký như khi trình trong hệ
     *                          thống. Chỉ tính khi có {@code id} chứng từ (cùng nguồn với {@code DocHeaderServiceImpl#submit});
     *                          theo loại thì false
     */
    public record Methods(List<String> submitModes, List<String> signMethods, String defaultSignMethod,
                          boolean pinOnWeb, boolean externalStaysPending) {

        Methods withExternalStaysPending(boolean value) {
            return new Methods(submitModes, signMethods, defaultSignMethod, pinOnWeb, value);
        }
    }

    /** API {@code approval-methods}: có {@code id} ⇒ tính {@code applyWhen} theo ngữ cảnh chứng từ đó. */
    public Methods resolve(String docTypeCode, Long id) {
        if (id == null) {
            if (docTypeCode == null || docTypeCode.isBlank()) {
                throw new ValidationException(messages.getMessage("businessMinutes.validation.docTypeCode.required"));
            }
            return compute(docTypeConfigService.fetch(docTypeCode), Map.of());
        }
        DocHeader header = repo.findActiveById(id)
                .orElseThrow(() -> new ValidationException(messages.getMessage("businessMinutes.notFound")));
        return resolve(header);
    }

    /** Một lần nạp cấu hình + trường động cho cả lượt gửi duyệt/phê duyệt — người gọi giữ kết quả, đừng gọi lại. */
    public Methods resolve(DocHeader header) {
        if (header.getDocTypeCode() == null || header.getDocTypeCode().isBlank()) {
            throw new ValidationException(messages.getMessage("businessMinutes.validation.docTypeCode.required"));
        }
        Methods methods = compute(docTypeConfigService.fetch(header.getDocTypeCode()),
                DocConfiguredAccessService.context(header, workflow.getAttrs(header)));
        // Cùng lời gọi với DocHeaderServiceImpl#submit (không lệch giữa "form hỏi" và "BE đòi"); chỉ có nghĩa khi có EXTERNAL.
        return methods.submitModes().contains(AppConstants.SignSubmitMode.EXTERNAL)
                ? methods.withExternalStaysPending(policies.externalStaysPending(header))
                : methods;
    }

    private Methods compute(DocTypeConfigDto config, Map<String, String> context) {
        if (config.getExtSignEndpoint() != null && !config.getExtSignEndpoint().isBlank()) {
            return new Methods(List.of(AppConstants.SignSubmitMode.EXT_SYSTEM, AppConstants.SignSubmitMode.EXTERNAL),
                    List.of(), null, false, false);
        }
        ApprovalMethodConfig methodConfig = policies.approvalMethodConfig(config, context);
        boolean sim = simEndpoint.enabled();
        List<String> sign = internalMethods(methodConfig, sim);
        boolean external = methodConfig.methods() == null || methodConfig.methods().contains(EXTERNAL);
        List<String> modes = new ArrayList<>();
        if (!sign.isEmpty()) {
            modes.add(AppConstants.SignSubmitMode.INTERNAL);
        }
        if (external) {
            modes.add(AppConstants.SignSubmitMode.EXTERNAL);
        }
        return new Methods(List.copyOf(modes), List.copyOf(sign), defaultSignMethod(methodConfig, sign),
                sim && simEndpoint.pinOnWeb(), false);
    }

    /** Hình thức ký trong hệ thống khả dụng, giữ thứ tự cấu hình; chưa khai ⇒ SIM nếu bật, ngược lại REMOTE. */
    private List<String> internalMethods(ApprovalMethodConfig methodConfig, boolean sim) {
        List<String> sign = new ArrayList<>();
        if (methodConfig.methods() == null) {
            sign.add(sim ? SIM : REMOTE);
            return sign;
        }
        for (String method : methodConfig.methods()) {
            if (!EXTERNAL.equals(method) && isAvailable(method, sim)) {
                sign.add(method);
            }
        }
        return sign;
    }

    private static String defaultSignMethod(ApprovalMethodConfig methodConfig, List<String> sign) {
        if (methodConfig.defaultMethod() != null && sign.contains(methodConfig.defaultMethod())) {
            return methodConfig.defaultMethod();
        }
        return sign.isEmpty() ? null : sign.get(0);
    }

    private boolean isAvailable(String method, boolean sim) {
        return switch (method) {
            case SIM -> sim;
            case REMOTE -> signApi.isConfigured();
            default -> false; // USB: chưa có bản cài đặt
        };
    }

    public String requireSubmit(DocHeader header, String signSubmitMode, String signMethod) {
        return requireSubmit(resolve(header), signSubmitMode, signMethod);
    }

    /**
     * Kiểm lúc Gửi duyệt (nhánh gửi QLVB đã xử lý trước). Trả hình thức ký đã chọn khi {@code signSubmitMode=INTERNAL}
     * (1 hình thức ⇒ tự lấy), ngược lại null. Sai ⇒ 400 {@code APPROVAL_METHOD_NOT_ALLOWED}; nhiều hình thức mà không
     * chọn ⇒ 400 {@code APPROVAL_METHOD_REQUIRED}. Loại có QLVB vẫn nhận {@code EXTERNAL} (đã nằm trong submitModes).
     */
    public String requireSubmit(Methods methods, String signSubmitMode, String signMethod) {
        if (!methods.submitModes().contains(signSubmitMode)) {
            throw ApprovalMethodPolicy.methodNotAllowed();
        }
        if (!AppConstants.SignSubmitMode.INTERNAL.equals(signSubmitMode)) {
            return null;
        }
        String chosen = signMethod == null || signMethod.isBlank() ? null : signMethod.trim().toUpperCase(Locale.ROOT);
        if (chosen == null) {
            if (methods.signMethods().size() > 1) {
                throw ApprovalMethodPolicy.methodRequired();
            }
            return methods.signMethods().get(0);
        }
        if (!methods.signMethods().contains(chosen)) {
            throw ApprovalMethodPolicy.methodNotAllowed();
        }
        return chosen;
    }

    /**
     * Gửi duyệt "ngoài + ký tiếp trong hệ thống" (biên bản QLCL vật tư): không có lựa chọn của người dùng ⇒ lấy hình thức
     * mặc định. Không có hình thức nội bộ nào khả dụng ⇒ 400 {@code APPROVAL_METHOD_NOT_ALLOWED} (KHÔNG rơi về công tắc
     * toàn hệ thống — sẽ tạo chứng từ kẹt Chờ duyệt).
     */
    public String requireInternalDefault(Methods methods) {
        if (methods.defaultSignMethod() == null) {
            throw ApprovalMethodPolicy.noInternalMethod();
        }
        return methods.defaultSignMethod();
    }

    /** Policy cho {@code ApprovalEngine.submit}: SIM ⇒ không tự ký bước người gửi; REMOTE ⇒ tự ký qua SIGN_PDF. */
    public ApprovalMethodPolicy submitPolicy(String method) {
        if (method == null) {
            return ApprovalMethodPolicy.global(simEndpoint);
        }
        return new ApprovalMethodPolicy(SIM.equals(method), null, SignatureRow.CERT_REMOTE);
    }

    /**
     * Phê duyệt bằng PIN = ký phía máy chủ (REMOTE): chỉ khi REMOTE thuộc danh sách của chứng từ và {@code signMethod}
     * (nếu gửi) là REMOTE — thay guard toàn cục "SIM bật ⇒ 409" bằng guard theo chứng từ.
     *
     * <p><b>RỦI RO ĐÃ CHẤP NHẬN (hanx 27/10, review P1-H1):</b> đường REMOTE ("Hệ thống ký số") KHÔNG xác minh PIN — máy
     * chủ ký thay người duyệt qua SIGN_PDF; {@code DocHeaderServiceImpl.approve} chỉ kiểm PIN không rỗng và PIN không đi
     * tiếp. Chứng từ khai cả SIM + REMOTE thì PIN SIM vì thế là tuỳ chọn. KHÔNG đổi hành vi ở đây.</p>
     */
    public ApprovalMethodPolicy approvePolicy(DocHeader header, String signMethod) {
        if (signMethod != null && !signMethod.isBlank() && !REMOTE.equalsIgnoreCase(signMethod.trim())) {
            throw ApprovalMethodPolicy.methodNotAllowed();
        }
        requireMethod(resolve(header), REMOTE);
        return new ApprovalMethodPolicy(false, null, SignatureRow.CERT_REMOTE);
    }

    /** Hình thức {@code method} phải thuộc danh sách khả dụng của chứng từ — sai ⇒ 400. */
    public void requireMethod(DocHeader header, String method) {
        requireMethod(resolve(header), method);
    }

    private static void requireMethod(Methods methods, String method) {
        if (!methods.signMethods().contains(method)) {
            throw ApprovalMethodPolicy.methodNotAllowed();
        }
    }
}
