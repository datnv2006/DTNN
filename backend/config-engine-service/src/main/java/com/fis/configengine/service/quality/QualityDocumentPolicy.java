package com.fis.configengine.service.quality;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fis.configengine.dto.DocTypeConfigDto;
import jakarta.validation.ValidationException;

/** Opt-in contract stored in QUALITY_POLICY; other document types keep their existing behavior. */
public record QualityDocumentPolicy(String kind, String processKey, java.util.List<String> exportFields) {

    public static QualityDocumentPolicy of(DocTypeConfigDto config, ObjectMapper mapper) {
        return config == null ? null : of(config.getRules(), mapper);
    }

    /**
     * Khoá tuỳ chọn: {@code exportFields}. Loại chứng từ Biên bản nhập đủ kho mà Phiếu kiểm nghiệm lô gắn vào KHÔNG còn ở đây —
     * nằm ở DOC_EXECUTION_CONFIG {@code full-stock-doc-types} (một nguồn dùng chung với inventory-service); khoá cũ
     * {@code fullStockDocTypes} nếu còn trong luật thì bị bỏ qua.
     */
    public static QualityDocumentPolicy of(java.util.List<com.fis.configengine.dto.DocFieldRuleConfigDto> rules, ObjectMapper mapper) {
        if (rules == null) return null;
        return rules.stream().filter(r -> "QUALITY_POLICY".equalsIgnoreCase(r.getRuleKind()))
                .map(r -> {
                    try {
                        var json = mapper.readTree(r.getRuleParam());
                        String kind = json.path("kind").asText();
                        // Luật chỉ mang cờ hành vi cho FE (không có kind): không phải chính sách Phiếu kiểm nghiệm / Bàn giao hồ sơ
                        if (kind.isBlank()) {
                            requireKnownFlagsOnly(json); // gõ sai khoá/`kind` ⇒ cấu hình hỏng, không im lặng coi là luật cờ
                            return null;
                        }
                        String process = json.path("processKey").asText();
                        if (!("HANDOVER".equals(kind) || "LAB".equals(kind)) || process.isBlank())
                            throw new IllegalArgumentException("kind/processKey");
                        var fields=new java.util.ArrayList<String>();
                        if(json.path("exportFields").isArray()) json.path("exportFields").forEach(n->fields.add(n.asText()));
                        return new QualityDocumentPolicy(kind, process, java.util.List.copyOf(fields));
                    } catch (Exception e) {
                        throw new ValidationException("Cấu hình chính sách chất lượng không hợp lệ.", e);
                    }
                }).filter(java.util.Objects::nonNull).findFirst().orElse(null);
    }
    /**
     * Cờ hành vi của FE (luật không có {@code kind}); khoá khác ⇒ hỏng. Khớp {@code QualityFlags} của FE.
     * <b>Ràng buộc:</b> thêm cờ chỉ-FE mới ở QUALITY_POLICY phải cập nhật tập này (category-service không kiểm khoá QUALITY_POLICY).
     */
    static final java.util.Set<String> FLAG_KEYS = java.util.Set.of("labStyle", "handoverRef", "standardHint", "vtPrototype",
            "blankCriteria", "inlineErrors", "handoverRowActions", "submitSignPin");

    private static void requireKnownFlagsOnly(com.fasterxml.jackson.databind.JsonNode json) {
        if (!json.isObject() || json.isEmpty()) throw new IllegalArgumentException("empty");
        for (var it = json.fieldNames(); it.hasNext(); ) {
            if (!FLAG_KEYS.contains(it.next())) throw new IllegalArgumentException("unknown flag");
        }
        for (var value : json) {
            if (!value.isBoolean()) throw new IllegalArgumentException("flag type");
        }
    }
    public boolean lab() { return "LAB".equals(kind); }

    /**
     * Gửi duyệt trong hệ thống có người lập ký chân của mình — cờ {@code vtPrototype} hoặc {@code submitSignPin}, đúng điều
     * kiện FE hỏi PIN + kiểm chân người lập. Bật cho engine việc ký trước chân chưa tới lượt (md QLCL Tổng quan §4).
     */
    public static boolean initiatorSignsOwnStep(java.util.List<com.fis.configengine.dto.DocFieldRuleConfigDto> rules,
                                                ObjectMapper mapper) {
        if (rules == null) return false;
        for (var r : rules) {
            if (!"QUALITY_POLICY".equalsIgnoreCase(r.getRuleKind()) || r.getRuleParam() == null) continue;
            try {
                var json = mapper.readTree(r.getRuleParam());
                if (json.path("vtPrototype").asBoolean(false) || json.path("submitSignPin").asBoolean(false)) return true;
            } catch (Exception e) {
                // luật hỏng đã bị chặn ở of(...) khi nạp form; ở đây chỉ coi như không bật
            }
        }
        return false;
    }
}
