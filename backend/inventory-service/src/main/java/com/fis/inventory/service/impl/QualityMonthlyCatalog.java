package com.fis.inventory.service.impl;

import com.business.common.entity.ApDomain;
import com.business.common.repository.ApDomainRepository;
import com.fis.inventory.dto.QualityMonthlyMetaDto;
import com.fis.inventory.model.QualityMonthlyTemplate;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Danh mục dùng chung ({@code AP_DOMAIN}) mà màn "Import báo cáo chất lượng theo tháng" đọc (md "Nguồn Danh mục dùng
 * chung của màn"): Kết luận {@code CONC_OF_IND}, Quy cách thóc {@code PADDY_SPEC}, Đơn vị tính {@code UNIT} (cũng là ĐVT của hàng {@code GOODS.UOM}),
 * Cấp ngăn-lô {@code UNIT_LEVEL}. Chỉ bản ghi còn hiệu lực.
 *
 * <p>Mỗi request nạp MỘT lần ({@link #snapshot()}). Tên mã Kết luận 0/1 có DỰ PHÒNG ("Đạt chỉ tiêu" / "Không đạt chỉ
 * tiêu" — tên PDF) để màn dùng được khi Danh mục dùng chung chưa khai bản ghi; có bản ghi thì tên theo bản ghi.</p>
 */
@Component
@RequiredArgsConstructor
public class QualityMonthlyCatalog {

    public static final String CONC_OF_IND = "CONC_OF_IND";
    public static final String PADDY_SPEC = "PADDY_SPEC";
    public static final String UNIT = "UNIT";
    public static final String UNIT_LEVEL = "UNIT_LEVEL";
    /** Loại chỉ tiêu của dòng chỉ tiêu chất lượng (sheet BA: 0 Cảm quan · 1 Kỹ thuật · 2 Hóa lý) — sheet tham chiếu của file mẫu. */
    public static final String INDICATOR_TYPE = "INDICATOR";
    /** TYPE cũ (CAM_QUAN / KY_THUAT / HOA_LY…) — chỉ ĐỌC cho dòng chưa chuyển sang mã mới. */
    public static final String LEGACY_INDICATOR_TYPE = "INDICATOR_TYPE";

    private static final List<String> TYPES = List.of(CONC_OF_IND, PADDY_SPEC, UNIT, UNIT_LEVEL, INDICATOR_TYPE,
            LEGACY_INDICATOR_TYPE);
    private static final Map<String, String> CONCLUSION_FALLBACK = Map.of("0", "Đạt chỉ tiêu", "1", "Không đạt chỉ tiêu");

    private final ApDomainRepository apDomainRepository;

    /** Nạp các danh mục của màn (6 truy vấn nhỏ, chỉ bản ghi Hiệu lực). */
    public Snapshot snapshot() {
        Map<String, Map<String, String>> byType = new HashMap<>();
        for (String type : TYPES) {
            Map<String, String> names = new LinkedHashMap<>();
            for (ApDomain row : apDomainRepository.findByTypeActive(type)) {
                if (row.getCode() != null && row.getName() != null && !row.getName().isBlank()) {
                    names.put(row.getCode().trim(), row.getName().trim());
                }
            }
            byType.put(type, names);
        }
        return new Snapshot(byType);
    }

    /** Ảnh chụp danh mục trong một request. */
    public record Snapshot(Map<String, Map<String, String>> byType) {

        /** Tên bản ghi {@code (loại, mã)}; null khi chưa khai. */
        public String name(String type, String code) {
            Map<String, String> names = byType.get(type);
            return names == null || code == null ? null : names.get(code.trim());
        }

        /** Tên Loại chỉ tiêu: tra TYPE mới trước, không thấy thì tra TYPE cũ (dòng chưa chuyển mã). */
        public String indicatorName(String code) {
            String named = name(INDICATOR_TYPE, code);
            return named != null ? named : name(LEGACY_INDICATOR_TYPE, code);
        }

        /** Tra biến {@code LOẠI:MÃ} trong nhãn mẫu — xem {@link QualityMonthlyTemplate#resolve}. */
        public String lookup(String key) {
            int colon = key == null ? -1 : key.indexOf(':');
            return colon < 0 ? null : name(key.substring(0, colon), key.substring(colon + 1));
        }

        /** Tên mã Kết luận 0/1: theo bản ghi CONC_OF_IND, chưa khai thì tên dự phòng; mã lạ hiển thị chính mã. */
        public String conclusionName(String code) {
            if (code == null || code.isBlank()) {
                return "";
            }
            String named = name(CONC_OF_IND, code);
            if (named != null) {
                return named;
            }
            return CONCLUSION_FALLBACK.getOrDefault(code.trim(), code.trim());
        }

        /** Danh sách mã Kết luận cho ô chọn và sheet "DM kết luận" — luôn đủ 2 mã 0 / 1 của md. */
        public List<QualityMonthlyMetaDto.CodeOption> conclusions() {
            return QualityMonthlyTemplate.CONCLUSION_CODES.stream()
                    .map(code -> QualityMonthlyMetaDto.CodeOption.builder().code(code).name(conclusionName(code)).build())
                    .toList();
        }

        /** Tên đơn vị tính của hàng theo mã {@code GOODS.UOM}; chưa khai thì chính mã. */
        public String uomName(String uomCode) {
            String named = name(UNIT, uomCode);
            return named != null ? named : uomCode;
        }

        /** Mẫu đã thay biến Danh mục dùng chung trong nhãn. */
        public QualityMonthlyTemplate resolve(QualityMonthlyTemplate template) {
            return template.resolve(this::lookup);
        }
    }
}
