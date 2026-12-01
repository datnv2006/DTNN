package com.fis.bpm.read.service.impl;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fis.bpm.read.model.ApprovalStepDef.WarehouseSignRole;
import lombok.extern.slf4j.Slf4j;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Đọc property {@code signRoleByWarehouse} của userTask: mảng JSON
 * {@code [{"warehouseId":12,"signRole":"...","scopeLevel":"..."}]}.
 *
 * <p>Dữ liệu này do người dùng gõ ở màn Thiết kế quy trình nên KHÔNG tin: JSON hỏng hoặc dòng thiếu
 * {@code warehouseId}/{@code signRole} chỉ bị bỏ qua (WARN) chứ không làm hỏng cả quy trình — bước vẫn chạy
 * theo vai mặc định. Mỗi kho tối đa 1 dòng: trùng kho thì giữ dòng ĐẦU.</p>
 *
 * <p>Giới hạn: chuỗi thô quá {@value #MAX_RAW_CHARS} ký tự hoặc quá {@value #MAX_ROWS} dòng thì WARN + coi như rỗng.
 * Log KHÔNG in nguyên giá trị — chỉ độ dài + {@value #LOG_PREVIEW_CHARS} ký tự đầu đã bỏ CR/LF.</p>
 */
@Slf4j
final class SignRoleByWarehouseParser {

    static final int MAX_RAW_CHARS = 64 * 1024;
    static final int MAX_ROWS = 500;
    static final int LOG_PREVIEW_CHARS = 200;

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final TypeReference<List<Map<String, Object>>> ROWS = new TypeReference<>() {
    };

    private SignRoleByWarehouseParser() {
    }

    static List<WarehouseSignRole> parse(String stepKey, String raw) {
        if (raw == null || raw.isBlank()) {
            return List.of();
        }
        if (raw.length() > MAX_RAW_CHARS) {
            log.warn("Bước {}: bỏ qua signRoleByWarehouse vì quá lớn ({} ký tự, tối đa {}): {}", stepKey, raw.length(),
                    MAX_RAW_CHARS, preview(raw));
            return List.of();
        }
        List<Map<String, Object>> rows;
        try {
            rows = MAPPER.readValue(raw.trim(), ROWS);
        } catch (Exception ex) {
            // Không in ex.getMessage(): Jackson chèn đoạn nguồn vào thông điệp lỗi.
            log.warn("Bước {}: bỏ qua signRoleByWarehouse vì JSON hỏng ({}, {} ký tự): {}", stepKey,
                    ex.getClass().getSimpleName(), raw.length(), preview(raw));
            return List.of();
        }
        if (rows != null && rows.size() > MAX_ROWS) {
            log.warn("Bước {}: bỏ qua signRoleByWarehouse vì quá nhiều dòng ({}, tối đa {})", stepKey, rows.size(),
                    MAX_ROWS);
            return List.of();
        }
        return toRoles(stepKey, rows == null ? List.of() : rows);
    }

    private static List<WarehouseSignRole> toRoles(String stepKey, List<Map<String, Object>> rows) {
        List<WarehouseSignRole> result = new ArrayList<>();
        Set<Long> seen = new HashSet<>();
        for (Map<String, Object> row : rows) {
            WarehouseSignRole role = toRole(stepKey, row, seen);
            if (role != null) {
                result.add(role);
            }
        }
        return List.copyOf(result);
    }

    /** Trả null (đã log) khi dòng thiếu dữ liệu hoặc kho khai trùng — giữ dòng đầu. */
    private static WarehouseSignRole toRole(String stepKey, Map<String, Object> row, Set<Long> seen) {
        Long warehouseId = row == null ? null : toLong(row.get("warehouseId"));
        String signRole = row == null ? null : text(row.get("signRole"));
        if (warehouseId == null || signRole == null) {
            log.warn("Bước {}: bỏ qua dòng signRoleByWarehouse thiếu warehouseId/signRole", stepKey);
            return null;
        }
        if (!seen.add(warehouseId)) {
            log.warn("Bước {}: kho {} khai trùng trong signRoleByWarehouse — giữ dòng đầu", stepKey, warehouseId);
            return null;
        }
        return new WarehouseSignRole(warehouseId, signRole, text(row.get("scopeLevel")));
    }

    /** {@code LOG_PREVIEW_CHARS} ký tự đầu, CR/LF/điều khiển → khoảng trắng (chống chèn dòng log). */
    private static String preview(String raw) {
        String head = raw.length() > LOG_PREVIEW_CHARS ? raw.substring(0, LOG_PREVIEW_CHARS) : raw;
        return head.replaceAll("\\p{Cntrl}", " ");
    }

    private static Long toLong(Object v) {
        if (v instanceof Number n && n.doubleValue() == Math.rint(n.doubleValue())) {
            return n.longValue();
        }
        if (v instanceof String s && s.trim().matches("\\d{1,18}")) {
            return Long.parseLong(s.trim());
        }
        return null;
    }

    private static String text(Object v) {
        if (v == null) {
            return null;
        }
        String s = String.valueOf(v).trim();
        return s.isEmpty() ? null : s;
    }
}
