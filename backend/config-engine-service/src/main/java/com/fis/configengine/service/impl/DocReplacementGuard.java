package com.fis.configengine.service.impl;

import com.business.common.service.support.DocExecutionConfig;

import com.fis.configengine.constants.AppConstants;
import com.fis.configengine.entity.DocHeader;
import com.fis.configengine.repository.DocHeaderRepository;
import com.fis.core.helper.MessageHelper;
import com.fis.core.util.CoreUtils;
import com.fis.datapermission.context.DataScopeContext;
import jakarta.validation.ValidationException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * "Một văn bản còn hiệu lực cho mỗi nhánh" (quan-ly-van-ban.md §Ràng buộc khi lưu mục 3; 0-thiet-ke-tong-quan.md §4.3.2):
 * với Quyết định nhập thuộc loại có Số văn bản căn cứ ({@code DOC_EXECUTION_CONFIG.replacement.kinds}) và đã điền căn cứ,
 * bộ ba <b>Loại văn bản · Số văn bản căn cứ · Đơn vị ban hành</b> là khoá ghép nhánh. Loại văn bản so theo nhóm tương
 * đương (AP_DOMAIN {@code IMPORT_BRANCH_KIND_GROUP} — Công văn nhập hàng cấp Chi cục ≡ QĐ giao nhiệm vụ, vòng 13 Q2).
 * <ul>
 *   <li><b>Lưu</b>: đã có bản <i>Đã duyệt</i> cùng khoá mà ô <i>Văn bản bị thay thế</i> trống ⇒ không cho lưu.</li>
 *   <li><b>Gửi duyệt</b>: như lưu, thêm: đã có bản <i>Chờ duyệt</i> cùng khoá ⇒ không cho gửi.</li>
 *   <li><b>Bản thay thế Đã duyệt</b>: bản bị thay thế (DOC_CROSS_REF {@code REPLACED_DOC}, ghi từ ô Văn bản bị thay thế)
 *   chuyển <i>Hết hiệu lực</i> — trừ QĐ sinh nhánh có lưới Chi cục (QĐ cấp Cục gốc cây, BA chốt vòng 6: cả 2 bản là gốc
 *   ngang cấp, xem {@link DocReplacementResolver}) và loại khai {@code replacement.keep-approved-doc-types} (md nhập 30/10/2026:
 *   bản cũ giữ Đã duyệt, chỉ "đã bị thay thế" — {@link DocReplacementResolver#isRetired}).</li>
 * </ul>
 * Đọc JDBC ngoài phân quyền dữ liệu: bản trùng khoá của đơn vị khác vẫn phải thấy.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DocReplacementGuard {

    private static final String SAME_KEY_SQL = """
            SELECT h.DOC_HEADER_ID, h.DOC_NO, h.APPROVAL_STATUS FROM DOC_HEADER h
             WHERE h.DOC_TYPE_CODE = :code AND h.DIRECTION = 'IMPORT' AND h.STATUS = 1 AND h.DOC_HEADER_ID <> :self
               AND h.APPROVAL_STATUS IN (:statuses)
               AND EXISTS (SELECT 1 FROM DOC_ATTR a WHERE a.DOC_HEADER_ID = h.DOC_HEADER_ID
                             AND a.FIELD_KEY = :kindKey AND TRIM(a.VALUE) IN (:kinds))
               AND EXISTS (SELECT 1 FROM DOC_ATTR a WHERE a.DOC_HEADER_ID = h.DOC_HEADER_ID
                             AND a.FIELD_KEY = :basisKey AND TRIM(a.VALUE) IN (:bases))
               AND EXISTS (SELECT 1 FROM DOC_ATTR a WHERE a.DOC_HEADER_ID = h.DOC_HEADER_ID
                             AND a.FIELD_KEY = :issuerKey AND TRIM(a.VALUE) = :issuer)
             ORDER BY h.DOC_HEADER_ID""";

    private final NamedParameterJdbcTemplate jdbc;
    private final DocExecutionConfig exec;
    private final DocReplacementResolver replacement;
    private final DocBranchScope branchScope;
    private final DocWorkflowSupport workflow;
    private final DocHeaderRepository docHeaderRepository;
    private final MessageHelper messageHelper;

    /** Luật nhánh nhập bật theo AP_DOMAIN (vòng 8–9); null khi dựng tay trong test = mọi luật mới tắt. */
    private DocBranchKinds branchKinds;

    @Autowired(required = false)
    void setBranchKinds(DocBranchKinds branchKinds) {
        this.branchKinds = branchKinds;
    }

    /** Loại chứng từ Quyết định nhập áp luật. */
    private String docTypes() {
        return exec.text("replacement.doc-types");
    }

    /** Loại văn bản ({@code kind-field}) có Số văn bản căn cứ — chỉ các loại này bị chặn trùng khoá. */
    private String kinds() {
        return exec.text("replacement.kinds");
    }

    private String kindField() {
        return exec.text("replacement.kind-field");
    }

    private String basisField() {
        return exec.text("replacement.basis-field");
    }

    private String issuerField() {
        return exec.text("replacement.issuer-field");
    }

    private String replacedField() {
        return exec.text("replacement.replaced-field");
    }

    /** Lưu: bản Đã duyệt cùng khoá ⇒ bắt buộc chọn Văn bản bị thay thế. {@code attrs} = bản đã gộp. */
    public void validateSave(String docTypeCode, String direction, Long selfId, Map<String, String> attrs) {
        Optional<Key> key = keyOf(docTypeCode, direction, attrs);
        if (key.isEmpty()) {
            return;
        }
        requireBasisNotReplaced(selfId, key.get().basis());
        if (!blank(attrs.get(replacedField()))) {
            return;
        }
        List<Map<String, Object>> approved = sameKey(docTypeCode, selfId, key.get(),
                List.of(AppConstants.ApprovalStatus.APPROVED));
        if (!approved.isEmpty()) {
            throw error("businessMinutes.replacement.required", approved.getFirst().get("DOC_NO"));
        }
    }

    /** Gửi duyệt: như lưu, và không có bản Chờ duyệt cùng khoá (đợi bản kia được duyệt / từ chối). */
    public void validateSubmit(DocHeader entity, Map<String, String> attrs) {
        if (entity == null) {
            return;
        }
        validateSave(entity.getDocTypeCode(), entity.getDirection(), entity.getDocHeaderId(), attrs);
        Optional<Key> key = keyOf(entity.getDocTypeCode(), entity.getDirection(), attrs);
        if (key.isEmpty()) {
            return;
        }
        List<Map<String, Object>> pending = sameKey(entity.getDocTypeCode(), entity.getDocHeaderId(), key.get(),
                List.of(AppConstants.ApprovalStatus.PENDING));
        if (!pending.isEmpty()) {
            throw error("businessMinutes.replacement.pendingExists", pending.getFirst().get("DOC_NO"));
        }
    }

    /**
     * Bản thay thế vừa Đã duyệt: các bản nó thay thế trực tiếp (đang Đã duyệt) chuyển Hết hiệu lực, trừ QĐ có lưới Chi cục
     * (QĐ sinh nhánh cấp Cục). Gọi ở điểm duy nhất đặt Đã duyệt ({@code DocApprovalEngineAdapter#apply}).
     */
    public void onApproved(DocHeader entity) {
        if (entity == null || entity.getDocHeaderId() == null || !codes(docTypes()).contains(upper(entity.getDocTypeCode()))) {
            return;
        }
        String expired = replacement.catalog().expired().stream().sorted().findFirst().orElse(null);
        if (expired == null) {
            log.warn("Không có mã trạng thái Hết hiệu lực (AP_DOMAIN APPROVE_STATUS_ROLE=EXPIRED) — bỏ chuyển bản bị thay thế");
            return;
        }
        for (Long oldId : replacement.replacedIdsOf(entity.getDocHeaderId())) {
            DataScopeContext.runUnscoped(() -> docHeaderRepository.findActiveById(oldId)).ifPresent(old -> {
                if (!AppConstants.ApprovalStatus.APPROVED.equals(old.getApprovalStatus())) {
                    return;
                }
                if (!branchScope.branchGridIds(workflow.getGridAttrs(old.getDocHeaderId())).isEmpty()) {
                    log.info("Bản bị thay thế {} là QĐ sinh nhánh (có lưới Chi cục) — giữ Đã duyệt, gốc ngang cấp", old.getDocNo());
                    return;
                }
                // Loại khai replacement.keep-approved-doc-types: bản cũ giữ Đã duyệt, chỉ là "đã bị thay thế" (md 30/10/2026)
                if (replacement.keepsApproved(old)) {
                    log.info("Văn bản thay thế {} Đã duyệt ⇒ bản cũ {} giữ Đã duyệt (đã bị thay thế)", entity.getDocNo(),
                            old.getDocNo());
                    return;
                }
                old.setApprovalStatus(expired);
                old.setUpdatedBy(CoreUtils.getUsername());
                old.setUpdatedAt(LocalDateTime.now(ZoneId.systemDefault()));
                docHeaderRepository.save(old);
                log.info("Văn bản thay thế {} Đã duyệt ⇒ bản cũ {} (id={}) chuyển {}", entity.getDocNo(), old.getDocNo(),
                        old.getDocHeaderId(), expired);
            });
        }
    }

    /**
     * Vòng 8 Q7 ({@code BASIS_NOT_REPLACED}, quan-ly-van-ban.md:66, 0-thiet-ke-tong-quan.md:386): văn bản căn cứ đã có bản
     * thay thế Đã duyệt (QĐ Cục cũ giữ Đã duyệt làm gốc ngang cấp) thì không chọn làm Số văn bản căn cứ nữa — luôn căn cứ
     * bản mới. Sửa văn bản mà không đổi căn cứ thì không kiểm lại.
     */
    private void requireBasisNotReplaced(Long selfId, String basis) {
        if (!ruleOn(DocBranchKinds.Rule.BASIS_NOT_REPLACED)) {
            return;
        }
        if (selfId != null && basis.equals(trim(workflow.getAttrsByDocHeaderIds(List.of(selfId))
                .getOrDefault(selfId, Map.of()).get(basisField())))) {
            return;
        }
        for (DocHeader doc : basisDocs(basis)) {
            replacement.successors(doc.getDocHeaderId()).stream()
                    .filter(next -> AppConstants.ApprovalStatus.APPROVED.equals(next.getApprovalStatus()))
                    .reduce((first, second) -> second)
                    .ifPresent(next -> {
                        throw error("businessMinutes.replacement.basisReplaced", basis, next.getDocNo());
                    });
        }
    }

    /** Văn bản nhập còn hiệu lực mang số {@code docNo}. */
    private List<DocHeader> basisDocs(String docNo) {
        return DataScopeContext.runUnscoped(() -> docHeaderRepository
                        .findByDirectionAndDocNoOrderByDocHeaderIdDesc(AppConstants.Direction.IMPORT, docNo)).stream()
                .filter(h -> AppConstants.Status.isActive(h.getStatus()))
                .toList();
    }

    /**
     * Số căn cứ coi là cùng khoá: chính nó, và — khi bật {@code REPLACEMENT_ACROSS_BASIS_VERSIONS} (vòng 9 Q3) — số của mọi
     * bản trong chuỗi thay thế của văn bản căn cứ. Văn bản căn cứ QĐ Cục mới mà Chi cục đã có văn bản cùng loại dưới QĐ Cục
     * cũ thì phải chọn Văn bản bị thay thế để nối nhánh cũ.
     */
    private List<String> basisFamily(String basis) {
        Set<String> family = new LinkedHashSet<>(List.of(basis));
        if (!ruleOn(DocBranchKinds.Rule.REPLACEMENT_ACROSS_BASIS_VERSIONS)) {
            return new ArrayList<>(family);
        }
        for (DocHeader doc : basisDocs(basis)) {
            replacement.predecessors(doc.getDocHeaderId()).forEach(v -> addNo(family, v));
            replacement.successors(doc.getDocHeaderId()).forEach(v -> addNo(family, v));
        }
        return new ArrayList<>(family);
    }

    private static void addNo(Set<String> family, DocHeader version) {
        if (!blank(version.getDocNo())) {
            family.add(version.getDocNo().trim());
        }
    }

    private boolean ruleOn(DocBranchKinds.Rule rule) {
        return branchKinds != null && branchKinds.on(rule);
    }

    /** {@code kinds} = Loại văn bản cùng nhóm ghép nhánh ({@link DocBranchKinds#equivalentKinds}), gồm chính nó. */
    private record Key(Set<String> kinds, String basis, String issuer) {
    }

    private Optional<Key> keyOf(String docTypeCode, String direction, Map<String, String> attrs) {
        if (attrs == null || !AppConstants.Direction.IMPORT.equals(direction)
                || !codes(docTypes()).contains(upper(docTypeCode))) {
            return Optional.empty();
        }
        String kind = trim(attrs.get(kindField()));
        String basis = trim(attrs.get(basisField()));
        String issuer = trim(attrs.get(issuerField()));
        if (kind == null || basis == null || issuer == null || !list(kinds()).contains(kind)) {
            return Optional.empty();
        }
        // Vòng 13 Q2: Công văn nhập hàng cấp Chi cục và QĐ giao nhiệm vụ cùng một nhánh ⇒ nhóm IMPORT_BRANCH_KIND_GROUP
        Set<String> sameBranchKinds = branchKinds == null ? Set.of(kind) : branchKinds.equivalentKinds(kind);
        return Optional.of(new Key(sameBranchKinds.isEmpty() ? Set.of(kind) : sameBranchKinds, basis, issuer));
    }

    private List<Map<String, Object>> sameKey(String docTypeCode, Long selfId, Key key, List<String> statuses) {
        Map<String, Object> p = new HashMap<>();
        p.put("code", docTypeCode.trim());
        p.put("self", selfId == null ? -1L : selfId);
        p.put("statuses", statuses);
        p.put("kindKey", kindField());
        p.put("kinds", key.kinds());
        p.put("basisKey", basisField());
        p.put("bases", basisFamily(key.basis()));
        p.put("issuerKey", issuerField());
        p.put("issuer", key.issuer());
        return jdbc.queryForList(SAME_KEY_SQL, p);
    }

    private ValidationException error(String code, Object... args) {
        return new ValidationException(messageHelper.getMessage(code, args));
    }

    private static Set<String> codes(String csv) {
        return list(csv).stream().map(DocReplacementGuard::upper).collect(Collectors.toSet());
    }

    private static List<String> list(String csv) {
        return csv == null ? List.of() : Arrays.stream(csv.split(",")).map(String::trim).filter(s -> !s.isEmpty()).toList();
    }

    private static String upper(String s) {
        return s == null ? "" : s.trim().toUpperCase(java.util.Locale.ROOT);
    }

    private static String trim(String s) {
        return blank(s) ? null : s.trim();
    }

    private static boolean blank(String s) {
        return s == null || s.isBlank();
    }
}
