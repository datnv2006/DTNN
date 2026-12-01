package com.fis.configengine.service.validation;

import com.fis.configengine.constants.AppConstants;
import com.fis.configengine.dto.DocFieldOptionDto;
import com.fis.configengine.entity.DocFieldKey;
import com.fis.configengine.entity.DocTypeField;
import com.fis.configengine.repository.DocFieldKeyRepository;
import com.fis.configengine.repository.DocTypeFieldRepository;
import com.fis.configengine.repository.DocTypeRepository;
import com.fis.configengine.service.DocFieldOptionService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Giá trị cột lưới do BE tự tính: cột có nguồn SQL và {@code READONLY_WHEN = ALWAYS} (người dùng không nhập được, giá trị chỉ
 * đến từ nguồn). Luật so sánh với cột loại này phải lấy giá trị từ nguồn, không tin giá trị client gửi — client gọi API bỏ trống
 * hoặc sửa được (E2E 30/10 G-02: Lệnh nhập kho không gửi {@code CONTRACT_QTY} thì luật tổng ≤ SL hợp đồng không chặn).
 *
 * <p>Không gắn với mã chứng từ / tên cột nào: cột nào khai nguồn SQL + chỉ đọc luôn đều được tính lại ở BE.</p>
 */
@Service
@RequiredArgsConstructor
public class DocGridServerValues {

    private static final String SOURCE_KIND_SQL = "SQL";
    private static final String READONLY_ALWAYS = "ALWAYS";

    private final DocTypeRepository docTypeRepository;
    private final DocTypeFieldRepository docTypeFieldRepository;
    private final DocFieldKeyRepository docFieldKeyRepository;
    private final DocFieldOptionService optionService;

    /** Cột {@code fieldKey} của lưới {@code gridKey} có phải cột BE tự tính (nguồn SQL, chỉ đọc luôn) không. */
    public boolean isServerDerived(String docTypeCode, String gridKey, String fieldKey) {
        return findField(docTypeCode, gridKey, fieldKey).filter(this::derived).isPresent();
    }

    /**
     * Giá trị nguồn của cột cho một dòng — VALUE của dòng nguồn đầu tiên, như {@code DocGridAttrEnricher} điền khi lưu. Tham số:
     * ô đầu form, đè bởi ô cùng dòng (cùng cách ghép của luật {@code SOURCE_MEMBER} cột lưới).
     *
     * @return {@code null} khi nguồn không trả dòng nào
     */
    public String valueFor(String docTypeCode, String gridKey, String fieldKey, Map<String, String> header,
                           Map<String, String> row) {
        Map<String, String> params = new LinkedHashMap<>();
        if (header != null) {
            header.forEach((k, v) -> {
                if (k != null && v != null) {
                    params.put(k, v);
                }
            });
        }
        if (row != null) {
            row.forEach((k, v) -> {
                if (k != null && v != null) {
                    params.put(k, v);
                }
            });
        }
        List<DocFieldOptionDto> options = optionService.getOptions(docTypeCode, fieldKey, gridKey, params);
        return options == null || options.isEmpty() ? null : options.getFirst().getValue();
    }

    private Optional<DocTypeField> findField(String docTypeCode, String gridKey, String fieldKey) {
        if (!StringUtils.hasText(docTypeCode) || !StringUtils.hasText(gridKey) || !StringUtils.hasText(fieldKey)) {
            return Optional.empty();
        }
        return docTypeRepository.findByCodeIgnoreCase(docTypeCode)
                .map(type -> docTypeFieldRepository.findByDocTypeId(type.getDocTypeId()))
                .orElse(List.of()).stream()
                .filter(f -> AppConstants.Status.isActive(f.getStatus()))
                .filter(f -> gridKey.equalsIgnoreCase(f.getGridKey()) && fieldKey.equalsIgnoreCase(f.getFieldKey()))
                .findFirst();
    }

    private boolean derived(DocTypeField field) {
        if (!READONLY_ALWAYS.equalsIgnoreCase(trim(field.getReadonlyWhen()))) {
            return false;
        }
        String kind = field.getSourceKind();
        String ref = field.getSourceRef();
        if (!StringUtils.hasText(kind) || !StringUtils.hasText(ref)) {
            DocFieldKey key = docFieldKeyRepository.findByFieldKeyIn(Set.of(field.getFieldKey())).stream()
                    .filter(k -> Objects.equals(k.getFieldKey(), field.getFieldKey())).findFirst().orElse(null);
            String keyKind = key == null ? null : key.getSourceKind();
            String keyRef = key == null ? null : key.getSourceRef();
            kind = StringUtils.hasText(kind) ? kind : keyKind;
            ref = StringUtils.hasText(ref) ? ref : keyRef;
        }
        return SOURCE_KIND_SQL.equalsIgnoreCase(trim(kind)) && StringUtils.hasText(ref);
    }

    private static String trim(String s) {
        return s == null ? null : s.trim();
    }
}
