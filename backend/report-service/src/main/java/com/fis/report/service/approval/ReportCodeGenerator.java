package com.fis.report.service.approval;

import com.fis.datapermission.context.DataScopeContext;
import com.fis.report.entity.ReportConfig;
import com.fis.report.entity.ReportInstance;
import com.fis.report.repository.ReportInstanceRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Sinh mã bản báo cáo theo {@code REPORT_CONFIG.CODE_PATTERN}.
 *
 * <p>Prototype có 21 tiền tố khác nhau nhưng chỉ 4 dạng mã, nên thay vì viết cứng 21 hàm thì khai một
 * chuỗi mẫu cho mỗi báo cáo. Placeholder hỗ trợ:</p>
 *
 * <pre>
 *   {yyyy} {MM} {dd}   năm/tháng/ngày của TIME bản báo cáo (thiếu TIME thì dùng ngày hiện tại)
 *   {NN} {NNN} …       số thứ tự, đệm bằng số chữ N, đếm theo CODE_SEQ_SCOPE
 *   {org}              ID đơn vị (REPORT_INSTANCE.ORG_ID)
 *   {p:TÊN_THAM_SỐ}    giá trị một tham số của bản báo cáo (vd {p:P_NAM}, {p:P_THANG})
 *   {tênBấtKỳ}         tra trong ngữ cảnh do {@link ReportCodeContextLoader} SELECT ra (vd {orgCode} ↔ cột
 *                      ORG_CODE, {department} ↔ DEPARTMENT) — không có thì để RỖNG, không báo lỗi
 * </pre>
 *
 * <p>Ví dụ thật: {@code 005.H{yyyy}{MM}-{NN}} → {@code 005.H202608-01};
 * {@code BC-TLK-{yyyy}{MM}{dd}-{NN}} → {@code BC-TLK-20260824-01}.</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ReportCodeGenerator {

    /** Phạm vi đếm {@code {NN}}. */
    public static final String SCOPE_GLOBAL = "GLOBAL";
    public static final String SCOPE_ORG = "ORG";
    public static final String SCOPE_ORG_PERIOD = "ORG_PERIOD";
    /** Tiền tố phạm vi đếm theo khuôn mã: {@code MATCH:department} (xem {@link #nextSeq(ReportConfig, ReportInstance, Map, Map)}). */
    public static final String SCOPE_MATCH_PREFIX = "MATCH:";
    /**
     * Giá trị của token được đánh dấu trong {@code MATCH:} là một đoạn mã — không chứa {@code /}. Được chứa {@code -}
     * vì đuôi mã Điểm kho là TÊN Điểm kho theo BA (vd "Điểm kho Phụng Thượng - Chi cục DTNN Sơn Tây").
     */
    private static final String MATCH_SEGMENT_REGEX = "[^/]*";

    private static final Pattern TOKEN = Pattern.compile("\\{([A-Za-z][\\w:]*)}");
    private static final Pattern SEQ = Pattern.compile("N+");
    private static final String DEFAULT_PATTERN = "{yyyy}{MM}-{NN}";

    private final ReportInstanceRepository repository;

    /**
     * Cấp số thứ tự kế tiếp cho một bản.
     *
     * <p>Bọc {@code runUnscoped} vì đây là truy vấn <b>toàn vẹn dữ liệu</b>: phân quyền dữ liệu che
     * mất bản của người khác thì số thứ tự cấp lại trùng, và lỗi chỉ lộ ra khi vỡ ràng buộc UNIQUE
     * (500 với lỗi Oracle thô). Xem CLAUDE.md §16b.</p>
     */
    public int nextSeq(ReportConfig config, ReportInstance instance) {
        return nextSeq(config, instance, Map.of(), Map.of());
    }

    /**
     * Như {@link #nextSeq(ReportConfig, ReportInstance)}, kèm tham số và ngữ cảnh để dựng mã — cần cho phạm vi
     * {@code MATCH:<token,…>}: STT đếm trên các bản có mã cùng khuôn sau khi thay token {@code {N…}} và các token liệt
     * kê bằng ký tự đại diện. Vd {@code MATCH:department} với mẫu {@code CLBQG/{NNN}/{yyyy}/{orgCode}-{department}}
     * ⇒ một dãy cho mỗi Mã đơn vị + năm của kỳ, Chi cục và các Điểm kho dùng chung (spec 002 FR-056).
     */
    public int nextSeq(ReportConfig config, ReportInstance instance, Map<String, Object> params,
                       Map<String, String> context) {
        String scope = config.getCodeSeqScope() == null ? SCOPE_GLOBAL : config.getCodeSeqScope();
        if (isMatchScope(config)) {
            return nextMatchSeq(config, instance, params, context, scope.substring(SCOPE_MATCH_PREFIX.length()));
        }
        Long orgId = SCOPE_GLOBAL.equals(scope) ? null : instance.getOrgId();
        String periodType = SCOPE_ORG_PERIOD.equals(scope) ? instance.getPeriodType() : null;
        LocalDate time = SCOPE_ORG_PERIOD.equals(scope) ? instance.getTime() : null;
        int max = DataScopeContext.runUnscoped(
            () -> repository.maxCodeSeq(config.getReportConfigId(), orgId, periodType, time));
        return max + 1;
    }

    /** Báo cáo đếm STT theo khuôn mã ({@code CODE_SEQ_SCOPE = MATCH:…}) không. */
    public static boolean isMatchScope(ReportConfig config) {
        return config.getCodeSeqScope() != null && config.getCodeSeqScope().startsWith(SCOPE_MATCH_PREFIX);
    }

    /**
     * STT kế tiếp của phạm vi {@code MATCH:}: dựng khuôn mã (token STT và token liệt kê là ký tự đại diện, token khác lấy
     * giá trị thật), lọc thô bằng LIKE ở DB rồi lọc lại bằng regex để token đại diện chỉ khớp một đoạn mã — tránh đơn vị
     * bản lạ khác khuôn (vd thừa "/") lọt vào dãy. Bọc {@code runUnscoped} như {@link #nextSeq(ReportConfig, ReportInstance)}.
     */
    private int nextMatchSeq(ReportConfig config, ReportInstance instance, Map<String, Object> params,
                             Map<String, String> context, String tokenList) {
        Set<String> wildcards = Arrays.stream(tokenList.split(","))
                .map(String::trim).filter(t -> !t.isEmpty()).collect(Collectors.toSet());
        String pattern = patternOf(config);
        LocalDate reportDate = reportDateOf(instance);
        StringBuilder like = new StringBuilder();
        StringBuilder regex = new StringBuilder();
        Matcher m = TOKEN.matcher(pattern);
        int last = 0;
        while (m.find()) {
            appendLiteral(like, regex, pattern.substring(last, m.start()));
            String token = m.group(1);
            if (SEQ.matcher(token).matches()) {
                like.append('%');
                regex.append("\\d+");
            } else if (wildcards.contains(token)) {
                like.append('%');
                regex.append(MATCH_SEGMENT_REGEX);
            } else {
                appendLiteral(like, regex, tokenValue(token, reportDate, instance, params, context));
            }
            last = m.end();
        }
        appendLiteral(like, regex, pattern.substring(last));
        Pattern exact = Pattern.compile(regex.toString());
        List<Object[]> rows = DataScopeContext.runUnscoped(
                () -> repository.findCodeSeqsLike(config.getReportConfigId(), like.toString()));
        int max = rows.stream()
                .filter(r -> r[0] != null && exact.matcher(String.valueOf(r[0])).matches())
                .mapToInt(r -> r[1] == null ? 0 : ((Number) r[1]).intValue())
                .max().orElse(0);
        return max + 1;
    }

    /** Ghi một đoạn chữ cố định vào cả mẫu LIKE (escape {@code \ % _}) lẫn regex (trích nguyên văn). */
    private static void appendLiteral(StringBuilder like, StringBuilder regex, String text) {
        like.append(text.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_"));
        regex.append(Pattern.quote(text));
    }

    /** Mẫu mã của báo cáo; chưa khai thì {@code <mã báo cáo>{yyyy}{MM}-{NN}}. */
    private static String patternOf(ReportConfig config) {
        return (config.getCodePattern() == null || config.getCodePattern().isBlank())
                ? config.getCode() + DEFAULT_PATTERN
                : config.getCodePattern();
    }

    /** Ngày dùng cho {@code {yyyy}{MM}{dd}}: TIME của bản (đầu kỳ), thiếu thì ngày hiện tại. */
    private static LocalDate reportDateOf(ReportInstance instance) {
        return instance.getTime() == null ? LocalDate.now(ZoneId.systemDefault()) : instance.getTime();
    }

    /** Dựng mã từ mẫu. {@code params} là tham số của bản báo cáo, phục vụ token {@code {p:...}}. */
    public String render(ReportConfig config, ReportInstance instance, Map<String, Object> params) {
        return render(config, instance, params, Map.of());
    }

    /** Dựng mã từ mẫu; {@code context} = giá trị đã SELECT sẵn, khoá đã chuẩn hoá bằng {@link #normalizeKey}. */
    public String render(ReportConfig config, ReportInstance instance, Map<String, Object> params,
                         Map<String, String> context) {
        String pattern = patternOf(config);
        LocalDate reportDate = reportDateOf(instance);
        Matcher m = TOKEN.matcher(pattern);
        StringBuilder sb = new StringBuilder();
        while (m.find()) {
            String value = tokenValue(m.group(1), reportDate, instance, params, context);
            m.appendReplacement(sb, Matcher.quoteReplacement(value));
        }
        m.appendTail(sb);
        return sb.toString();
    }

    private static String tokenValue(String token, LocalDate today, ReportInstance instance,
                                     Map<String, Object> params, Map<String, String> context) {
        if (SEQ.matcher(token).matches()) {
            int seq = instance.getCodeSeq() == null ? 1 : instance.getCodeSeq();
            String zeroPadded = "%0" + token.length() + "d"; // độ rộng bằng số ký tự N trong token
            return String.format(zeroPadded, seq);
        }
        return switch (token) {
            case "yyyy" -> String.valueOf(today.getYear());
            case "MM" -> String.format("%02d", today.getMonthValue());
            case "dd" -> String.format("%02d", today.getDayOfMonth());
            case "org" -> instance.getOrgId() == null ? "" : String.valueOf(instance.getOrgId());
            default -> {
                if (token.startsWith("p:")) {
                    Object v = params == null ? null : params.get(token.substring(2));
                    yield v == null ? "" : String.valueOf(v);
                }
                String v = context == null ? null : context.get(normalizeKey(token));
                yield v == null ? "" : v;
            }
        };
    }

    /** {@code orgCode}, {@code ORG_CODE}, {@code org-code} là cùng một khoá: chữ thường, bỏ ký tự không phải chữ/số. */
    public static String normalizeKey(String name) {
        return name == null ? "" : name.replaceAll("[^A-Za-z0-9]", "").toLowerCase(java.util.Locale.ROOT);
    }

    /**
     * Các token hợp lệ — FE dùng để hiện chú thích và xem trước mã, không phải tự chép danh sách
     * rồi lệch với backend.
     */
    public static java.util.List<String> supportedTokens() {
        return java.util.List.of("{yyyy}", "{MM}", "{dd}", "{NN}", "{NNN}", "{org}", "{orgCode}", "{department}",
                "{p:TÊN_THAM_SỐ}");
    }
}
