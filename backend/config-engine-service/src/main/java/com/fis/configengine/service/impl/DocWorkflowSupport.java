package com.fis.configengine.service.impl;

import com.fis.configengine.service.DocSignatureService;
import com.fis.configengine.dto.DocCrossRefDto;
import com.fis.configengine.dto.DocSignatureDto;
import com.fis.configengine.entity.DocHeader;
import com.fis.configengine.entity.DocSignature;
import com.fis.configengine.repository.DocSignatureRepository;
import com.fis.core.util.CoreUtils;
import com.fis.common.util.ValidationUtils;
import com.fis.core.helper.MessageHelper;
import com.fis.configengine.constants.AppConstants;
import com.fis.configengine.service.DocAttrService;
import com.fis.configengine.service.DocExtraService;
import com.fis.configengine.service.DocGridAttrEnricher;
import com.fis.configengine.service.DocGridAttrService;
import jakarta.validation.ValidationException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Phần dùng chung của luồng duyệt chứng từ nhập hàng (Dự thảo → Chờ duyệt → Đã duyệt / Từ chối,
 * Đã duyệt → Đã hủy) và của thao tác nhân bản.
 *
 * <p>Vì sao tách ra: 5 chứng từ (QUYẾT ĐỊNH · LỆNH · PHIẾU · BẢNG KÊ · BIÊN BẢN) có <b>cùng</b> luật
 * chuyển trạng thái nhưng entity khác nhau và KHÔNG có interface chung (FK là raw id, không
 * {@code @ManyToOne} — CLAUDE.md §6). Nếu để mỗi service tự viết thì luật duyệt nằm 5 chỗ, sửa 1 chỗ
 * là lệch. Ở đây chỉ giữ phần <i>kiểm tra + phụ trợ</i>; việc set trạng thái vẫn do từng service làm
 * trên entity của nó.</p>
 *
 * <p>{@code messagePrefix} là tiền tố message key của chứng từ (`docOrder`, `docTallySheet`…), khớp
 * quy ước key ở §14 CLAUDE.md.</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DocWorkflowSupport {

    /** Dòng ký do hệ thống thứ 3 gửi về ({@code DocExtSignCallbackService}) — không phải người ký nội bộ. */
    private static final String EXTERNAL_SIDE = "EXTERNAL";

    private final MessageHelper messageHelper;
    private final DocSignatureService docSignatureService;
    private final DocExtraService docExtraService;
    private final DocAttrService docAttrService;
    private final DocGridAttrService docGridAttrService;
    private final DocGridAttrEnricher docGridAttrEnricher;
    private final DocSignatureRepository docSignatureRepository;

    /** Đệm đọc theo lượt (cây tiến trình, danh sách, xuất); null khi dựng tay trong test = đọc thẳng như cũ. */
    private DocReadCache readCache;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    void setReadCache(DocReadCache readCache) {
        this.readCache = readCache;
    }

    /** Trạng thái hiệu lực: bản ghi cũ chưa set thì coi như Dự thảo. */
    public String effectiveStatus(String status) {
        return ValidationUtils.isNullOrEmpty(status) ? AppConstants.ApprovalStatus.DRAFT : status;
    }

    /**
     * Chặn hành động khi bản ghi không ở trạng thái mong đợi.
     *
     * @throws ValidationException 400 kèm message nghiệp vụ (không để vỡ thành 500)
     */
    public void requireStatus(String messagePrefix, String currentStatus, String expected) {
        String current = effectiveStatus(currentStatus);
        if (!expected.equals(current)) {
            throw new ValidationException(messageHelper.getMessage(
                    messagePrefix + ".validation.status.invalidTransition", statusLabel(current), statusLabel(expected)));
        }
    }

    /**
     * Tên trạng thái người dùng thấy trên màn hình ("Chờ duyệt"), không phải mã lưu DB ("ChoDuyet").
     * Mã lạ chưa khai nhãn thì trả nguyên mã — {@link MessageHelper} trả lại chính key khi thiếu.
     */
    public String statusLabel(String status) {
        String key = "approvalStatus." + status;
        String label = messageHelper.getMessage(key);
        return label == null || label.equals(key) ? status : label;
    }

    /**
     * Chặn hành động khi bản ghi không nằm trong tập trạng thái cho phép.
     *
     * <p>Dùng cho SỬA: tài liệu cho sửa bản ghi <b>Dự thảo</b>, và một số loại chứng từ còn cho sửa
     * bản <b>Từ chối</b> để lập lại (quy-uoc-ql-nk.md §3). Hàm này chỉ kiểm trạng thái; loại nào được
     * sửa bản Từ chối do {@code DocTypePolicyService#allowEditOnReject} quyết định.</p>
     */
    public void requireStatusIn(String messagePrefix, String currentStatus, String... expected) {
        String current = effectiveStatus(currentStatus);
        for (String allowed : expected) {
            if (allowed.equals(current)) {
                return;
            }
        }
        String expectedLabels = java.util.Arrays.stream(expected)
                .map(this::statusLabel)
                .collect(java.util.stream.Collectors.joining(" " + messageHelper.getMessage("approvalStatus.or") + " "));
        throw new ValidationException(messageHelper.getMessage(
                messagePrefix + ".validation.status.invalidTransition", statusLabel(current), expectedLabels));
    }

    /** Hủy chứng từ đã duyệt: lý do là BẮT BUỘC (tài liệu nghiệp vụ mục "Hủy chứng từ"). */
    public void requireCancelReason(String messagePrefix, String reason) {
        if (ValidationUtils.isBlank(reason)) {
            throw new ValidationException(
                    messageHelper.getMessage(messagePrefix + ".validation.cancelReason.required"));
        }
    }

    /**
     * Hủy chứng từ Đã duyệt: chỉ người ký bước cuối trong hệ thống được thao tác (md LNK/BKCH/PNK/BBGN — "chỉ người
     * đang ở cấp phê duyệt gần nhất"). Chứng từ trình ký bên ngoài (không có dòng ký nội bộ) không giới hạn thêm.
     */
    public void requireLastSigner(String messagePrefix, Long docHeaderId) {
        String lastSigner = lastSigner(docHeaderId);
        if (ValidationUtils.isBlank(lastSigner)) {
            return;
        }
        if (!lastSigner.equalsIgnoreCase(CoreUtils.getUsername())) {
            throw new ValidationException(
                    messageHelper.getMessage(messagePrefix + ".validation.cancel.notLastSigner", lastSigner));
        }
    }

    /** Người ký bước cuối trong hệ thống (bỏ chân ký bên ngoài); null khi chưa có ai ký trong hệ thống. */
    public String lastSigner(Long docHeaderId) {
        String signer = docSignatureRepository
                .findByOwnerTableAndOwnerIdOrderBySignOrderAscIdAsc(AppConstants.DocOwnerTable.DOC_HEADER, docHeaderId)
                .stream()
                .filter(s -> AppConstants.SignResult.SIGNED.equals(s.getSignResult())
                        && !EXTERNAL_SIDE.equalsIgnoreCase(s.getSignSide()))
                .max(Comparator.comparing(DocSignature::getSignedAt, Comparator.nullsFirst(Comparator.<LocalDateTime>naturalOrder())))
                .map(s -> ValidationUtils.isBlank(s.getUpdatedBy()) ? s.getCreatedBy() : s.getUpdatedBy())
                .orElse(null);
        return ValidationUtils.isBlank(signer) ? null : signer;
    }

    /**
     * Ghi 2 lưới con CÒN LẠI sau khi bỏ bảng chứng từ cũ (22/09): chữ ký + liên kết chứng từ.
     * {@code null} = client không gửi lưới đó nên GIỮ NGUYÊN dữ liệu cũ (khác danh sách rỗng = xoá sạch).
     *
     * <p>Hết tham số {@code ownerTable} từ 2026-09-22: DDL bỏ khoá đa hình, cả 2 bảng con nay gắn
     * thẳng {@code DOC_HEADER_ID}.</p>
     */
    public void saveChildren(Long docHeaderId, List<DocSignatureDto> signatures,
                             List<DocCrossRefDto> crossRefs) {
        if (signatures != null) {
            docSignatureService.replaceSignatures(docHeaderId, signatures);
        }
        if (crossRefs != null) {
            docExtraService.replaceLinks(docHeaderId, crossRefs);
        }
    }

    /**
     * Ghi trường động theo config-field (2026-09-23) — {@code attrs} upsert-theo-key,
     * {@code gridAttrs} thay-thế-toàn-bộ theo từng gridKey. Xem javadoc {@code DocAttrService}/
     * {@code DocGridAttrService} về lý do 2 cơ chế khác nhau.
     * 
     * <p>2026-10-15: Auto-fill field SQL readonly trong grid (enrich trước khi lưu).
     */
    public void saveDynamicFields(String docTypeCode, Long docHeaderId, Map<String, String> attrs,
                                  Map<String, List<Map<String, String>>> gridAttrs) {
        docAttrService.upsertAttrs(docHeaderId, withoutHeaderAttrs(attrs));
        // Auto-fill field SQL readonly trong grid
        Map<String, List<Map<String, String>>> enrichedGridAttrs = 
                docGridAttrEnricher.enrichGridAttrs(docTypeCode, gridAttrs);
        docGridAttrService.replaceGridAttrs(docHeaderId, enrichedGridAttrs);
    }

    // ─── Khoá STORAGE=HEADER đi trong attrs ──────────────────────────────────────────────────────
    // Form động gửi MỌI trường đầu form trong `attrs` theo FIELD_KEY, và luật DOC_FIELD_RULE.APPLY_WHEN
    // ("INSPECTION_KIND = '2'") cũng đọc từ `attrs`. Nhưng INSPECTION_KIND khai STORAGE=HEADER: giá trị
    // phải nằm ở cột DOC_HEADER để lọc danh sách / Tra cứu nhật ký bảo quản truy vấn bằng SQL được.
    // ⇒ ghi: tách khỏi attrs vào cột · đọc: trả lại vào attrs. Trước 06/10 khoá này rơi vào DOC_ATTR,
    // còn cột thì entity không map — lọc theo Loại kiểm tra hỏng.

    /** FIELD_KEY của Loại kiểm tra — trùng tên cột DOC_HEADER.INSPECTION_KIND. */
    public static final String INSPECTION_KIND = "INSPECTION_KIND";

    /**
     * Chép khoá STORAGE=HEADER từ {@code attrs} sang cột của {@code entity}. Khoá VẮNG = giữ nguyên
     * giá trị cũ (cùng luật {@code upsertAttrs}); có mặt mà rỗng = xoá. Gọi SAU khi đã kiểm/áp chính
     * sách trường (READONLY_WHEN có thể bỏ khoá khỏi attrs).
     */
    public static void applyHeaderAttrs(DocHeader entity, Map<String, String> attrs) {
        if (attrs != null && attrs.containsKey(INSPECTION_KIND)) {
            String value = attrs.get(INSPECTION_KIND);
            entity.setInspectionKind(ValidationUtils.isBlank(value) ? null : value.trim());
        }
    }

    /** Trường động của chứng từ = DOC_ATTR + các khoá STORAGE=HEADER lấy từ cột. */
    public Map<String, String> getAttrs(DocHeader entity) {
        java.util.function.Supplier<Map<String, String>> fromDb = () -> docAttrService.getAttrs(entity.getDocHeaderId());
        return withHeaderAttrs(readCache == null ? fromDb.get() : readCache.attrs(entity.getDocHeaderId(), fromDb),
                entity.getInspectionKind());
    }

    /**
     * Gộp giá trị cột vào {@code attrs}. Cột là nguồn DUY NHẤT: DOC_ATTR có thể còn bản ghi cũ trước
     * 06/10 (migrate-261006-inspection-kind-doc-attr-sang-cot.sql dọn) — cột rỗng thì bỏ cả bản đó,
     * không thì xoá giá trị trên form xong đọc lại vẫn hiện số cũ.
     */
    public static Map<String, String> withHeaderAttrs(Map<String, String> attrs, String inspectionKind) {
        if (inspectionKind == null && (attrs == null || !attrs.containsKey(INSPECTION_KIND))) {
            return attrs;
        }
        Map<String, String> merged = new LinkedHashMap<>(attrs == null ? Map.of() : attrs);
        if (inspectionKind == null) {
            merged.remove(INSPECTION_KIND);
        } else {
            merged.put(INSPECTION_KIND, inspectionKind);
        }
        return merged;
    }

    private static Map<String, String> withoutHeaderAttrs(Map<String, String> attrs) {
        if (attrs == null || !attrs.containsKey(INSPECTION_KIND)) {
            return attrs;
        }
        Map<String, String> rest = new LinkedHashMap<>(attrs);
        rest.remove(INSPECTION_KIND);
        return rest;
    }

    public List<DocSignatureDto> getSignatures(Long docHeaderId) {
        return docSignatureService.getSignatures(docHeaderId);
    }

    public List<DocCrossRefDto> getCrossRefs(Long docHeaderId) {
        return docExtraService.getLinks(docHeaderId);
    }

    public Map<Long, Map<String, String>> getAttrsByDocHeaderIds(List<Long> docHeaderIds) {
        return docAttrService.getAttrsByDocHeaderIds(docHeaderIds);
    }

    /** Như {@link #getAttrsByDocHeaderIds(List)} nhưng chỉ các khoá {@code fieldKeys} (DOC_ATTR). */
    public Map<Long, Map<String, String>> getAttrsByDocHeaderIds(List<Long> docHeaderIds, java.util.Set<String> fieldKeys) {
        return docAttrService.getAttrsByDocHeaderIds(docHeaderIds, fieldKeys);
    }

    public Map<String, List<Map<String, String>>> getGridAttrs(Long docHeaderId) {
        return readCache == null ? docGridAttrService.getGridAttrs(docHeaderId)
                : readCache.grids(docHeaderId, () -> docGridAttrService.getGridAttrs(docHeaderId));
    }

    public Map<Long, Map<String, List<Map<String, String>>>> getGridAttrsByDocHeaderIds(List<Long> docHeaderIds) {
        return docGridAttrService.getGridAttrsByDocHeaderIds(docHeaderIds);
    }
}
