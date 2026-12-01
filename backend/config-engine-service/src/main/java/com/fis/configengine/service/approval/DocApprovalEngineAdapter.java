package com.fis.configengine.service.approval;

import com.fis.approval.model.ApprovalOutcome;
import com.fis.approval.model.ApprovalTarget;
import com.fis.approval.sign.DocumentSignerRegistry;
import com.fis.bpm.client.dto.ApprovalStepDefDto;
import com.fis.bpm.client.service.WorkflowReadFacadeService;
import com.fis.configengine.constants.AppConstants;
import com.fis.configengine.entity.DocCrossRef;
import com.fis.configengine.entity.DocHeader;
import com.fis.configengine.entity.Warehouse;
import com.fis.configengine.repository.DocCrossRefRepository;
import com.fis.configengine.repository.DocHeaderRepository;
import com.fis.configengine.repository.MenuItemProcessRepository;
import com.fis.configengine.entity.MenuItemProcess;
import com.fis.configengine.service.DocTypeConfigService;
import com.fis.configengine.service.impl.DocWorkflowSupport;
import com.fis.core.util.CoreUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Cầu nối giữa {@link DocHeader} và {@link ApprovalEngine}: dựng {@link ApprovalTarget} từ entity,
 * áp {@link ApprovalOutcome} trở lại entity (trạng thái, file hiện hành, ngày duyệt).
 *
 * <p>Adapter KHÔNG tự ghi DB — service vẫn gọi {@code repo.save(...)} sau khi nhận
 * {@code ApprovalOutcome}, đảm bảo transaction của controller bao trùm.</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DocApprovalEngineAdapter {

    /** Event báo người ký của thông báo (NTF_TEMPLATE) — chưa có mẫu thì để null, engine bỏ qua. */
    public static final String NOTIFY_EVENT = "DOC_SIGN_REQUEST";

    /** Phân hệ NTF_TEMPLATE. */
    public static final String NOTIFY_MODULE = "DOC";

    private final DocTypeConfigService docTypeConfigService;
    private final DocWorkflowSupport workflow;
    private final DocFormWarehouse formWarehouse;
    private final DocumentSignerRegistry signerRegistry;
    private final DocChosenSigners chosenSigners;
    private final DocCrossRefRepository crossRefRepository;
    private final DocHeaderRepository docHeaderRepository;
    private final MenuItemProcessRepository menuItemProcessRepository;
    private final WorkflowReadFacadeService workflowReadService;

    /** Bản thay thế Đã duyệt ⇒ bản cũ Hết hiệu lực; null khi dựng tay trong test. */
    private com.fis.configengine.service.impl.DocReplacementGuard replacementGuard;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    void setReplacementGuard(com.fis.configengine.service.impl.DocReplacementGuard replacementGuard) {
        this.replacementGuard = replacementGuard;
    }

    /** Mã nhánh: văn bản mở nhánh lưu Dự thảo chưa suy được nhánh thì gán lúc Đã duyệt; null khi dựng tay trong test. */
    private com.fis.configengine.service.impl.DocBranchKeyService branchKeys;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    void setBranchKeys(@org.springframework.context.annotation.Lazy com.fis.configengine.service.impl.DocBranchKeyService branchKeys) {
        this.branchKeys = branchKeys;
    }

    /** Trạng thái lưu của chứng từ serial theo phiếu nhập (Từ chối ⇒ Hủy theo phiếu); null khi dựng tay trong test. */
    private com.fis.configengine.service.impl.DocSerialProgress serialProgress;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    void setSerialProgress(@org.springframework.context.annotation.Lazy
                           com.fis.configengine.service.impl.DocSerialProgress serialProgress) {
        this.serialProgress = serialProgress;
    }

    /** Người ký giao đích danh theo lưới thành viên (Tổ kiểm kê); null khi dựng tay trong test. */
    private DocTeamSigners teamSigners;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    void setTeamSigners(DocTeamSigners teamSigners) {
        this.teamSigners = teamSigners;
    }

    /** Đọc cờ QUALITY_POLICY bật việc người lập ký trước chân của mình; null khi dựng tay trong test. */
    private com.fasterxml.jackson.databind.ObjectMapper objectMapper;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    void setObjectMapper(com.fasterxml.jackson.databind.ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    /** Từ chối / thao tác không giao bước mới: không cần người chọn trên chứng từ. */
    public ApprovalTarget target(DocHeader entity, String processKey) {
        return target(entity, processKey, null);
    }

    /**
     * @param chosenMode {@code STRICT} lúc Gửi duyệt (báo lỗi để người lập sửa bảng Thành phần), {@code LENIENT} lúc
     *                   Phê duyệt (chứng từ đã khoá — không được chặn), null = không đọc người chọn.
     */
    public ApprovalTarget target(DocHeader entity, String processKey, DocChosenSigners.Mode chosenMode) {
        String displayCode = entity.getDocNo() == null
                ? String.valueOf(entity.getDocHeaderId()) : entity.getDocNo();
        String displayName = entity.getDocTypeCode() == null ? null
                : docTypeConfigService.displayName(entity.getDocTypeCode());
        return ApprovalTarget.builder()
                .ownerTable(AppConstants.DocOwnerTable.DOC_HEADER)
                .ownerId(entity.getDocHeaderId())
                .processKey(processKey)
                .orgId(signerUnitId(entity))
                .stepOrgIds(stepOrgIds(entity, processKey))
                .initiator(currentUsername(entity))
                // Người nhận thông báo kết quả ký: người TẠO chứng từ, không phải người đang Phê duyệt/Từ chối.
                .owner(entity.getCreatedBy())
                .fileKey(entity.getCurrentFileKey())
                // Ghi rõ kiểu ký vào DOC_SIGNATURE.SIGN_MODE (trước 09/10 truyền null ⇒ cột trống dù engine vẫn ký
                // PDF theo mặc định). Chứng từ chưa có file (không mẫu in) thì engine không ký file, chỉ ghi dòng.
                .signMode(entity.getCurrentFileKey() == null ? null : signerRegistry.defaultMode().name())
                .chosenSigners(chosenMode == null ? Map.of() : chosenSigners.of(entity, chosenMode))
                .assignedSigners(chosenMode == null || teamSigners == null ? Map.of() : teamSigners.of(entity, chosenMode))
                // Từ chối (chosenMode null) không giao bước mới ⇒ không cần tra chân ký trước.
                .initiatorPresign(chosenMode != null && initiatorPresign(entity))
                .processVariables(processVariables(entity))
                .displayCode(displayCode)
                .displayName(displayName)
                .orgName(null)
                // DOC_HEADER có nhiều loại chứng từ dùng chung quy trình — chỉ kiểm bước đang mở,
                // không kiểm trước toàn bộ.
                .validateAllSteps(false)
                .notifyEvent(NOTIFY_EVENT)
                .notifyModule(NOTIFY_MODULE)
                .notifyExtra(notifyExtra(entity, processKey))
                .build();
    }

    /**
     * Biến cho {@code NTF_TEMPLATE.LINK_TEMPLATE}. {@code menuCode/goods/method}: mở bằng route menu
     * {@code /document-dynamic/menu/{menuCode}/{id}?goods=&method=} như màn danh sách — thiếu ngữ cảnh menu thì màn
     * chứng từ không dựng được cây quy trình. Tra NGƯỢC {@code MENU_ITEM_PROCESS} theo {@code PROCESS_KEY}; một quy trình
     * có thể gắn nhiều loại hàng (vd LT + MUOI cùng NHAP_LTM_DTHAU) — lấy dòng đầu, cặp nào cũng ra đúng quy trình đó.
     * {@code direction}: đường dẫn dự phòng {@code /document-dynamic/{import|export}/{id}} khi không tra ra menu.
     * Mọi giá trị là chuỗi, thiếu thì "" (mẫu FreeMarker chạy STRICT).
     */
    Map<String, Object> notifyExtra(DocHeader entity, String processKey) {
        MenuItemProcess menu = menuOf(entity, processKey != null ? processKey : entity.getProcessKey());
        Map<String, Object> extra = new LinkedHashMap<>();
        extra.put("docHeaderId", entity.getDocHeaderId());
        extra.put("docTypeCode", nz(entity.getDocTypeCode()));
        extra.put("direction", nz(entity.getDirection()));
        extra.put("menuCode", menu == null ? "" : nz(menu.getMenuCode()));
        extra.put("goods", menu == null ? "" : nz(menu.getCategoryCode()));
        extra.put("method", menu == null ? "" : nz(menu.getMethod()));
        return extra;
    }

    /**
     * Ưu tiên dòng cùng hình thức với chứng từ, không có thì dòng đầu còn hiệu lực. Lỗi tra cứu chỉ ghi log: biến này
     * chỉ để dựng đường dẫn thông báo, không được làm hỏng Gửi duyệt / Phê duyệt / Từ chối (null ⇒ route dự phòng).
     */
    private MenuItemProcess menuOf(DocHeader entity, String processKey) {
        if (processKey == null || menuItemProcessRepository == null) {
            return null;
        }
        try {
            List<MenuItemProcess> rows = menuItemProcessRepository.findByProcessKeyOrderByMenuItemProcessIdAsc(processKey)
                    .stream().filter(p -> p.getStatus() == null || p.getStatus() != 0).toList();
            return rows.stream().filter(p -> p.getMethod() != null && p.getMethod().equals(entity.getMethod()))
                    .findFirst().orElse(rows.isEmpty() ? null : rows.get(0));
        } catch (RuntimeException e) {
            log.warn("Không tra được menu của quy trình {} cho thông báo chứng từ {}: {}", processKey,
                    entity.getDocHeaderId(), e.getMessage());
            return null;
        }
    }

    /**
     * Loại chứng từ khai cờ QUALITY_POLICY {@code vtPrototype}/{@code submitSignPin} (biên bản QLCL người lập ký số khi gửi)
     * ⇒ người lập ký chân của mình ngay lúc gửi kể cả khi chưa tới lượt. Đọc cấu hình lỗi ⇒ không bật (ký như cũ), không
     * chặn Gửi duyệt / Phê duyệt.
     */
    boolean initiatorPresign(DocHeader entity) {
        if (objectMapper == null || docTypeConfigService == null || entity.getDocTypeCode() == null) {
            return false;
        }
        try {
            return com.fis.configengine.service.quality.QualityDocumentPolicy.initiatorSignsOwnStep(
                    docTypeConfigService.fetch(entity.getDocTypeCode()).getRules(), objectMapper);
        } catch (RuntimeException e) {
            log.warn("Không đọc được QUALITY_POLICY của {} để xét chân người lập ký trước: {}", entity.getDocTypeCode(),
                    e.getMessage());
            return false;
        }
    }

    private static String nz(String v) {
        return v == null ? "" : v;
    }

    /**
     * Kho xuất phát để tra người ký theo vai × cấp (fis-approval {@code RoleScopeDao}): CHÍNH kho chọn trên form
     * ({@link DocFormWarehouse}), {@code RoleScopeDao} tự leo cây tới cấp của bước. Không có thì {@code ORG_UNIT_ID}. KHÔNG
     * lấy đơn vị công tác của người lập (claim JWT {@code orgUnitId}): đó là đơn vị trung tính, không phải kho ⇒ bước
     * "Thủ kho" không tra ra ai (đo 09/10 trên DEV: "nobody holds role KEEPER at level SITE for unit 6").
     */
    Long signerUnitId(DocHeader entity) {
        Map<String, String> attrs = workflow.getAttrs(entity);
        Warehouse warehouse = formWarehouse.fromAttrs(attrs);
        if (warehouse == null) {
            warehouse = warehouseOfLinkedDocs(entity);
        }
        if (warehouse == null) {
            warehouse = warehouseOfSameContract(entity, attrs);
        }
        return warehouse != null ? warehouse.getId() : entity.getOrgUnitId();
    }

    /**
     * Kho riêng theo bước: bước BPMN khai {@code orgField} (vd BB giao nhận — bên giao {@code DELIVERER_WAREHOUSE_ID},
     * bên nhận {@code RECEIVER_WAREHOUSE_ID}, 2 điểm kho) tra người ký từ kho ở trường đó; bước không khai hoặc trường
     * trống dùng kho chung {@link #signerUnitId}. Đọc quy trình lỗi thì bỏ qua (về kho chung như trước), không chặn thao tác.
     */
    Map<String, Long> stepOrgIds(DocHeader entity, String processKey) {
        if (processKey == null || processKey.isBlank()) {
            return Map.of();
        }
        List<ApprovalStepDefDto> steps;
        try {
            // Ghim version instance đang chạy: orgField đổi ở bản deploy mới không được đổi kho ký của hồ sơ đang đi.
            steps = workflowReadService.definitionSteps(processKey,
                    ApprovalTarget.businessKey(AppConstants.DocOwnerTable.DOC_HEADER, entity.getDocHeaderId()));
        } catch (RuntimeException e) {
            log.warn("Không đọc được bước của quy trình {} để lấy kho theo bước, dùng kho chung: {}", processKey,
                    e.getMessage());
            return Map.of();
        }
        Map<String, String> attrs = null;
        Map<String, Long> result = new HashMap<>();
        for (ApprovalStepDefDto step : steps) {
            String field = step.getOrgField();
            if (field == null || field.isBlank()) {
                continue;
            }
            if (attrs == null) {
                attrs = workflow.getAttrs(entity);
            }
            String value = attrs.get(field.trim());
            Warehouse warehouse = value == null || value.isBlank() ? null
                    : formWarehouse.fromAttrs(Map.of(DocFormWarehouse.WAREHOUSE_KEY, value.trim()));
            if (warehouse != null) {
                result.put(step.getStepKey(), warehouse.getId());
            }
        }
        return result;
    }

    /**
     * Không có kho trên form lẫn chứng từ liên kết ⇒ kho của chứng từ khác cùng Số hợp đồng (biên bản cùng cấp đi trước,
     * gói thầu của QĐ nhập kho), mới nhất trước. Vd BB lắp dựng vận hành trước khi nhập kho: md ẩn Điểm kho, không có ô
     * QĐ/Lệnh ⇒ trước đây hộp Người ký không có ứng viên nào (E2E 13/10).
     */
    private Warehouse warehouseOfSameContract(DocHeader entity, Map<String, String> attrs) {
        String contractNo = attrs == null ? null : attrs.get("CONTRACT_NO");
        if (contractNo == null || contractNo.isBlank()) {
            return null;
        }
        Long selfId = entity.getDocHeaderId() == null ? -1L : entity.getDocHeaderId();
        for (Number id : docHeaderRepository.findWarehouseIdsOfSameContract(contractNo.trim(), selfId)) {
            Warehouse warehouse = formWarehouse.fromAttrs(Map.of(DocFormWarehouse.WAREHOUSE_KEY, String.valueOf(id.longValue())));
            if (warehouse != null) {
                return warehouse;
            }
        }
        return null;
    }

    /**
     * Form không có ô kho (vd BB bàn giao mẫu lương thực: kho ẩn, chỉ chọn "Theo BB lấy mẫu số") ⇒ kho trên form của
     * chứng từ được liên kết ({@code DOC_CROSS_REF}: BB lấy mẫu, QĐ…), theo thứ tự liên kết, đi 1 bước.
     */
    private Warehouse warehouseOfLinkedDocs(DocHeader entity) {
        if (entity.getDocHeaderId() == null) {
            return null;
        }
        for (DocCrossRef ref : crossRefRepository.findByDocHeaderIdOrderByCrossRefIdAsc(entity.getDocHeaderId())) {
            if (ref.getLinkDocHeaderId() == null) {
                continue;
            }
            Warehouse warehouse = docHeaderRepository.findActiveById(ref.getLinkDocHeaderId())
                    .map(linked -> formWarehouse.fromAttrs(workflow.getAttrs(linked)))
                    .orElse(null);
            if (warehouse != null) {
                return warehouse;
            }
        }
        return null;
    }

    /** Biến quy trình khi start — khớp với processVariables(DocHeader) cũ. */
    public Map<String, Object> processVariables(DocHeader entity) {
        Map<String, Object> vars = new HashMap<>();
        vars.put("docHeaderId", entity.getDocHeaderId());
        vars.put("docTypeCode", entity.getDocTypeCode());
        vars.put("docNo", entity.getDocNo());
        vars.put("direction", entity.getDirection());
        vars.put("orgUnitId", entity.getOrgUnitId());
        vars.put("inspectionKind", entity.getInspectionKind());
        return vars;
    }

    /**
     * Ghi kết quả engine lên entity: trạng thái + file hiện hành + ngày duyệt. Người thao tác lấy
     * qua {@link CoreUtils#getUsername()} (đã có sẵn trong {@link com.fis.core.util.CoreUtils}).
     */
    public void apply(DocHeader entity, ApprovalOutcome outcome) {
        boolean wasRejected = AppConstants.ApprovalStatus.REJECTED.equals(entity.getApprovalStatus());
        if (outcome.fileKey() != null) {
            entity.setCurrentFileKey(outcome.fileKey());
        }
        if (outcome.processInstanceId() != null) {
            entity.setProcessInstanceId(outcome.processInstanceId());
        }
        switch (outcome.state()) {
            case PENDING -> entity.setApprovalStatus(AppConstants.ApprovalStatus.PENDING);
            case APPROVED -> {
                entity.setApprovalStatus(AppConstants.ApprovalStatus.APPROVED);
                entity.setApprovedDate(LocalDate.now(ZoneId.systemDefault()));
                if (replacementGuard != null) {
                    replacementGuard.onApproved(entity);
                }
                if (branchKeys != null) {
                    branchKeys.assign(entity);
                }
            }
            case REJECTED -> {
                entity.setApprovalStatus(AppConstants.ApprovalStatus.REJECTED);
                // Điểm duy nhất đặt Từ chối (từ chối ký trong hệ thống + hệ thống thứ 3 trả từ chối): giữ ngày/người cho
                // cột Ngày xử lý của danh sách (quy-uoc-ql-nk.md — Từ chối = ngày từ chối).
                entity.setRejectedAt(LocalDateTime.now(ZoneId.systemDefault()));
                entity.setRejectedBy(CoreUtils.getUsername()); // callback hệ thống thứ 3: không có người dùng ⇒ NULL
            }
        }
        // Phiếu nhập vào / ra khỏi Từ chối: chứng từ serial của nó Hủy theo phiếu / tính lại (nhap-hang-vao-kho.md:124)
        if (serialProgress != null && (outcome.state() == ApprovalOutcome.State.REJECTED || wasRejected)) {
            serialProgress.onVoucherStatusChanged(entity);
        }
    }

    private String currentUsername(DocHeader entity) {
        String u = CoreUtils.getUsername();
        if ((u == null || u.isBlank()) && entity.getCreatedBy() != null && !entity.getCreatedBy().isBlank()) {
            return entity.getCreatedBy();
        }
        return u;
    }
}
