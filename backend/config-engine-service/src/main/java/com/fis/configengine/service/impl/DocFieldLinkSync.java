package com.fis.configengine.service.impl;

import com.business.common.service.support.DocExecutionConfig;

import com.fis.common.util.ValidationUtils;
import com.fis.configengine.constants.AppConstants;
import com.fis.configengine.dto.DocFieldOptionDto;
import com.fis.configengine.entity.DocCrossRef;
import com.fis.configengine.entity.DocFieldKey;
import com.fis.configengine.entity.DocHeader;
import com.fis.configengine.entity.DocTypeField;
import com.fis.configengine.repository.DocCrossRefRepository;
import com.fis.configengine.repository.DocFieldKeyRepository;
import com.fis.configengine.repository.DocHeaderRepository;
import com.fis.configengine.repository.DocTypeFieldRepository;
import com.fis.configengine.repository.DocTypeRepository;
import com.fis.configengine.service.DocFieldOptionService;
import com.fis.core.helper.MessageHelper;
import com.fis.core.util.CoreUtils;
import com.fis.datapermission.context.DataScopeContext;
import jakarta.validation.ValidationException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

import static com.fis.configengine.constants.AppConstants.ExecutionStatus.DECISION_LINK_TYPE;

/**
 * Trường liên kết chứng từ ở vùng đầu form: kiểm giá trị thuộc danh sách chọn, và ghi {@code DOC_CROSS_REF} theo giá trị
 * trường — giá trị trường là nguồn đúng, cross-ref đi theo nó. Vai của ô theo thứ tự ưu tiên (xem
 * {@link #effectiveLinkType}): {@code DOC_TYPE_FIELD.LINK_TYPE} (riêng loại chứng từ; {@code NONE} = không liên kết) &gt;
 * {@code DOC_FIELD_KEY.LINK_TYPE} (dùng chung) &gt; không liên kết. Không còn vai mặc định trong code: ví dụ Quyết định
 * xuất hàng khai {@code DECISION_NO} = NONE (số của chính nó) và {@code PARENT_DECISION_NO} = DECISION ở cấu hình loại.
 * Chỉ ghi liên kết khi chiều là IMPORT hoặc EXPORT.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DocFieldLinkSync {

    private static final String SOURCE_KIND_SQL = "SQL";
    /** Vai tắt liên kết ở cấu hình (DOC_TYPE_FIELD / DOC_FIELD_KEY.LINK_TYPE). */
    public static final String NO_LINK = "NONE";
    /** Cùng độ dài tối đa DOC_CROSS_REF.LINK_TYPE; giá trị lạ không được làm hỏng bảng liên kết. */
    private static final java.util.regex.Pattern LINK_TYPE_FORMAT = java.util.regex.Pattern.compile("\\w{1,30}");

    private final DocFieldKeyRepository docFieldKeyRepository;
    private final DocExecutionConfig exec;
    private final DocTypeRepository docTypeRepository;
    private final DocTypeFieldRepository docTypeFieldRepository;
    private final DocCrossRefRepository docCrossRefRepository;
    private final DocHeaderRepository docHeaderRepository;
    private final DocFieldOptionService docFieldOptionService;
    private final MessageHelper messageHelper;

    /** Đệm đọc theo lượt (cấu hình trường liên kết theo loại); null khi dựng tay trong test = đọc thẳng. */
    private DocReadCache readCache;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    void setReadCache(DocReadCache readCache) {
        this.readCache = readCache;
    }

    /**
     * Giá trị trường liên kết có nguồn SQL phải nằm trong danh sách chọn tính theo ô cha (DEPENDS_ON) — vd Số QĐ cấp
     * trên phải đúng loại theo Loại quyết định (luật nằm ở câu SQL cấu hình, không viết cứng ở đây).
     * Chỉ kiểm khi giá trị khác {@code baseline} (bản đã lưu / bản gốc khi nhân bản): dữ liệu nguồn đổi về sau
     * không chặn sửa các ô khác của chứng từ cũ.
     */
    public void validate(String docTypeCode, String direction, Map<String, String> attrs,
                         Map<String, String> baseline) {
        validate(docTypeCode, direction, attrs, baseline, null);
    }

    /**
     * Như {@link #validate(String, String, Map, Map)}, kèm ngữ cảnh lưu ({@link DocAutoFieldVerifier#context}: chiều,
     * hình thức, menu, loại hàng) — cùng bộ tham số FE gửi khi lấy danh sách chọn. Ô cha khai dạng tuỳ chọn
     * ({@code KEY?}) lấy ở ô đầu form, không có thì ở ngữ cảnh; {@code DIRECTION} luôn có (theo {@code direction}).
     */
    public void validate(String docTypeCode, String direction, Map<String, String> attrs,
                         Map<String, String> baseline, Map<String, String> context) {
        Map<String, String> ctx = new HashMap<>(context == null ? Map.of() : context);
        if (!ValidationUtils.isBlank(direction)) {
            ctx.putIfAbsent("DIRECTION", direction.trim().toUpperCase(java.util.Locale.ROOT));
        }
        Map<String, LinkField> fields = linkFields(docTypeCode, direction, attrs);
        for (LinkField lf : fields.values()) {
            validateLinkField(docTypeCode, lf, attrs, baseline, ctx);
        }
    }

    private void validateLinkField(String docTypeCode, LinkField lf, Map<String, String> attrs,
                                   Map<String, String> baseline, Map<String, String> context) {
        String value = attrs.get(lf.field().getFieldKey());
        if (ValidationUtils.isBlank(value)
                || (baseline != null && Objects.equals(value, baseline.get(lf.field().getFieldKey())))
                || !SOURCE_KIND_SQL.equalsIgnoreCase(sourceKind(lf))) {
            return;
        }
        List<DocFieldOptionDto> options = docFieldOptionService.getOptions(
                docTypeCode, lf.field().getFieldKey(), null, parentParams(lf.field(), attrs, context));
        int maxRows = DocFieldOptionService.maxRowsFor(lf.field());
        if (options.size() >= maxRows) {
            log.warn("Bỏ kiểm trường liên kết {}: danh sách chọn đủ {} dòng, có thể đã bị cắt",
                    lf.field().getFieldKey(), maxRows);
            return;
        }
        boolean allowed = options.stream().anyMatch(o -> value.trim().equals(o.getValue()));
        if (!allowed) {
            throw new ValidationException(messageHelper.getMessage(
                    "businessMinutes.validation.link.notInOptions", label(lf), value));
        }
    }

    /**
     * Ghi {@code DOC_CROSS_REF} của mọi vai liên kết có trong {@code attrs}. Ô trống bỏ qua; vai có mặt mà mọi ô
     * trống thì xoá hết liên kết của vai đó.
     */
    public void syncLinks(String docTypeCode, Long docHeaderId, String direction, Map<String, String> attrs) {
        Map<String, LinkField> fields = linkFields(docTypeCode, direction, attrs);
        if (fields.isEmpty()) {
            return;
        }
        Map<String, List<String>> valuesByLinkType = new LinkedHashMap<>();
        for (LinkField lf : fields.values()) {
            List<String> values = valuesByLinkType.computeIfAbsent(lf.linkType(), k -> new ArrayList<>());
            String value = attrs.get(lf.field().getFieldKey());
            if (!ValidationUtils.isBlank(value)) {
                values.add(value.trim());
            }
        }
        String username = CoreUtils.getUsername();
        LocalDateTime now = LocalDateTime.now(ZoneId.systemDefault());
        valuesByLinkType.forEach((linkType, docNos) ->
                writeLinks(new LinkWrite(docHeaderId, direction, linkType, docNos), username, now));
        log.info("Ghi liên kết theo trường: docHeaderId={}, vai={}", docHeaderId, valuesByLinkType.keySet());
    }

    /** Liên kết của 1 vai trên 1 chứng từ, theo đúng thứ tự trường (SEQ_NO = vị trí, từ 1). */
    private record LinkWrite(Long docHeaderId, String direction, String linkType, List<String> docNos) {
    }

    /**
     * Dòng đã lưu cùng SEQ_NO chỉ cập nhật khi đổi chứng từ trỏ tới (giữ CREATED_*), thiếu thì thêm, thừa thì xoá.
     * Khoá thêm mới không trùng khoá bị xoá nên không vỡ UK_DOC_CROSS_REF_1 dù Hibernate chạy INSERT trước DELETE.
     */
    private void writeLinks(LinkWrite w, String username, LocalDateTime now) {
        Map<Integer, DocCrossRef> leftover = new HashMap<>();
        for (DocCrossRef saved : docCrossRefRepository.findByDocHeaderIdAndLinkType(w.docHeaderId(), w.linkType())) {
            leftover.put(saved.getSeqNo(), saved);
        }
        int seq = 0;
        for (String docNo : w.docNos()) {
            seq++;
            Long target = findTarget(w.direction(), docNo, w.docHeaderId());
            DocCrossRef saved = leftover.remove(seq);
            if (saved == null) {
                docCrossRefRepository.save(DocCrossRef.builder()
                        .docHeaderId(w.docHeaderId())
                        .linkDocHeaderId(target)
                        .linkDocNo(docNo)
                        .linkType(w.linkType())
                        .seqNo(seq)
                        .createdBy(username)
                        .createdAt(now)
                        .build());
            } else if (!Objects.equals(saved.getLinkDocNo(), docNo) || !Objects.equals(saved.getLinkDocHeaderId(), target)) {
                saved.setLinkDocNo(docNo);
                saved.setLinkDocHeaderId(target);
                // Ngày / ghi chú thuộc chứng từ cũ, đổi chứng từ trỏ tới thì bỏ
                saved.setLinkDocDate(null);
                saved.setNote(null);
                saved.setUpdatedBy(username);
                saved.setUpdatedAt(now);
                docCrossRefRepository.save(saved);
            }
        }
        docCrossRefRepository.deleteAll(leftover.values());
    }

    /** {@code linkType} = vai hiệu lực: của khoá, không khai thì vai mặc định theo chiều chứng từ. */
    private record LinkField(DocTypeField field, DocFieldKey keyInfo, String linkType) {
    }

    /** Trường đầu form của loại chứng từ có mặt trong {@code attrs} và có vai liên kết ({@link #effectiveLinkType}). */
    private Map<String, LinkField> linkFields(String docTypeCode, String direction, Map<String, String> attrs) {
        Map<String, LinkField> result = new LinkedHashMap<>();
        if (attrs == null || attrs.isEmpty() || ValidationUtils.isBlank(docTypeCode)
                || !(AppConstants.Direction.IMPORT.equals(direction) || AppConstants.Direction.EXPORT.equals(direction))) {
            return result;
        }
        // So khoá đúng chữ như câu IN (Oracle phân biệt hoa thường) — attrs có thể là map không phân biệt hoa thường
        java.util.Set<String> present = new java.util.HashSet<>(attrs.keySet());
        for (LinkField lf : typeLinkFields(docTypeCode.trim())) {
            if (present.contains(lf.field().getFieldKey())) {
                result.putIfAbsent(lf.field().getFieldKey(), lf);
            }
        }
        return result;
    }

    /**
     * Mọi trường đầu form còn hiệu lực của loại chứng từ có khoá chung và vai liên kết, theo thứ tự cấu hình — chỉ phụ
     * thuộc cấu hình nên trong một lượt đọc ({@link DocReadCache}) tính một lần cho mỗi loại (cây / lọc trạng thái gọi
     * cho từng chứng từ). Lọc theo khoá có trong attrs ở {@link #linkFields} ⇒ cùng kết quả như tra khoá theo attrs.
     */
    private List<LinkField> typeLinkFields(String docTypeCode) {
        java.util.function.Supplier<List<LinkField>> load = () -> docTypeRepository.findByCodeIgnoreCase(docTypeCode)
                .map(docType -> {
                    List<DocTypeField> fields = docTypeFieldRepository.findByDocTypeId(docType.getDocTypeId());
                    java.util.Set<String> keys = new java.util.LinkedHashSet<>();
                    fields.stream().map(DocTypeField::getFieldKey).filter(Objects::nonNull).forEach(keys::add);
                    Map<String, DocFieldKey> keyInfos = new HashMap<>();
                    if (!keys.isEmpty()) {
                        for (DocFieldKey k : docFieldKeyRepository.findByFieldKeyIn(keys)) {
                            keyInfos.putIfAbsent(k.getFieldKey(), k);
                        }
                    }
                    List<LinkField> out = new ArrayList<>();
                    for (DocTypeField f : fields) {
                        DocFieldKey keyInfo = keyInfos.get(f.getFieldKey());
                        LinkField linkField = toLinkField(f, keyInfo);
                        if (linkField != null) {
                            out.add(linkField);
                        }
                    }
                    return List.copyOf(out);
                })
                .orElse(List.of());
        return readCache == null ? load.get()
                : readCache.memo("linkFields|" + docTypeCode.toUpperCase(java.util.Locale.ROOT), load);
    }

    /** Trường đầu form còn hiệu lực có vai liên kết; {@code null} khi thiếu khoá chung, là cột lưới, hết hiệu lực hoặc không có vai. */
    private static LinkField toLinkField(DocTypeField f, DocFieldKey keyInfo) {
        if (keyInfo == null || f.getGridKey() != null || !AppConstants.Status.isActive(f.getStatus())) {
            return null;
        }
        String linkType = effectiveLinkType(f, keyInfo);
        return linkType == null ? null : new LinkField(f, keyInfo, linkType);
    }

    /**
     * Vai liên kết hiệu lực của ô vùng đầu: {@code DOC_TYPE_FIELD.LINK_TYPE} nếu khai (NONE ⇒ không liên kết, kể cả khi khoá
     * dùng chung có vai), không thì {@code DOC_FIELD_KEY.LINK_TYPE}, không thì không liên kết ({@code null}). Cột lưới
     * không có vai. Giá trị sai khuôn (dài quá 30 ký tự, ký tự lạ) coi như không liên kết và cảnh báo — không ghi vào
     * DOC_CROSS_REF.
     */
    public static String effectiveLinkType(DocTypeField field, DocFieldKey key) {
        if (field == null || field.getGridKey() != null) {
            return null;
        }
        String own = field.getLinkType() == null ? null : field.getLinkType().trim();
        String keyType = key == null || key.getLinkType() == null ? null : key.getLinkType().trim();
        String chosen = !ValidationUtils.isBlank(own) ? own : keyType;
        if (ValidationUtils.isBlank(chosen) || NO_LINK.equalsIgnoreCase(chosen)) {
            return null;
        }
        if (!LINK_TYPE_FORMAT.matcher(chosen).matches()) {
            log.warn("Bỏ qua vai liên kết sai khuôn của trường {}: '{}'", field.getFieldKey(), chosen);
            return null;
        }
        return chosen;
    }

    /** Trường liên kết vai {@code linkType} có giá trị trong {@code attrs}: nhãn trường → giá trị (đã trim). */
    public Map<String, String> linkValues(String docTypeCode, String direction, Map<String, String> attrs,
                                          String linkType) {
        Map<String, String> result = new LinkedHashMap<>();
        for (LinkField lf : linkFields(docTypeCode, direction, attrs).values()) {
            String value = attrs.get(lf.field().getFieldKey());
            if (linkType.equals(lf.linkType()) && !ValidationUtils.isBlank(value)) {
                result.put(label(lf), value.trim());
            }
        }
        return result;
    }

    /** Khoá các trường đầu form vai {@code linkType} có giá trị trong {@code attrs} (theo thứ tự cấu hình). */
    public List<String> linkFieldKeys(String docTypeCode, String direction, Map<String, String> attrs, String linkType) {
        return linkFields(docTypeCode, direction, attrs).values().stream()
                .filter(lf -> linkType.equals(lf.linkType()))
                .map(lf -> lf.field().getFieldKey())
                .filter(key -> !ValidationUtils.isBlank(attrs.get(key)))
                .toList();
    }

    /** Chứng từ đích cùng chiều, còn hiệu lực, mới nhất (trừ chính chứng từ đang lưu). */
    public Optional<DocHeader> findTargetDoc(String direction, String docNo, Long selfId) {
        // So cả bản ngoài phạm vi quyền của người lưu: liên kết là toàn vẹn dữ liệu, không phải dữ liệu hiển thị
        List<DocHeader> found = DataScopeContext.runUnscoped(
                () -> docHeaderRepository.findByDirectionAndDocNoOrderByDocHeaderIdDesc(direction, docNo));
        Optional<DocHeader> byDocNo = firstActive(found, selfId);
        if (byDocNo.isPresent() || !AppConstants.Direction.EXPORT.equals(direction)) {
            return byDocNo;
        }
        // Chiều xuất: Quyết định xuất hàng lưu số văn bản QLVB ở DECISION_NO, DOC_NO là số tự sinh
        List<String> codes = decisionDocTypeCodeList();
        if (codes.isEmpty()) {
            return Optional.empty();
        }
        return firstActive(DataScopeContext.runUnscoped(
                () -> docHeaderRepository.findDecisionsByDecisionNo(direction, codes, docNo)), selfId);
    }

    private static Optional<DocHeader> firstActive(List<DocHeader> found, Long selfId) {
        return found.stream()
                .filter(h -> AppConstants.Status.isActive(h.getStatus()) && !h.getDocHeaderId().equals(selfId))
                .findFirst();
    }

    private List<String> decisionDocTypeCodeList() {
        return exec.list("doc-type-codes");
    }

    /** Không thấy đích thì chỉ giữ số hiệu (LINK_DOC_NO). */
    private Long findTarget(String direction, String docNo, Long selfId) {
        return findTargetDoc(direction, docNo, selfId).map(DocHeader::getDocHeaderId).orElse(null);
    }

    /**
     * Tham số chạy nguồn = ô cha ({@code DEPENDS_ON}); khoá tuỳ chọn {@code KEY?} bỏ dấu {@code ?} (trước 30/10 tra nguyên
     * chữ {@code "KEY?"} nên luôn rỗng — vd {@code DIRECTION?} rỗng ⇒ nguồn Số QĐ dùng chung nhập/xuất chỉ chạy vế nhập).
     * Giá trị lấy ở ô đầu form, không có thì ở ngữ cảnh lưu.
     */
    static Map<String, String> parentParams(DocTypeField field, Map<String, String> attrs, Map<String, String> context) {
        Map<String, String> params = new HashMap<>();
        if (field.getDependsOn() == null) {
            return params;
        }
        for (String key : field.getDependsOn().split(",")) {
            String k = key.trim();
            if (k.endsWith("?")) {
                k = k.substring(0, k.length() - 1).trim();
            }
            if (k.isEmpty()) {
                continue;
            }
            String value = attrs == null ? null : attrs.get(k);
            if (value == null && context != null) {
                value = context.get(k);
            }
            if (value != null) {
                params.put(k, value);
            }
        }
        return params;
    }

    private static String sourceKind(LinkField lf) {
        return !ValidationUtils.isBlank(lf.field().getSourceKind())
                ? lf.field().getSourceKind() : lf.keyInfo().getSourceKind();
    }

    private static String label(LinkField lf) {
        return !ValidationUtils.isBlank(lf.field().getLabel()) ? lf.field().getLabel() : lf.keyInfo().getLabelVi();
    }
}
