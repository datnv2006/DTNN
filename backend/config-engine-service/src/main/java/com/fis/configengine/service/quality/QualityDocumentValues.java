package com.fis.configengine.service.quality;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import com.fis.configengine.dto.DocSignatureDto;

/** Giá trị suy ra từ dữ liệu đã lưu, dùng chung khi dựng form, lưu và xuất danh sách. */
public final class QualityDocumentValues {
    private QualityDocumentValues() {}

    public static Optional<String> locationNode(Map<String, ?> attrs) {
        return List.of("LOT_ID", "COMPARTMENT_ID", "STOREHOUSE_ID", "WAREHOUSE_ID").stream()
                .map(key -> text(attrs.get(key))).filter(value -> value.matches("\\d+") && !value.matches("0+"))
                .findFirst();
    }

    private static String text(Object value) { return value == null ? "" : value.toString().trim(); }

    public static boolean hasThreeHandoverSignatures(List<DocSignatureDto> signatures) {
        return signatures != null && signatures.stream()
                .filter(signature -> "SIGNED".equals(signature.getSignResult()) && signature.getSignedAt() != null)
                .map(DocSignatureDto::getSignRole).filter(role -> role != null && !role.isBlank()).distinct().count() >= 3;
    }
}
