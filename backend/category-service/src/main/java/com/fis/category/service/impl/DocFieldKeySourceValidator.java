package com.fis.category.service.impl;

import com.business.common.repository.ApDomainRepository;
import com.fis.category.dto.DocFieldKeyDto;
import com.fis.category.constants.EndpointConfigConstants;
import com.fis.core.helper.MessageHelper;
import com.fis.integration.repository.ItgEndpointRepository;
import jakarta.validation.ValidationException;
import lombok.RequiredArgsConstructor;
import net.sf.jsqlparser.parser.CCJSqlParserUtil;
import net.sf.jsqlparser.schema.Column;
import net.sf.jsqlparser.statement.select.*;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Set;
import java.util.regex.Pattern;

/** Kiểm cấu hình lúc lưu; không thực thi câu SQL hoặc gọi API bên ngoài để thử nguồn. */
@Component
@RequiredArgsConstructor
public class DocFieldKeySourceValidator {
    private static final Pattern LITERAL = Pattern.compile("'(?:[^']++|'')*+'");
    /* Tách thành nhiều pattern nhỏ cho regex đỡ phức tạp; khớp bất kỳ pattern nào = bị cấm. */
    private static final Pattern FORBIDDEN_DDL_DML = Pattern.compile(
            "\\b(INSERT|UPDATE|DELETE|MERGE|DROP|ALTER|TRUNCATE|CREATE|GRANT|REVOKE)\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern FORBIDDEN_EXEC_TX = Pattern.compile(
            "\\b(EXEC|EXECUTE|CALL|COMMIT|ROLLBACK|BEGIN|DECLARE|LOCK|INTO)\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern FORBIDDEN_TOKENS = Pattern.compile("DBMS_|UTL_|--|/\\*", Pattern.CASE_INSENSITIVE);
    private final ApDomainRepository domains;
    private final ItgEndpointRepository endpoints;
    private final MessageHelper messages;

    public void validate(DocFieldKeyDto dto) {
        // NONE chỉ có nghĩa ở DOC_TYPE_FIELD (tắt vai của khoá cho 1 loại chứng từ), không là vai của khoá dùng chung
        if (has(dto.getLinkType()) && ("NONE".equalsIgnoreCase(dto.getLinkType().trim()) || !knownRole(dto.getLinkType()))) fail("docFieldKey.validation.linkType.invalid", dto.getLinkType());
        String kind = dto.getSourceKind();
        if (!has(kind)) return;
        String ref = dto.getSourceRef();
        if (!has(ref)) fail("docFieldKey.validation.sourceRef.required", kind);
        if (ref.getBytes(StandardCharsets.UTF_8).length > 2000) fail("docFieldKey.validation.sourceRef.tooLong", dto.getFieldKey());
        if ("AP_DOMAIN".equals(kind) && domains.findByTypeActive(ref).isEmpty()) {
            fail("docFieldKey.validation.sourceRef.notFound", ref);
        }
        if ("API".equals(kind) && endpoints.findByCodeAndActive(ref, 1)
                .filter(e -> EndpointConfigConstants.LOOKUP_TYPES.contains(e.getEndpointType())).isEmpty()) {
            fail("docFieldKey.validation.sourceRef.notFound", ref);
        }
        if ("SQL".equals(kind) && !allowedSql(ref)) fail("docFieldKey.validation.sql.invalid", dto.getFieldKey());
    }

    private boolean knownRole(String code) {
        return domains.findByTypeActive(DocFieldLinkTypeCatalog.TYPE).stream().anyMatch(d -> code.equals(d.getCode()));
    }

    static boolean allowedSql(String sql) {
        if (sql == null || sql.getBytes(StandardCharsets.UTF_8).length > 2000 || sql.indexOf(';') >= 0
                || !sql.stripLeading().matches("(?is)^SELECT\\b.*")
                || hasForbidden(LITERAL.matcher(sql).replaceAll("''"))) return false;
        try {
            var statement = CCJSqlParserUtil.parse(sql);
            if (!(statement instanceof Select select)) return false;
            Set<String> names = outputNames(select);
            return names.containsAll(Set.of("VALUE", "LABEL"));
        } catch (Exception ex) {
            return false;
        }
    }

    private static boolean hasForbidden(String sql) {
        return FORBIDDEN_DDL_DML.matcher(sql).find() || FORBIDDEN_EXEC_TX.matcher(sql).find()
                || FORBIDDEN_TOKENS.matcher(sql).find();
    }

    private static Set<String> outputNames(Select select) {
        if (select instanceof ParenthesedSelect nested) return outputNames(nested.getSelect());
        if (select instanceof SetOperationList set) return outputNames(set.getSelects().getFirst());
        Set<String> names = new HashSet<>();
        if (select instanceof PlainSelect plain) {
            for (var item : plain.getSelectItems()) {
                names.add(outputName(item).replace("\"", "").toUpperCase(java.util.Locale.ROOT));
            }
        }
        return names;
    }

    private static String outputName(SelectItem<?> item) {
        if (item.getAlias() != null) return item.getAlias().getName();
        if (item.getExpression() instanceof Column column) return column.getColumnName();
        return "";
    }

    private static boolean has(String s) { return s != null && !s.isBlank(); }
    private void fail(String key, String value) { throw new ValidationException(messages.getMessage(key, value)); }
}
