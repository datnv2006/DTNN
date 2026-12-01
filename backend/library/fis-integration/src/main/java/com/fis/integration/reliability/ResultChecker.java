package com.fis.integration.reliability;

import com.jayway.jsonpath.Configuration;
import com.jayway.jsonpath.JsonPath;
import com.jayway.jsonpath.Option;
import com.fis.integration.exception.IntegrationException;
import com.fis.integration.model.EndpointConfig;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/**
 * Kiểm tra thành công NGHIỆP VỤ (nhiều API trả HTTP 200 nhưng mã lỗi nằm trong body).
 * {@code resultCheck} là một JsonPath: coi là thành công nếu trả về Boolean true,
 * hoặc một giá trị non-null khác "false"/"0". Rỗng = chỉ dựa vào HTTP 2xx.
 *
 * @author system
 * @since 2026-07-16
 */
@Slf4j
@Component
public class ResultChecker {

    private static final Configuration JSONPATH_CONFIG = Configuration.defaultConfiguration()
            .addOptions(Option.SUPPRESS_EXCEPTIONS, Option.DEFAULT_PATH_LEAF_TO_NULL);

    public void check(EndpointConfig cfg, String responseBody) {
        String expr = cfg.getResultCheck();
        if (!StringUtils.hasText(expr)) {
            return;
        }
        Object value;
        try {
            value = JsonPath.using(JSONPATH_CONFIG).parse(responseBody).read(expr);
        } catch (Exception ex) {
            throw new IntegrationException("RESULT_CHECK_FAILED",
                    "Không đánh giá được resultCheck '" + expr + "': " + ex.getMessage(), ex);
        }
        if (!isTruthy(value)) {
            throw new IntegrationException("BUSINESS_ERROR",
                    "Bên thứ 3 báo lỗi nghiệp vụ (resultCheck='" + expr + "' → " + value + ")");
        }
    }

    private boolean isTruthy(Object value) {
        if (value == null) {
            return false;
        }
        if (value instanceof Boolean b) {
            return b;
        }
        String s = String.valueOf(value).trim();
        return !s.isEmpty() && !"false".equalsIgnoreCase(s) && !"0".equals(s);
    }
}
