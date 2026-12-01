package com.fis.configengine.service.approval;

import com.fis.configengine.entity.DocHeader;
import com.fis.configengine.entity.DocTypeField;
import com.fis.configengine.repository.DocTypeFieldRepository;
import com.fis.configengine.repository.DocTypeRepository;
import com.fis.configengine.service.impl.DocWorkflowSupport;
import com.fis.core.helper.MessageHelper;
import jakarta.validation.ValidationException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.RowCallbackHandler;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Người ký chọn trên chứng từ ⇒ {@code ApprovalTarget.chosenSigners} ({@code signRole → username}). Quy trình vẫn ký
 * theo vai × cấp; người được chọn đè người giữ vai cho bước cùng vai (hanx 09/10: "giữ ký theo vai nhưng khi làm
 * chứng từ chọn được người ký khác"; md QLCL: tick "Người ký" ở bảng Thành phần, mỗi Chức vụ 1 người). Engine chỉ
 * nhận người thật sự giữ vai ở đơn vị/cấp của bước — xem {@code ApproverResolver}.
 *
 * <p>Nguồn: (1) ô đầu form nguồn {@code SIGNER} có {@code SOURCE_REF} = vai; (2) lưới có cột người nguồn
 * {@code SIGNER} (giá trị USERNAME) — lưới có cột tick {@value #TICK_KEY} thì chỉ dòng tick, không có thì mọi dòng;
 * vai = vai ký của chức vụ ({@code SYNC_POSITION.SIGN_ROLE}). Dòng tick ưu tiên; dòng không tick chỉ lấp vai còn
 * trống. Hai người cùng vai trong CÙNG một lưới tick ⇒ {@link Mode#STRICT} báo lỗi (md), còn lại bỏ vai đó (ký theo
 * vai). Hai lưới khác nhau (vd Đại diện bên giao / bên nhận) trùng vai ⇒ bỏ vai đó, không đoán.</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DocChosenSigners {

    /** STRICT = Gửi duyệt (báo lỗi để người lập sửa); LENIENT = Phê duyệt (chứng từ đã khoá, không được chặn). */
    public enum Mode { STRICT, LENIENT }

    static final String SOURCE_KIND_SIGNER = "SIGNER";
    static final String TICK_KEY = "IS_SIGNER";
    private static final String ANY_ROLE = "*";
    private static final String CREATOR = "CREATOR";

    private static final String ROLE_SQL = """
            SELECT u.USERNAME, p.SIGN_ROLE FROM SYNC_USER u
              JOIN SYNC_POSITION p ON p.POSITION_ID = u.POSITION_ID AND p.STATUS = 1 AND p.SIGN_ROLE IS NOT NULL
             WHERE u.STATUS = 1 AND LOWER(u.USERNAME) IN (:names)""";

    private final DocTypeRepository docTypeRepository;
    private final DocTypeFieldRepository docTypeFieldRepository;
    private final DocWorkflowSupport workflow;
    private final NamedParameterJdbcTemplate jdbc;
    private final MessageHelper messageHelper;
    private final com.fis.configengine.service.DocTypeConfigService configService;
    private final com.fis.configengine.service.quality.QualityDocumentService qualityDocuments;

    /** Một người được chọn: {@code role} null = lấy theo chức vụ; {@code grid} null = ô đầu form. */
    private record Pick(String username, String role, String grid, boolean ticked) {
    }

    public Map<String, String> of(DocHeader entity, Mode mode) {
        if (entity.getDocTypeCode() == null || entity.getDocHeaderId() == null) {
            return Map.of();
        }
        if (qualityDocuments != null) {
            var config=configService.fetch(entity.getDocTypeCode());
            var policy=qualityDocuments.policy(config);
            if(policy!=null && !policy.lab())
                return qualityDocuments.chosenSigners(config,workflow.getGridAttrs(entity.getDocHeaderId()));
        }
        List<DocTypeField> fields = docTypeRepository.findByCodeIgnoreCase(entity.getDocTypeCode())
                .map(t -> docTypeFieldRepository.findByDocTypeId(t.getDocTypeId()))
                .orElse(List.of()).stream()
                .filter(f -> Integer.valueOf(1).equals(f.getStatus()))
                .toList();
        List<Pick> picks = new ArrayList<>();
        Map<String, String> personKeyByGrid = new LinkedHashMap<>();
        Set<String> tickGrids = new LinkedHashSet<>();
        List<DocTypeField> headerSigners = new ArrayList<>();
        classify(fields, headerSigners, personKeyByGrid, tickGrids);
        addHeaderPicks(entity, headerSigners, picks);
        if (!personKeyByGrid.isEmpty()) {
            addGridPicks(entity, personKeyByGrid, tickGrids, picks);
        }
        return picks.isEmpty() ? Map.of() : byRole(picks, mode);
    }

    /** Phân ô cấu hình thành: ô người ký đầu form (vai cố định), ô người ký trong lưới, ô tick của lưới. */
    private static void classify(List<DocTypeField> fields, List<DocTypeField> headerSigners,
                                 Map<String, String> personKeyByGrid, Set<String> tickGrids) {
        for (DocTypeField f : fields) {
            boolean signer = SOURCE_KIND_SIGNER.equalsIgnoreCase(f.getSourceKind());
            if (signer && f.getGridKey() == null && f.getSourceRef() != null
                    && !ANY_ROLE.equals(f.getSourceRef().trim())) {
                headerSigners.add(f);
            } else if (signer && f.getGridKey() != null) {
                personKeyByGrid.putIfAbsent(f.getGridKey(), f.getFieldKey());
            } else if (f.getGridKey() != null && TICK_KEY.equalsIgnoreCase(f.getFieldKey())) {
                tickGrids.add(f.getGridKey());
            }
        }
    }

    /** Ô đầu form có vai cố định; chỉ đọc attrs khi có ít nhất 1 ô như vậy. */
    private void addHeaderPicks(DocHeader entity, List<DocTypeField> headerSigners, List<Pick> picks) {
        if (headerSigners.isEmpty()) {
            return;
        }
        Map<String, String> attrs = workflow.getAttrs(entity);
        for (DocTypeField f : headerSigners) {
            String u = trim(attrs.get(f.getFieldKey()));
            if (u != null) {
                picks.add(new Pick(u, f.getSourceRef().trim(), null, true));
            }
        }
    }

    private void addGridPicks(DocHeader entity, Map<String, String> personKeyByGrid, Set<String> tickGrids,
                              List<Pick> picks) {
        Map<String, List<Map<String, String>>> grids = workflow.getGridAttrs(entity.getDocHeaderId());
        personKeyByGrid.forEach((gridKey, personKey) -> {
            boolean tickGrid = tickGrids.contains(gridKey);
            for (Map<String, String> row : grids.getOrDefault(gridKey, List.of())) {
                String u = trim(row.get(personKey));
                if (u != null && (!tickGrid || isTicked(row.get(TICK_KEY)))) {
                    picks.add(new Pick(u, null, gridKey, tickGrid));
                }
            }
        });
    }

    private Map<String, String> byRole(List<Pick> picks, Mode mode) {
        Map<String, String[]> userRole = loadUserRoles(picks);
        Map<String, Pick> chosen = new LinkedHashMap<>();
        Set<String> dropped = new LinkedHashSet<>();
        // Dòng tick trước: dòng không tick không bao giờ hủy lựa chọn của dòng tick
        for (boolean tickedPass : new boolean[] {true, false}) {
            for (Pick p : picks) {
                if (p.ticked() == tickedPass) {
                    choose(p, userRole, mode, chosen, dropped);
                }
            }
        }
        Map<String, String> out = new LinkedHashMap<>();
        chosen.forEach((role, p) -> out.put(role, p.username()));
        return out;
    }

    /** {@code username thường → [USERNAME gốc, SIGN_ROLE]} của người có chức vụ mang vai ký. */
    private Map<String, String[]> loadUserRoles(List<Pick> picks) {
        Set<String> names = new LinkedHashSet<>();
        picks.forEach(p -> names.add(p.username().toLowerCase(Locale.ROOT)));
        Map<String, String[]> userRole = new HashMap<>();
        jdbc.query(ROLE_SQL, Map.of("names", names), (RowCallbackHandler) rs -> userRole.put(
                rs.getString("USERNAME").toLowerCase(Locale.ROOT),
                new String[] {rs.getString("USERNAME"), rs.getString("SIGN_ROLE")}));
        return userRole;
    }

    /** Xếp 1 người được chọn vào vai; 2 người khác nhau cùng vai, cùng mức tick ⇒ bỏ vai đó. */
    private void choose(Pick p, Map<String, String[]> userRole, Mode mode, Map<String, Pick> chosen,
                        Set<String> dropped) {
        String[] db = userRole.get(p.username().toLowerCase(Locale.ROOT));
        String role = roleOf(p, db);
        if (db == null || role == null) {
            if (p.ticked() && mode == Mode.STRICT) {
                throw error("businessMinutes.submit.signerNoRole", p.username());
            }
            return;
        }
        if (CREATOR.equalsIgnoreCase(role) || dropped.contains(role)) {
            return;
        }
        Pick canonical = new Pick(db[0], role, p.grid(), p.ticked());
        Pick prev = chosen.get(role);
        if (prev == null) {
            chosen.put(role, canonical);
        } else if (!prev.username().equalsIgnoreCase(db[0]) && prev.ticked() == p.ticked()) {
            if (p.ticked() && mode == Mode.STRICT && Objects.equals(prev.grid(), p.grid())) {
                throw error("businessMinutes.submit.signerDuplicateRole", role, prev.username(), db[0]);
            }
            log.warn("Nhiều người cùng vai ký {} được chọn ({}, {}) — ký theo vai", role, prev.username(), db[0]);
            chosen.remove(role);
            dropped.add(role);
        }
    }

    /** Vai khai trên ô đầu form thắng vai theo chức vụ. */
    private static String roleOf(Pick p, String[] db) {
        if (p.role() != null) {
            return p.role();
        }
        return db == null ? null : db[1];
    }

    private ValidationException error(String code, Object... args) {
        return new ValidationException(messageHelper.getMessage(code, args));
    }

    private static boolean isTicked(String v) {
        return v != null && ("1".equals(v.trim()) || "true".equalsIgnoreCase(v.trim()));
    }

    private static String trim(String v) {
        return v == null || v.isBlank() ? null : v.trim();
    }
}
