package com.fis.configengine.service.impl;

import com.business.common.service.support.DocExecutionConfig;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Cấu hình nhánh Chi cục trên cây tiến trình nhập (0-thiet-ke-tong-quan.md §4.3.2, quy-uoc-ql-nk.md §Tiến trình), đọc
 * từ AP_DOMAIN. Theo quy trình — CODE = mã quy trình, VALUE = Loại văn bản (cách nhau dấu phẩy):
 * {@code IMPORT_BRANCH_OPENING_KIND} văn bản mở nhánh, {@code IMPORT_BRANCH_SUPPLEMENT_KIND} văn bản phụ / đầu nhánh.
 * {@code IMPORT_BRANCH_OPENING_OPTIONAL}: CODE = mã quy trình Bắt đầu được khi chưa có văn bản mở nhánh (kiểm kê, điều
 * chuyển nội bộ — BPMN {@code branchHeadOptional}). {@code IMPORT_MULTI_RECORD_DOC_TYPE}: CODE = mã loại chứng từ lập
 * nhiều bản trong một nhánh (node nhóm). {@code IMPORT_BRANCH_RULE}: CODE = mã luật nhánh nhập bật (STATUS=1), xem
 * {@link Rule}. {@code IMPORT_ONE_PER_BRANCH_DOC_TYPE}: CODE = mã loại chứng từ chỉ có MỘT bản còn hiệu lực trong một
 * nhánh (bản Từ chối / Đã hủy / Hết hiệu lực không tính; Nhân bản chỉ từ bản Từ chối / Đã hủy).
 * {@code IMPORT_SERIAL_VOUCHER_DOC_TYPE}: CODE = mã quy trình có chứng từ theo serial (cây có node Nhập hàng vào kho), VALUE =
 * loại phiếu mà chứng từ serial trỏ về (VOUCHER_NO) — phiếu loại đó phải có chứng từ serial mới duyệt được
 * ({@link Rule#APPROVE_BLOCK_SERIAL_MISSING}).
 * {@code IMPORT_BRANCH_ROOT_LIMITED_KIND}: CODE = mã quy trình, VALUE = Loại văn bản CHỈ dựng cây (gốc sinh nhánh) ở các quy
 * trình có dòng khai loại đó — quy trình khác thì văn bản loại đó vẫn lập / duyệt được nhưng không sinh nhánh
 * ({@link #rootBlocked}; vòng 13 Q1: Công văn nhập hàng chỉ ở Nhập theo kế hoạch · Mua trực tiếp).
 * {@code IMPORT_BRANCH_KIND_GROUP}: CODE = mã nhóm, VALUE = các Loại văn bản tính là MỘT loại khi ghép nhánh / văn bản thay
 * thế ({@link #equivalentKinds}; vòng 13 Q2: Công văn nhập hàng cấp Chi cục ≡ QĐ giao nhiệm vụ, cùng một nhánh).
 */
@Component
@RequiredArgsConstructor
public class DocBranchKinds {

    private static final String OPENING_TYPE = "IMPORT_BRANCH_OPENING_KIND";
    private static final String SUPPLEMENT_TYPE = "IMPORT_BRANCH_SUPPLEMENT_KIND";
    private static final String OPENING_OPTIONAL_TYPE = "IMPORT_BRANCH_OPENING_OPTIONAL";
    private static final String MULTI_RECORD_TYPE = "IMPORT_MULTI_RECORD_DOC_TYPE";
    private static final String RULE_TYPE = "IMPORT_BRANCH_RULE";
    private static final String ONE_PER_BRANCH_TYPE = "IMPORT_ONE_PER_BRANCH_DOC_TYPE";
    private static final String SERIAL_VOUCHER_TYPE = "IMPORT_SERIAL_VOUCHER_DOC_TYPE";
    private static final String ROOT_LIMITED_TYPE = "IMPORT_BRANCH_ROOT_LIMITED_KIND";
    private static final String KIND_GROUP_TYPE = "IMPORT_BRANCH_KIND_GROUP";
    private static final String SQL = "SELECT TYPE, CODE, VALUE FROM AP_DOMAIN WHERE TYPE IN (?, ?, ?, ?, ?, ?, ?, ?, ?)"
            + " AND STATUS = 1";
    /** Khoá "Loại văn bản" của QĐ nhập. */
    private static final String DECISION_KIND_FIELD = "DECISION_KIND";
    private static final Pattern SPACES = Pattern.compile("\\s+");
    /** Giá trị chiều trong VALUE của luật / loại chứng từ theo chiều. */
    private static final Set<String> DIRECTIONS = Set.of("IMPORT", "EXPORT");
    /** Đọc lại AP_DOMAIN sau khoảng này — sửa danh mục có hiệu lực không cần khởi động lại. */
    private static final long CACHE_NANOS = TimeUnit.SECONDS.toNanos(60);

    private final JdbcTemplate jdbc;
    private final DocExecutionConfig exec;
    private final AtomicReference<Snapshot> cache = new AtomicReference<>();

    /** Khoá "Đơn vị ban hành" của QĐ nhập — khoá ghép thứ ba của văn bản mở nhánh (so với tên / id Chi cục). */
    private String issuerField() {
        return exec.text("issuer-field");
    }

    /**
     * Luật nhánh nhập bật/tắt theo AP_DOMAIN {@code IMPORT_BRANCH_RULE} (BA chốt vòng 8–10, 29/10/2026). Chưa khai = tắt:
     * hành vi cũ giữ nguyên (chiều xuất chỉ đọc luật ghi rõ "XUẤT" — {@link #EXPORT_CANCEL_LOCK_AFTER_FINISH}).
     */
    public enum Rule {
        /** Kết thúc bị chặn khi nhánh còn chứng từ Dự thảo (vòng 8 Q5). */
        FINISH_BLOCK_DRAFT,
        /** Kết thúc bị chặn khi còn chứng từ theo serial Đang nhập (vòng 9 Q11). */
        FINISH_BLOCK_SERIAL_IN_PROGRESS,
        /** Kết thúc nhánh kiểm kê: mọi nhà kho đã có BB kiểm kê phải có BC kiểm kê Đã duyệt (vòng 9 Q8). */
        FINISH_REQUIRE_STOCKTAKE_REPORT,
        /**
         * Kết thúc nhánh nhập: mọi cặp (hợp đồng × điểm kho) có Phiếu nhập kho Đã duyệt phải có chứng từ tổng hợp Đã duyệt
         * (Bảng kê phiếu nhập kho), và không còn Phiếu nhập kho Đã duyệt nằm ngoài các bản Đã duyệt đó (bang-ke-phieu-nhap-kho.md,
         * qd-nhap-hang.md §Kết thúc — BA bổ sung 30/10/2026). VALUE của dòng AP_DOMAIN = mã loại chứng từ tổng hợp (vd
         * {@code BKPN}), đọc bằng {@link DocBranchKinds#ruleValues}; kiểm ở {@link DocVoucherSummaryGuard}.
         */
        FINISH_REQUIRE_APPROVED_DOC_TYPE,
        /** Nhánh đã có BC kiểm kê Chờ duyệt / Đã duyệt thì không lập thêm BB kiểm kê (vòng 8 Q9). */
        STOCKTAKE_LOCK_AFTER_REPORT,
        /** Văn bản đã bị thay thế (có bản thay thế Đã duyệt) không chọn làm Số văn bản căn cứ (vòng 8 Q7). */
        BASIS_NOT_REPLACED,
        /** Khoá ghép nhánh coi mọi bản của QĐ căn cứ là một: VB dưới QĐ Cục cũ buộc chọn Văn bản bị thay thế (vòng 9 Q3). */
        REPLACEMENT_ACROSS_BASIS_VERSIONS,
        /** Hủy chứng từ duyệt ngoài: chỉ người đã cập nhật kết quả duyệt ngoài (vòng 8 Q8). */
        CANCEL_EXTERNAL_BY_UPDATER,
        /** Chứng từ đã có mã nhánh: ô Số QĐ không đổi sang QĐ của nhánh khác (vòng 8 Q3). */
        BRANCH_KEY_LOCK,
        /** QĐ chỉ là căn cứ (kiểm kê từ Cục): Chi cục trong bảng chưa ra QĐ riêng vẫn hiện nhánh chờ (vòng 8 Q1). */
        BASIS_BRANCH_PLACEHOLDER,
        /** Chứng từ theo serial (Nhập hàng vào kho) chỉ nhập / sửa khi Phiếu nhập kho chưa Đã duyệt (vòng 9 Q10). */
        SERIAL_LOCK_AFTER_VOUCHER_APPROVED,
        /**
         * Cây: dòng nhà kho đã có BC kiểm kê còn hiệu lực (khác Từ chối / Đã hủy) thì ẩn ⊕ loại BC đó — một BC / nhà kho
         * (vòng 8 Q32). Loại BC vẫn lập nhiều bản / nhánh (mỗi nhà kho một bản).
         */
        STOCKTAKE_ONE_REPORT_PER_STOREHOUSE,
        /**
         * Phê duyệt chứng từ bị chặn khi chứng từ theo serial trỏ về nó (VOUCHER_NO, loại
         * {@code DOC_EXECUTION_CONFIG.serial-progress.doc-types}) còn Đang nhập; Gửi duyệt vẫn được (hanx chốt 30/10 — G-06). Chỉ
         * phiếu có chứng từ serial (Vật tư) bị ảnh hưởng.
         */
        APPROVE_BLOCK_SERIAL_IN_PROGRESS,
        /**
         * Phiếu thuộc quy trình có chứng từ serial (AP_DOMAIN {@code IMPORT_SERIAL_VOUCHER_DOC_TYPE}) mà CHƯA có chứng từ serial
         * nào trỏ về (0 serial) thì cũng không Phê duyệt / duyệt ngoài được — mở rộng G-06 (hanx chốt 30/10, phase L).
         */
        APPROVE_BLOCK_SERIAL_MISSING,
        /**
         * Nhánh XUẤT đã Kết thúc xuất hàng: không Hủy chứng từ của nhánh, kể cả mở thẳng bằng đường dẫn — như chiều nhập
         * (xuat-hang/0-thiet-ke-tong-quan.md §4.5 "Khóa nhánh — chỉ xem"; X3 30/10). Chiều nhập luôn khoá.
         */
        EXPORT_CANCEL_LOCK_AFTER_FINISH,
        /**
         * Luật THEO CHIỀU ({@link #onFor}: VALUE = chiều áp, vd {@code EXPORT}): nhánh đã Kết thúc thì BE chặn Lưu (thêm /
         * sửa) · Xóa · Gửi duyệt · Phê duyệt · Từ chối chứng từ của nhánh — trừ loại lập sau mốc Kết thúc
         * ({@code DOC_EXECUTION_CONFIG.finish-exempt-doc-types}, Báo cáo kết quả). quyet-dinh-xuat-giao-nhiem-vu.md §6.3
         * "toàn nhánh chuyển sang chỉ xem"; chiều nhập: 0-thiet-ke-tong-quan.md §4.3.1 "sau Kết thúc khóa nút ⊕".
         */
        FINISHED_BRANCH_READ_ONLY,
        /**
         * Luật THEO CHIỀU ({@link #onFor}): QĐ của nhánh quá hạn thực hiện ({@link DocDeadlineService}) thì BE chặn Xóa ·
         * Gửi duyệt · Phê duyệt · Từ chối chứng từ của nhánh, kể cả Báo cáo kết quả (quyet-dinh-xuat-giao-nhiem-vu.md §6.4
         * "Khóa những gì", BR9b — 28/10/2026). Lưu đã chặn sẵn ở {@link DocDecisionBranchGuard}.
         */
        OVERDUE_BRANCH_READ_ONLY
    }

    private record Snapshot(Map<String, Set<String>> kinds, Set<String> openingOptional, List<String> multiRecord,
                            Set<String> rules, Set<String> onePerBranch, Map<String, Set<String>> ruleScopes,
                            Map<String, Set<String>> multiRecordScopes, Set<String> rootLimited,
                            Map<String, Set<String>> kindGroups, long loadedAt) {
    }

    /** Loại văn bản mở nhánh của quy trình {@code processKey}; chưa khai thì rỗng. */
    public Set<String> opening(String processKey) {
        return of(OPENING_TYPE, processKey);
    }

    /** Loại văn bản phụ / đầu nhánh của quy trình {@code processKey}; chưa khai thì rỗng. */
    public Set<String> supplement(String processKey) {
        return of(SUPPLEMENT_TYPE, processKey);
    }

    /**
     * Loại phiếu của quy trình {@code processKey} phải có chứng từ theo serial trỏ về trước khi duyệt (AP_DOMAIN
     * {@code IMPORT_SERIAL_VOUCHER_DOC_TYPE}); chưa khai thì rỗng.
     */
    public Set<String> serialVoucherDocTypes(String processKey) {
        return of(SERIAL_VOUCHER_TYPE, processKey);
    }

    /**
     * Văn bản mang {@code attrs} KHÔNG dựng cây (không làm gốc sinh nhánh theo lưới Chi cục) ở quy trình {@code processKey}:
     * Loại văn bản có khai ở {@code IMPORT_BRANCH_ROOT_LIMITED_KIND} mà quy trình không có dòng mang loại đó. Loại không khai,
     * hoặc không có Loại văn bản ⇒ false (hành vi cũ).
     */
    public boolean rootBlocked(String processKey, Map<String, String> attrs) {
        String kind = attrs == null ? null : attrs.get(DECISION_KIND_FIELD);
        if (kind == null || kind.isBlank() || !snapshot().rootLimited().contains(kind.trim())) {
            return false;
        }
        return !of(ROOT_LIMITED_TYPE, processKey).contains(kind.trim());
    }

    /**
     * Các Loại văn bản tính là cùng một loại với {@code kind} khi ghép nhánh (gồm chính nó), theo nhóm
     * {@code IMPORT_BRANCH_KIND_GROUP}. Loại không thuộc nhóm nào ⇒ chỉ chính nó; trống ⇒ rỗng.
     */
    public Set<String> equivalentKinds(String kind) {
        if (kind == null || kind.isBlank()) {
            return Set.of();
        }
        return snapshot().kindGroups().getOrDefault(kind.trim(), Set.of(kind.trim()));
    }

    /** Quy trình Bắt đầu thực hiện được khi nhánh chưa có văn bản mở nhánh. */
    public boolean openingOptional(String processKey) {
        return processKey != null && snapshot().openingOptional().contains(processKey.trim());
    }

    /** Loại văn bản ({@code DECISION_KIND}) thuộc {@code kinds}. */
    public static boolean hasKind(Map<String, String> attrs, Set<String> kinds) {
        String kind = attrs == null ? null : attrs.get(DECISION_KIND_FIELD);
        return kind != null && !kinds.isEmpty() && kinds.contains(kind.trim());
    }

    /** Đơn vị ban hành là Chi cục {@code branchId}: trùng tên (bỏ hoa thường, khoảng trắng thừa) hoặc lưu id. */
    public boolean issuedBy(Map<String, String> attrs, Long branchId, String branchName) {
        String issuer = attrs == null ? "" : normalized(attrs.get(issuerField()));
        return !issuer.isEmpty() && (issuer.equals(normalized(branchName)) || issuer.equals(String.valueOf(branchId)));
    }

    private static String normalized(String value) {
        return value == null ? "" : SPACES.matcher(value.trim()).replaceAll(" ").toLowerCase(Locale.ROOT);
    }

    /** Mã loại chứng từ lập nhiều bản trong một nhánh (node nhóm N, bản ghi N.1, N.2…), theo thứ tự mã. */
    public List<String> multiRecordDocTypes() {
        return snapshot().multiRecord();
    }

    /**
     * Như {@link #multiRecordDocTypes()} nhưng theo chiều của cây: dòng có VALUE là danh sách chiều (vd {@code EXPORT}) chỉ áp
     * cho chiều đó; VALUE khác (dữ liệu cũ {@code 1}) áp mọi chiều. Một loại chứng từ dùng chung 2 chiều mà chỉ lập nhiều bản
     * ở một chiều (vd BB lấy mẫu chiều xuất — xuat-hang/0-thiet-ke-tong-quan.md §3) khai VALUE = chiều đó.
     */
    public List<String> multiRecordDocTypes(String direction) {
        Snapshot s = snapshot();
        return s.multiRecord().stream().filter(code -> inScope(s.multiRecordScopes().get(code), direction)).toList();
    }

    /** Luật nhánh nhập {@code rule} đang bật (AP_DOMAIN {@code IMPORT_BRANCH_RULE}, STATUS=1). */
    public boolean on(Rule rule) {
        return rule != null && snapshot().rules().contains(rule.name());
    }

    /**
     * Luật theo chiều: bật (STATUS=1) VÀ VALUE (danh sách chiều cách nhau dấu phẩy, vd {@code EXPORT} hoặc
     * {@code EXPORT,IMPORT}) có {@code direction}. VALUE không phải tên chiều (vd {@code 1}) ⇒ không áp chiều nào — luật
     * theo chiều phải ghi rõ chiều.
     */
    public boolean onFor(Rule rule, String direction) {
        if (rule == null || direction == null) {
            return false;
        }
        Set<String> scope = snapshot().ruleScopes().get(rule.name());
        return scope != null && scope.contains(direction.trim().toUpperCase(Locale.ROOT));
    }

    /**
     * VALUE của dòng luật (STATUS=1) tách theo dấu phẩy, viết HOA — dành cho luật mang tham số là mã loại chứng từ (vd
     * {@code FINISH_REQUIRE_APPROVED_DOC_TYPE} = {@code BKPN}). Luật tắt hoặc chưa khai ⇒ rỗng.
     */
    public Set<String> ruleValues(Rule rule) {
        return rule == null ? Set.of() : snapshot().ruleScopes().getOrDefault(rule.name(), Set.of());
    }

    /** VALUE gồm toàn tên chiều ⇒ chỉ áp các chiều đó; không thì áp mọi chiều. */
    private static boolean inScope(Set<String> scope, String direction) {
        if (scope == null || scope.isEmpty() || !DIRECTIONS.containsAll(scope)) {
            return true;
        }
        return direction != null && scope.contains(direction.trim().toUpperCase(Locale.ROOT));
    }

    private static Set<String> scopeOf(String value) {
        if (value == null) {
            return Set.of();
        }
        return Arrays.stream(value.split(","))
                .map(v -> v.trim().toUpperCase(Locale.ROOT))
                .filter(v -> !v.isEmpty())
                .collect(Collectors.toUnmodifiableSet());
    }

    /** Loại chứng từ chỉ một bản còn hiệu lực trong một nhánh (AP_DOMAIN {@code IMPORT_ONE_PER_BRANCH_DOC_TYPE}). */
    public boolean onePerBranch(String docTypeCode) {
        return docTypeCode != null && snapshot().onePerBranch().contains(docTypeCode.trim().toUpperCase(Locale.ROOT));
    }

    private Set<String> of(String type, String processKey) {
        if (processKey == null || processKey.isBlank()) {
            return Set.of();
        }
        return snapshot().kinds().getOrDefault(type + "|" + processKey.trim(), Set.of());
    }

    private Snapshot snapshot() {
        Snapshot current = cache.get();
        if (current == null || System.nanoTime() - current.loadedAt() > CACHE_NANOS) {
            current = load();
            cache.set(current);
        }
        return current;
    }

    private Snapshot load() {
        Map<String, Set<String>> kinds = new HashMap<>();
        Set<String> multiRecord = new TreeSet<>();
        Set<String> optional = new TreeSet<>();
        Set<String> rules = new TreeSet<>();
        Set<String> onePerBranch = new TreeSet<>();
        Map<String, Set<String>> ruleScopes = new HashMap<>();
        Map<String, Set<String>> multiRecordScopes = new HashMap<>();
        Set<String> rootLimited = new TreeSet<>();
        Map<String, Set<String>> kindGroups = new HashMap<>();
        for (String[] row : jdbc.query(SQL, (rs, n) -> new String[]{rs.getString(1), rs.getString(2), rs.getString(3)},
                OPENING_TYPE, SUPPLEMENT_TYPE, OPENING_OPTIONAL_TYPE, MULTI_RECORD_TYPE, RULE_TYPE, ONE_PER_BRANCH_TYPE,
                SERIAL_VOUCHER_TYPE, ROOT_LIMITED_TYPE, KIND_GROUP_TYPE)) {
            if (row[1] == null || row[1].isBlank()) {
                continue;
            }
            if (KIND_GROUP_TYPE.equals(row[0])) {
                addGroup(kindGroups, kindList(row[2]));
            } else if (RULE_TYPE.equals(row[0])) {
                rules.add(row[1].trim().toUpperCase(Locale.ROOT));
                ruleScopes.put(row[1].trim().toUpperCase(Locale.ROOT), scopeOf(row[2]));
            } else if (ONE_PER_BRANCH_TYPE.equals(row[0])) {
                onePerBranch.add(row[1].trim().toUpperCase(Locale.ROOT));
            } else if (MULTI_RECORD_TYPE.equals(row[0])) {
                multiRecord.add(row[1].trim());
                multiRecordScopes.put(row[1].trim(), scopeOf(row[2]));
            } else if (OPENING_OPTIONAL_TYPE.equals(row[0])) {
                optional.add(row[1].trim());
            } else if (row[2] != null) {
                kinds.put(row[0] + "|" + row[1].trim(), kindList(row[2]));
                if (ROOT_LIMITED_TYPE.equals(row[0])) {
                    rootLimited.addAll(kindList(row[2]));
                }
            }
        }
        Map<String, Set<String>> groups = new HashMap<>();
        kindGroups.forEach((k, v) -> groups.put(k, Set.copyOf(v)));
        return new Snapshot(Map.copyOf(kinds), Set.copyOf(optional), List.copyOf(multiRecord), Set.copyOf(rules),
                Set.copyOf(onePerBranch), Map.copyOf(ruleScopes), Map.copyOf(multiRecordScopes), Set.copyOf(rootLimited),
                Map.copyOf(groups), System.nanoTime());
    }

    private static Set<String> kindList(String value) {
        if (value == null) {
            return Set.of();
        }
        return Arrays.stream(value.split(","))
                .map(String::trim)
                .filter(k -> !k.isEmpty())
                .collect(Collectors.toUnmodifiableSet());
    }

    /** Mỗi loại trong nhóm trỏ tới cả nhóm; một loại thuộc nhiều nhóm ⇒ hợp các nhóm của nó. */
    private static void addGroup(Map<String, Set<String>> groups, Set<String> members) {
        if (members.size() < 2) {
            return;
        }
        for (String member : members) {
            groups.computeIfAbsent(member, k -> new TreeSet<>(Set.of(k))).addAll(members);
        }
    }
}
