package com.fis.report.service.execution;

import com.fis.core.helper.MessageHelper;
import com.fis.report.entity.ReportApi;
import com.fis.report.utils.SqlParameterParser;
import jakarta.validation.ValidationException;
import lombok.extern.slf4j.Slf4j;
import org.json.JSONArray;
import org.json.JSONObject;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.sql.CallableStatement;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Thực thi nguồn dữ liệu API (REPORT_API) để nạp option động cho tham số dạng chọn (refresh-by).
 * type 1 = JSON tĩnh, 2 = SQL, 3 = REST, 4 = Oracle procedure trả SYS_REFCURSOR.
 */
@Slf4j
@Service
public class ApiDataService {

    public static final int TYPE_JSON = 1;
    public static final int TYPE_SQL = 2;
    public static final int TYPE_REST = 3;
    public static final int TYPE_PROCEDURE = 4;

    private static final Pattern REST_PARAM = Pattern.compile("\\{\\s*(\\w+)\\s*\\}");
    private static final Pattern PROCEDURE_PARAM = Pattern.compile("^\\s*+:(\\w++)\\s*+$");

    private final DynamicDataSourceManager dataSourceManager;
    private final MessageHelper messageHelper;
    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10)).build();

    public ApiDataService(DynamicDataSourceManager dataSourceManager, MessageHelper messageHelper) {
        this.dataSourceManager = dataSourceManager;
        this.messageHelper = messageHelper;
    }

    /** Lấy danh sách dòng dữ liệu từ nguồn API; inputParams: mã tham số nguồn → giá trị. */
    public List<Map<String, Object>> fetchRows(ReportApi api, Map<String, Object> inputParams) {
        if (api == null) {
            return List.of();
        }
        Map<String, Object> params = inputParams == null ? Map.of() : inputParams;
        int type = api.getType() != null ? api.getType() : TYPE_JSON;
        return switch (type) {
            case TYPE_SQL -> fetchSql(api, params);
            case TYPE_REST -> fetchRest(api, params);
            case TYPE_PROCEDURE -> fetchProcedure(api, params);
            default -> fetchJson(api);
        };
    }

    /** JSON tĩnh: contents là mảng JSON [{...},...]. */
    private List<Map<String, Object>> fetchJson(ReportApi api) {
        String contents = api.getContents();
        if (contents == null || contents.isBlank()) {
            return List.of();
        }
        try {
            return toRows(new JSONArray(contents));
        } catch (Exception e) {
            throw new ValidationException(messageHelper.getMessage("reportApi.run.invalidJson", e.getMessage()));
        }
    }

    /** SQL: thay :param bằng ? theo thứ tự, chạy trên pool kết nối của nguồn. */
    private List<Map<String, Object>> fetchSql(ReportApi api, Map<String, Object> params) {
        if (api.getReportConnectionId() == null) {
            throw new ValidationException(messageHelper.getMessage("reportApi.run.sqlConnectionMissing"));
        }
        SqlParameterParser.ParsedSql parsedSql = SqlParameterParser.parse(api.getContents());
        List<Map<String, Object>> rows = new ArrayList<>();
        try (Connection conn = dataSourceManager.getConnection(api.getReportConnectionId());
             PreparedStatement ps = conn.prepareStatement(parsedSql.sql())) {
            for (int i = 0; i < parsedSql.parameters().size(); i++) {
                ps.setObject(i + 1, params.get(parsedSql.parameters().get(i)));
            }
            try (ResultSet rs = ps.executeQuery()) {
                ResultSetMetaData md = rs.getMetaData();
                int cols = md.getColumnCount();
                while (rs.next()) {
                    Map<String, Object> row = new LinkedHashMap<>();
                    for (int c = 1; c <= cols; c++) {
                        row.put(md.getColumnLabel(c), rs.getObject(c));
                    }
                    rows.add(row);
                }
            }
        } catch (ValidationException e) {
            throw e;
        } catch (Exception e) {
            throw new ValidationException(messageHelper.getMessage("reportApi.run.sqlFailed", e.getMessage()));
        }
        return rows;
    }

    /**
     * Oracle procedure source. CONTENTS is a procedure name and its IN bind placeholders, for example
     * {@code PCK_REPORT_NGUYENDQ2.SP_GET_ORG_UNIT_TREE(:p_root_id, :p_only_active)}.
     * The procedure must return its SYS_REFCURSOR as the final OUT argument.
     */
    private List<Map<String, Object>> fetchProcedure(ReportApi api, Map<String, Object> params) {
        if (api.getReportConnectionId() == null) {
            throw new ValidationException(messageHelper.getMessage("reportApi.run.procedureConnectionMissing"));
        }

        ProcedureCall procedureCall = parseProcedureCall(api.getContents());
        String placeholders = String.join(", ", Collections.nCopies(procedureCall.parameters().size() + 1, "?"));
        // Safe: the procedure identifier matched the strict unquoted-name whitelist above; all values are JDBC binds.
        String callSql = "{call " + procedureCall.name() + "(" + placeholders + ")}";
        return executeProcedure(api.getReportConnectionId(), procedureCall.parameters(), params, callSql);
    }

    private ProcedureCall parseProcedureCall(String contents) {
        String value = contents == null ? "" : contents;
        int nameStart = skipRegexWhitespace(value, 0);
        int nameEnd = findProcedureNameEnd(value, nameStart);
        int argumentsStart = findArgumentsStart(value, nameEnd);
        int argumentsEnd = findArgumentsEnd(value, argumentsStart);
        validateProcedureSuffix(value, argumentsEnd + 1);

        String name = value.substring(nameStart, nameEnd);
        String arguments = value.substring(argumentsStart, argumentsEnd).trim();
        return new ProcedureCall(name, parseProcedureParameters(arguments));
    }

    private int findProcedureNameEnd(String value, int position) {
        int nameParts = 0;
        while (true) {
            position = readProcedureNamePart(value, position);
            nameParts++;
            if (position >= value.length() || value.charAt(position) != '.') {
                return position;
            }
            if (nameParts == 3) {
                throw invalidProcedureCall();
            }
            position++;
        }
    }

    private int readProcedureNamePart(String value, int position) {
        if (position >= value.length() || !isAsciiLetter(value.charAt(position))) {
            throw invalidProcedureCall();
        }
        position++;
        while (position < value.length() && isProcedureNamePart(value.charAt(position))) {
            position++;
        }
        return position;
    }

    private int findArgumentsStart(String value, int nameEnd) {
        int position = skipRegexWhitespace(value, nameEnd);
        if (position >= value.length() || value.charAt(position) != '(') {
            throw invalidProcedureCall();
        }
        return position + 1;
    }

    private int findArgumentsEnd(String value, int argumentsStart) {
        int argumentsEnd = value.indexOf(')', argumentsStart);
        int nestedStart = value.indexOf('(', argumentsStart);
        if (argumentsEnd < 0 || (nestedStart >= 0 && nestedStart < argumentsEnd)) {
            throw invalidProcedureCall();
        }
        return argumentsEnd;
    }

    private void validateProcedureSuffix(String value, int position) {
        position = skipRegexWhitespace(value, position);
        if (position < value.length() && value.charAt(position) == ';') {
            position = skipRegexWhitespace(value, position + 1);
        }
        if (position != value.length()) {
            throw invalidProcedureCall();
        }
    }

    private List<String> parseProcedureParameters(String arguments) {
        List<String> orderedParams = new ArrayList<>();
        if (arguments.isEmpty()) {
            return orderedParams;
        }
        for (String argument : arguments.split(",", -1)) {
            Matcher paramMatcher = PROCEDURE_PARAM.matcher(argument);
            if (!paramMatcher.matches()) {
                throw invalidProcedureCall();
            }
            orderedParams.add(paramMatcher.group(1));
        }
        return orderedParams;
    }

    private ValidationException invalidProcedureCall() {
        return new ValidationException(messageHelper.getMessage("reportApi.run.procedureInvalid"));
    }

    private static boolean isAsciiLetter(char value) {
        return (value >= 'A' && value <= 'Z') || (value >= 'a' && value <= 'z');
    }

    private static boolean isProcedureNamePart(char value) {
        return isAsciiLetter(value) || (value >= '0' && value <= '9')
                || value == '_' || value == '$' || value == '#';
    }

    private static int skipRegexWhitespace(String value, int position) {
        while (position < value.length()) {
            char current = value.charAt(position);
            if (current != ' ' && current != '\t' && current != '\n'
                    && current != '\u000B' && current != '\f' && current != '\r') {
                break;
            }
            position++;
        }
        return position;
    }

    private List<Map<String, Object>> executeProcedure(
            Long connectionId, List<String> orderedParams, Map<String, Object> params, String callSql) {
        List<Map<String, Object>> rows = new ArrayList<>();
        try (Connection conn = dataSourceManager.getConnection(connectionId);
             CallableStatement statement = conn.prepareCall(callSql)) {
            for (int i = 0; i < orderedParams.size(); i++) {
                ReportQueryExecutor.bindParameter(statement, i + 1, params.get(orderedParams.get(i)));
            }
            int cursorIndex = orderedParams.size() + 1;
            statement.registerOutParameter(cursorIndex, ReportQueryExecutor.ORACLE_REF_CURSOR_SQL_TYPE);
            statement.execute();
            try (ResultSet rs = statement.getObject(cursorIndex, ResultSet.class)) {
                if (rs == null) {
                    throw new ValidationException(messageHelper.getMessage("reportApi.run.procedureCursorMissing"));
                }
                ResultSetMetaData md = rs.getMetaData();
                int cols = md.getColumnCount();
                while (rs.next()) {
                    Map<String, Object> row = new LinkedHashMap<>();
                    for (int c = 1; c <= cols; c++) {
                        row.put(md.getColumnLabel(c), rs.getObject(c));
                    }
                    rows.add(row);
                }
            }
        } catch (ValidationException e) {
            throw e;
        } catch (SQLException e) {
            throw new ValidationException(
                    messageHelper.getMessage("reportApi.run.procedureFailed", e.getMessage()));
        }
        return rows;
    }

    private record ProcedureCall(String name, List<String> parameters) {
    }

    /** REST: thay {param} vào URL, GET, trả JSON mảng (hoặc {data:[...]}). */
    private List<Map<String, Object>> fetchRest(ReportApi api, Map<String, Object> params) {
        String url = api.getContents() == null ? "" : api.getContents();
        Matcher m = REST_PARAM.matcher(url);
        StringBuffer sb = new StringBuffer();
        while (m.find()) {
            Object v = params.get(m.group(1));
            m.appendReplacement(sb, Matcher.quoteReplacement(
                    URLEncoder.encode(v == null ? "" : String.valueOf(v), StandardCharsets.UTF_8)));
        }
        m.appendTail(sb);
        String finalUrl = sb.toString();
        try {
            HttpRequest req = HttpRequest.newBuilder(URI.create(finalUrl))
                    .timeout(Duration.ofSeconds(20)).GET().build();
            HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (resp.statusCode() >= 400) {
                throw new ValidationException(
                        messageHelper.getMessage("reportApi.run.restHttpError", resp.statusCode()));
            }
            return parseRestBody(resp.body() == null ? "" : resp.body().trim());
        } catch (ValidationException e) {
            throw e;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ValidationException(messageHelper.getMessage("reportApi.run.restFailed", e.getMessage()));
        } catch (Exception e) {
            throw new ValidationException(messageHelper.getMessage("reportApi.run.restFailed", e.getMessage()));
        }
    }

    private List<Map<String, Object>> parseRestBody(String body) {
        if (body.startsWith("[")) {
            return toRows(new JSONArray(body));
        }
        if (body.startsWith("{")) {
            JSONObject obj = new JSONObject(body);
            for (String key : List.of("data", "body", "content", "result", "items")) {
                if (obj.has(key) && obj.get(key) instanceof JSONArray arr) {
                    return toRows(arr);
                }
            }
        }
        return List.of();
    }

    private List<Map<String, Object>> toRows(JSONArray arr) {
        List<Map<String, Object>> rows = new ArrayList<>();
        for (int i = 0; i < arr.length(); i++) {
            Object item = arr.get(i);
            Map<String, Object> row = new LinkedHashMap<>();
            if (item instanceof JSONObject o) {
                for (String key : o.keySet()) {
                    Object v = o.get(key);
                    row.put(key, v == JSONObject.NULL ? null : v);
                }
            } else {
                row.put("value", item);
                row.put("label", item);
            }
            rows.add(row);
        }
        return rows;
    }
}
