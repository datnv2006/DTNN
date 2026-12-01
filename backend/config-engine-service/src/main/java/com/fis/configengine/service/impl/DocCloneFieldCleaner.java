package com.fis.configengine.service.impl;

import com.fis.configengine.dto.DocHeaderDto;
import com.fis.configengine.entity.DocType;
import com.fis.configengine.entity.DocTypeField;
import com.fis.configengine.repository.DocTypeFieldRepository;
import com.fis.configengine.repository.DocTypeRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Nhân bản chứng từ: xoá trắng các trường cấu hình {@code DOC_TYPE_FIELD.CLEAR_ON_CLONE = 1} của loại chứng từ
 * (vd số QĐ tham chiếu). Đặt giá trị rỗng chứ không bỏ khoá — khoá STORAGE=HEADER rỗng thì luồng tạo ghi NULL
 * vào cột DOC_HEADER; bỏ khoá thì cột header chép từ bản gốc còn nguyên. Số chứng từ tự sinh không cần cờ này.
 */
@Component
@RequiredArgsConstructor
public class DocCloneFieldCleaner {

    private final DocTypeRepository docTypeRepository;
    private final DocTypeFieldRepository docTypeFieldRepository;

    public void clear(String docTypeCode, DocHeaderDto copy) {
        if (docTypeCode == null || copy == null) {
            return;
        }
        List<DocTypeField> flagged = docTypeRepository.findByCodeIgnoreCase(docTypeCode)
                .map(DocType::getDocTypeId)
                .map(docTypeFieldRepository::findByDocTypeId)
                .orElse(List.of())
                .stream()
                .filter(f -> Integer.valueOf(1).equals(f.getClearOnClone()) && !Integer.valueOf(0).equals(f.getStatus()))
                .toList();
        if (flagged.isEmpty()) {
            return;
        }
        Map<String, String> attrs = copy.getAttrs() == null ? new LinkedHashMap<>() : new LinkedHashMap<>(copy.getAttrs());
        Map<String, List<Map<String, String>>> grids = copy.getGridAttrs() == null
                ? null : new LinkedHashMap<>(copy.getGridAttrs());
        for (DocTypeField field : flagged) {
            if (field.getGridKey() == null) {
                attrs.put(field.getFieldKey(), "");
            } else if (grids != null && grids.get(field.getGridKey()) != null) {
                grids.put(field.getGridKey(), clearColumn(grids.get(field.getGridKey()), field.getFieldKey()));
            }
        }
        copy.setAttrs(attrs);
        copy.setGridAttrs(grids);
    }

    private static List<Map<String, String>> clearColumn(List<Map<String, String>> rows, String fieldKey) {
        return rows.stream().map(row -> {
            Map<String, String> copy = new LinkedHashMap<>(row);
            if (copy.containsKey(fieldKey)) {
                copy.put(fieldKey, "");
            }
            return copy;
        }).toList();
    }
}
