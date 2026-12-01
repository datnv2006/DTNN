package com.fis.configengine.service.validation;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Tra danh sách mã {@code GOODS_CATEGORY.CATEGORY_CODE} của một NHÓM hàng ở menu động nhập/xuất.
 *
 * <p>Nguồn: {@code AP_DOMAIN(TYPE = '{MENU_CODE}_CATEGORY_CODE', CODE = mã nhóm, STATUS = 1)}, cột {@code VALUE} là
 * danh sách mã loại hàng cách nhau dấu phẩy (vd nhóm {@code VT} → {@code VT-CHCN}). Không biết menu ⇒ gộp nhóm đó qua
 * MỌI menu; không có dòng ⇒ danh sách chỉ gồm chính mã nhóm — nhóm chưa khai thì coi mã nhóm là mã loại hàng.</p>
 *
 * <p>Là tiện ích tĩnh sau một bean: {@link DocFieldExpressionEvaluator#buildContext},
 * {@code DocAutoFieldVerifier.context} và {@code DocHeaderSpecification} đều là hàm tĩnh, được gọi từ nhiều nơi; bean
 * đăng ký chính nó lúc khởi động. Chưa có bean (test thuần) hoặc tra lỗi ⇒ rơi về mã nhóm, không ném lỗi — thiếu danh
 * sách chỉ làm hẹp tập mã, không làm hỏng việc lưu chứng từ.</p>
 *
 * <p>Bộ nhớ đệm {@value #TTL_SECONDS}s: cấu hình AP_DOMAIN đổi hiếm, nhưng ngữ cảnh được dựng nhiều lần mỗi request.</p>
 *
 * <p>Tra bằng JDBC, KHÔNG qua EntityManager: hàm này chạy giữa transaction lưu chứng từ ({@code DocHeaderServiceImpl}
 * {@code @Transactional}) — lỗi của native query JPA đánh dấu rollback-only dù đã bắt, và native query còn có thể kích
 * AUTO flush. JDBC thì lỗi bắt được là xong, không đụng persistence context; cũng không qua bộ lọc phạm vi quyền dữ liệu
 * (bộ lọc gắn vào Hibernate) — đúng ý vì đây là cấu hình hệ thống.</p>
 */
@Slf4j
@Component
public class CategoryCodesResolver {

    static final String TYPE_SUFFIX = "_CATEGORY_CODE";
    static final long TTL_SECONDS = 60;
    private static final String SEPARATOR = ",";
    private static final int MAX_CACHE_ENTRIES = 500;

    private static final AtomicReference<CategoryCodesResolver> INSTANCE = new AtomicReference<>();

    private record Cached(List<String> codes, long expiresAtNanos) { }

    private final ConcurrentHashMap<String, Cached> cache = new ConcurrentHashMap<>();
    /** Mọi dòng {@code *_CATEGORY_CODE} đang hiệu lực (mã nhóm, VALUE) — cho {@link #groupOf}. */
    private final AtomicReference<GroupTable> groups = new AtomicReference<>();

    private record GroupTable(List<String[]> rows, long expiresAtNanos) { }

    private NamedParameterJdbcTemplate jdbc;

    @Autowired
    void setJdbc(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @PostConstruct
    void register() {
        INSTANCE.set(this);
    }

    @PreDestroy
    void destroy() {
        INSTANCE.compareAndSet(this, null);
    }

    /** Gỡ bean đã đăng ký — chỉ để test khỏi rò trạng thái tĩnh giữa các lớp. */
    static void unregister() {
        INSTANCE.set(null);
    }

    // ==== API tĩnh ====

    /**
     * Mã loại hàng của nhóm {@code categoryCode} trong menu {@code menuCode}; không biết menu (ô SQL chỉ khai
     * {@code DEPENDS_ON=CATEGORY_CODE}, chứng từ mở ngoài menu) ⇒ gộp qua mọi menu như {@link #codesOfGroup}.
     * Luôn có ít nhất một phần tử khi có nhóm.
     */
    public static List<String> codesOf(String menuCode, String categoryCode) {
        String group = norm(categoryCode);
        String menu = norm(menuCode);
        if (group == null) {
            return List.of();
        }
        CategoryCodesResolver r = INSTANCE.get();
        List<String> found = r == null ? List.of() : r.lookup(menu, group);
        return found.isEmpty() ? List.of(group) : found;
    }

    /** {@link #codesOf} dạng chuỗi phẩy — giá trị biến {@code CATEGORY_CODES}; nhóm rỗng ⇒ {@code null}. */
    public static String codesTextOf(String menuCode, String categoryCode) {
        List<String> codes = codesOf(menuCode, categoryCode);
        return codes.isEmpty() ? null : String.join(SEPARATOR, codes);
    }

    /** Mã loại hàng của nhóm {@code groupCode} gộp qua MỌI menu (không biết menu); không có dòng ⇒ {@code [groupCode]}. */
    public static List<String> codesOfGroup(String groupCode) {
        String group = norm(groupCode);
        if (group == null) {
            return List.of();
        }
        CategoryCodesResolver r = INSTANCE.get();
        List<String> found = r == null ? List.of() : r.lookup(null, group);
        return found.isEmpty() ? List.of(group) : found;
    }

    /**
     * Quy một mã về MÃ NHÓM: đã là mã nhóm (CODE của một dòng {@code *_CATEGORY_CODE}) ⇒ chính nó; là mã loại hàng
     * nằm trong VALUE của đúng MỘT nhóm ⇒ mã nhóm đó (chứng từ cũ lưu {@code VT-CHCN} ⇒ {@code VT}); còn lại ⇒ giữ
     * nguyên. Mã rỗng ⇒ {@code null}.
     */
    public static String groupOf(String code) {
        String c = norm(code);
        if (c == null) {
            return null;
        }
        CategoryCodesResolver r = INSTANCE.get();
        return r == null ? c : r.resolveGroup(c);
    }

    String resolveGroup(String code) {
        List<String[]> rows = groupRows();
        for (String[] row : rows) {
            if (code.equalsIgnoreCase(row[0])) {
                return row[0];
            }
        }
        Set<String> owners = new LinkedHashSet<>();
        for (String[] row : rows) {
            for (String part : parse(java.util.Collections.singletonList(row[1]))) {
                if (code.equalsIgnoreCase(part)) {
                    owners.add(row[0].toUpperCase(Locale.ROOT));
                }
            }
        }
        return owners.size() == 1 ? owners.iterator().next() : code;
    }

    private List<String[]> groupRows() {
        long now = System.nanoTime();
        GroupTable t = groups.get();
        if (t != null && now < t.expiresAtNanos()) {
            return t.rows();
        }
        try {
            List<String[]> rows = queryGroups();
            groups.set(new GroupTable(rows, now + TimeUnit.SECONDS.toNanos(TTL_SECONDS)));
            return rows;
        } catch (RuntimeException e) {
            log.warn("Tra bảng nhóm loại hàng AP_DOMAIN lỗi, giữ nguyên mã: {}", e.getMessage());
            return List.of(); // không nhớ kết quả lỗi
        }
    }

    /** (mã nhóm, VALUE) của mọi dòng {@code *_CATEGORY_CODE} đang hiệu lực; tách ra để test không cần CSDL. */
    protected List<String[]> queryGroups() {
        if (jdbc == null) {
            return List.of();
        }
        return jdbc.query("SELECT CODE, VALUE FROM AP_DOMAIN WHERE SUBSTR(TYPE, -LENGTH(:sfx)) = :sfx AND STATUS = 1"
                        + " ORDER BY TYPE, ID", new MapSqlParameterSource("sfx", TYPE_SUFFIX),
                (rs, i) -> new String[] {rs.getString(1), rs.getString(2)});
    }

    // ==== tra cứu ====

    /** {@code menuCode == null} ⇒ mọi TYPE kết thúc {@code _CATEGORY_CODE}. */
    List<String> lookup(String menuCode, String group) {
        String key = (menuCode == null ? "*" : menuCode.toUpperCase(Locale.ROOT)) + "|" + group.toUpperCase(Locale.ROOT);
        long now = System.nanoTime();
        Cached hit = cache.get(key);
        if (hit != null && now < hit.expiresAtNanos()) {
            return hit.codes();
        }
        List<String> codes;
        try {
            codes = parse(query(menuCode, group));
        } catch (RuntimeException e) {
            log.warn("Tra AP_DOMAIN {} cho nhóm {} lỗi, dùng mã nhóm: {}",
                    menuCode == null ? "%" + TYPE_SUFFIX : menuCode + TYPE_SUFFIX, group, e.getMessage());
            return List.of(); // không nhớ kết quả lỗi
        }
        if (cache.size() >= MAX_CACHE_ENTRIES) {
            cache.clear();
        }
        cache.put(key, new Cached(codes, now + TimeUnit.SECONDS.toNanos(TTL_SECONDS)));
        return codes;
    }

    /** Xoá bộ nhớ đệm — cho test và khi cấu hình đổi. */
    public void evict() {
        cache.clear();
        groups.set(null);
    }

    /** Các ô {@code VALUE} thô của nhóm; tách ra để test không cần CSDL. */
    protected List<String> query(String menuCode, String group) {
        if (jdbc == null) {
            return List.of();
        }
        MapSqlParameterSource params = new MapSqlParameterSource("code", group);
        String sql;
        if (menuCode == null) {
            // Hậu tố so bằng SUBSTR (không LIKE): '_' là ký tự đại diện của LIKE
            sql = "SELECT VALUE FROM AP_DOMAIN WHERE SUBSTR(TYPE, -LENGTH(:sfx)) = :sfx"
                    + " AND UPPER(CODE) = UPPER(:code) AND STATUS = 1 ORDER BY TYPE, ID";
            params.addValue("sfx", TYPE_SUFFIX);
        } else {
            sql = "SELECT VALUE FROM AP_DOMAIN WHERE TYPE = :type AND UPPER(CODE) = UPPER(:code) AND STATUS = 1 ORDER BY ID";
            params.addValue("type", menuCode + TYPE_SUFFIX);
        }
        return new ArrayList<>(jdbc.queryForList(sql, params, String.class));
    }

    /** Gộp các ô VALUE (phẩy) thành danh sách mã không trùng, giữ thứ tự và chữ hoa/thường như đã khai. */
    static List<String> parse(List<String> values) {
        Set<String> out = new LinkedHashSet<>();
        for (String value : values) {
            if (value == null) {
                continue;
            }
            for (String part : value.split(SEPARATOR)) {
                String code = norm(part);
                if (code != null) {
                    out.add(code);
                }
            }
        }
        return List.copyOf(out);
    }

    private static String norm(String s) {
        if (s == null || s.isBlank()) {
            return null;
        }
        return s.trim();
    }
}
