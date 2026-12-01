package com.fis.configengine.service.impl;

import com.fis.configengine.dto.DocHeaderDto;
import com.fis.configengine.dto.DocTypeConfigDto;
import com.fis.configengine.service.DocTypePolicyService;
import com.fis.configengine.service.validation.DocFieldExpressionEvaluator;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Ô "Biên bản lấy mẫu" ({@code SAMPLING_MINUTES_NO}) của phiếu nhập kho vật tư: biên bản lấy mẫu của CHÍNH luồng nhập,
 * khoá ({@code READONLY_WHEN = ALWAYS}). Biên bản lập SAU khi nhập kho nên lúc tạo phiếu nguồn còn rỗng và snapshot
 * {@code SOURCE_VALUE()} trống mãi ⇒ ô trống thì suy ra lúc ĐỌC từ biên bản lấy mẫu (mã theo ACTION_POLICY) cùng {@code PROCESS_INSTANCE_ID}.
 * Không ghi DB: phiếu đã duyệt/ký không bị sửa, lần lưu sau {@code DocFieldPolicyService} cũng bỏ giá trị client gửi.
 */
@Component
@RequiredArgsConstructor
public class DocSamplingRefResolver {

    static final String FIELD_KEY = "SAMPLING_MINUTES_NO";

    /** Biên bản mới nhất còn hiệu lực (kể cả đang dự thảo — số đã cấp lúc lập). Mã loại nguồn lấy từ ACTION_POLICY. */
    private static final String SQL = "SELECT h.DOC_NO FROM DOC_HEADER h WHERE h.PROCESS_INSTANCE_ID = :pid "
            + "AND h.DOC_TYPE_CODE IN (:types) AND h.STATUS = 1 AND h.DOC_NO IS NOT NULL "
            + "AND NVL(h.APPROVAL_STATUS, '-') NOT IN ('DaHuy', 'TuChoi') ORDER BY h.DOC_HEADER_ID DESC";

    private final NamedParameterJdbcTemplate jdbc;
    private final DocTypePolicyService policies;

    public void fill(DocTypeConfigDto config, String processInstanceId, DocHeaderDto dto) {
        if (isBlank(processInstanceId) || !derivedField(config)) {
            return;
        }
        // ACTION_POLICY.derivedRefDocTypes[SAMPLING_MINUTES_NO] = mã loại biên bản nguồn; chưa khai ⇒ không suy
        List<String> sourceTypes = policies.derivedRefDocTypes(config,
                com.fis.configengine.service.DocConfiguredAccessService.context(dto, dto.getAttrs())).get(FIELD_KEY);
        if (sourceTypes == null || sourceTypes.isEmpty()) {
            return;
        }
        Map<String, String> attrs = dto.getAttrs() == null ? Map.of() : dto.getAttrs();
        if (!isBlank(attrs.get(FIELD_KEY))) {
            return;
        }
        jdbc.queryForList(SQL, Map.of("pid", processInstanceId, "types", sourceTypes), String.class).stream().findFirst().ifPresent(no -> {
            Map<String, String> filled = new LinkedHashMap<>(attrs);
            filled.put(FIELD_KEY, no);
            dto.setAttrs(filled);
        });
    }

    /** Chỉ chứng từ khai ô này là ô khoá luôn mới suy; ô chọn tay thì giữ đúng giá trị người dùng đã chọn. */
    private static boolean derivedField(DocTypeConfigDto config) {
        return config != null && config.getFields() != null && config.getFields().stream()
                .anyMatch(f -> FIELD_KEY.equals(f.getFieldKey()) && DocFieldExpressionEvaluator.isAlways(f.getReadonlyWhen()));
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }
}
