package com.fis.logging.logbook;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.zalando.logbook.BodyFilter;
import org.zalando.logbook.HeaderFilter;
import org.zalando.logbook.QueryFilter;
import org.zalando.logbook.autoconfigure.LogbookProperties;
import org.zalando.logbook.core.BodyFilters;
import org.zalando.logbook.core.HeaderFilters;
import org.zalando.logbook.core.QueryFilters;

/**
 * Che thong tin dang nhap trong log HTTP (Logbook): header, query, body JSON/form. Dung chung cho moi service.
 *
 * <p>Hai lop:
 * <ul>
 *   <li>PIN ky so ({@code X-Sim-Pin}, {@code pin}) LUON che, bat/tat khong anh huong.</li>
 *   <li>Credential (token, cookie, mat khau...) che khi {@code fis.logging.mask-sensitive.enabled=true} (mac dinh).
 *       Tat thi ve DUNG hanh vi truoc khi co lop nay: mac dinh cua Logbook (Authorization + 3 truong form OAuth) cong
 *       voi {@code logbook.obfuscate.*} cua service.</li>
 * </ul>
 * Logbook autoconfigure bo bean mac dinh khi ton tai bean cung kieu ({@code @ConditionalOnMissingBean}), nen day
 * dung lai cac filter mac dinh theo {@link LogbookProperties} de {@code logbook.obfuscate.*} van co tac dung.
 */
public final class SensitiveDataMasking {

    static final String MASK = "XXX";

    private static final Set<String> PIN_HEADERS = Set.of("x-sim-pin");
    private static final Set<String> PIN_FIELDS = Set.of("pin");

    private static final Set<String> CREDENTIAL_HEADERS =
            Set.of("authorization", "proxy-authorization", "x-fake-admin-key");
    private static final Set<String> CREDENTIAL_PARAMS =
            Set.of("access_token", "refresh_token", "id_token", "code", "client_secret", "password");
    // camelCase di kem: body SsoRefreshRequest dung refreshToken (khop khong phan biet hoa thuong, khong quy doi _/camel).
    private static final Set<String> CREDENTIAL_JSON_FIELDS = Set.of("access_token", "refresh_token", "id_token",
            "client_secret", "password", "token", "accesstoken", "refreshtoken", "idtoken");

    private SensitiveDataMasking() {
    }

    public static HeaderFilter headerFilter(LogbookProperties props, boolean credentialMasking) {
        Set<String> full = new HashSet<>(PIN_HEADERS);
        if (credentialMasking) {
            full.addAll(CREDENTIAL_HEADERS);
        }
        HeaderFilter mine = HeaderFilters.eachHeader((name, value) -> maskHeader(name, value, full, credentialMasking));
        return HeaderFilter.merge(legacyHeaderFilter(props), mine);
    }

    public static QueryFilter queryFilter(LogbookProperties props, boolean credentialMasking) {
        Set<String> names = new HashSet<>(PIN_FIELDS);
        if (credentialMasking) {
            names.addAll(CREDENTIAL_PARAMS);
        }
        return QueryFilter.merge(legacyQueryFilter(props), queryMasker(names));
    }

    public static BodyFilter bodyFilter(boolean credentialMasking) {
        Set<String> json = new HashSet<>(PIN_FIELDS);
        Set<String> form = new HashSet<>(PIN_FIELDS);
        if (credentialMasking) {
            json.addAll(CREDENTIAL_JSON_FIELDS);
            form.addAll(CREDENTIAL_PARAMS);
        }
        QueryFilter formMasker = queryMasker(form);
        Pattern jsonPattern = jsonFieldPattern(json);
        BodyFilter mine = (contentType, body) -> {
            if (body == null || body.isEmpty()) {
                return body;
            }
            if (contentType != null && contentType.toLowerCase(Locale.ROOT).contains("x-www-form-urlencoded")) {
                return formMasker.filter(body);
            }
            return looksLikeJson(contentType, body) ? maskJson(jsonPattern, body) : body;
        };
        // Bean BodyFilter cua ta lam Logbook bo bean mac dinh -> gop lai BodyFilters.defaultValue() (OAuth form).
        return BodyFilter.merge(BodyFilters.defaultValue(), mine);
    }

    private static HeaderFilter legacyHeaderFilter(LogbookProperties props) {
        Set<String> headers = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        headers.addAll(props.getObfuscate().getHeaders());
        return headers.isEmpty() ? HeaderFilters.defaultValue()
                : HeaderFilters.replaceHeaders(headers, props.getObfuscate().getReplacement());
    }

    private static QueryFilter legacyQueryFilter(LogbookProperties props) {
        List<String> parameters = props.getObfuscate().getParameters();
        return parameters.isEmpty() ? QueryFilters.defaultValue()
                : QueryFilters.replaceQuery(new HashSet<>(parameters)::contains, props.getObfuscate().getReplacement());
    }

    private static QueryFilter queryMasker(Set<String> lowerNames) {
        Predicate<String> match = name -> lowerNames.contains(name.toLowerCase(Locale.ROOT));
        return QueryFilters.replaceQuery(match, MASK);
    }

    private static String maskHeader(String name, String value, Set<String> full, boolean cookies) {
        String key = name.toLowerCase(Locale.ROOT);
        if (full.contains(key)) {
            return MASK;
        }
        if (cookies && "cookie".equals(key)) {
            return maskCookies(value, false);
        }
        if (cookies && "set-cookie".equals(key)) {
            return maskCookies(value, true);
        }
        return value;
    }

    /** Giu ten cookie, che gia tri. {@code Set-Cookie}: chi cap dau la gia tri, phan con lai (Path, HttpOnly...) la thuoc tinh. */
    static String maskCookies(String header, boolean setCookie) {
        if (header == null) {
            return null;
        }
        String[] parts = header.split(";", -1);
        List<String> out = new ArrayList<>(parts.length);
        for (int i = 0; i < parts.length; i++) {
            String part = parts[i];
            int eq = part.indexOf('=');
            boolean isValuePair = !setCookie || i == 0;
            out.add(isValuePair && eq > 0 ? part.substring(0, eq + 1) + MASK : part);
        }
        return String.join(";", out);
    }

    private static boolean looksLikeJson(String contentType, String body) {
        if (contentType != null && contentType.toLowerCase(Locale.ROOT).contains("json")) {
            return true;
        }
        String trimmed = body.stripLeading();
        return !trimmed.isEmpty() && (trimmed.charAt(0) == '{' || trimmed.charAt(0) == '[');
    }

    // "key" : "chuoi" | so | true/false/null  (khong xu ly gia tri la object/mang - khong gap voi cac khoa nay)
    private static Pattern jsonFieldPattern(Set<String> lowerNames) {
        StringBuilder alt = new StringBuilder();
        for (String n : lowerNames) {
            alt.append(alt.isEmpty() ? "" : "|").append(Pattern.quote(n));
        }
        return Pattern.compile("(\"(?:" + alt + ")\"\\s*:\\s*)(\"(?:[^\"\\\\]|\\\\.)*\"|[^,}\\]\\s]+)",
                Pattern.CASE_INSENSITIVE);
    }

    private static String maskJson(Pattern pattern, String body) {
        Matcher m = pattern.matcher(body);
        return m.replaceAll(r -> Matcher.quoteReplacement(r.group(1) + "\"" + MASK + "\""));
    }
}
