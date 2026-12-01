package com.fis.configengine.service.impl;

import com.fis.configengine.constants.OpeningBalanceConstants;
import com.fis.configengine.dto.DocFieldOptionDto;
import com.fis.configengine.entity.DocTypeField;
import com.fis.configengine.repository.DocTypeFieldRepository;
import com.fis.configengine.repository.DocTypeRepository;
import com.fis.configengine.repository.OpeningBalanceRepository;
import com.fis.configengine.service.DocFieldOptionService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Tích lượng kho còn lại (m²) của MỘT vị trí — tính bằng ĐÚNG câu nguồn của ô đã cấu hình cho chứng từ nhập (BA vòng 10 Q2:
 * Số dư khởi tạo chặn "như PNK"), không viết lại công thức: vị trí đã chọn, cộng mọi ngăn/lô con, phần đang dùng giảm
 * theo tỷ lệ xuất (V9 Q13). Ô nguồn khai ở tham số {@code OPENING_BALANCE_PARAM / AREA_REMAINING_SOURCE} dạng
 * {@code <mã chứng từ>.<khoá trường>} (DEV: {@code PNK.WH_REMAINING_CAPACITY}); mọi ô cha ({@code DEPENDS_ON}) của ô đó
 * nhận id vị trí. Chưa khai tham số / ô không có ⇒ không chặn (log cảnh báo), như vị trí chưa khai m².
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class OpeningBalanceAreaSource {

    private final OpeningBalanceRepository repository;
    private final DocTypeRepository docTypeRepository;
    private final DocTypeFieldRepository docTypeFieldRepository;
    private final DocFieldOptionService optionService;

    /** Nguồn đã phân giải: mã chứng từ, khoá trường, các khoá tham số nhận id vị trí. */
    record Source(String docTypeCode, String fieldKey, List<String> params) {
    }

    /** Nguồn theo tham số hiện hành; rỗng = chưa cấu hình (không chặn). */
    public Optional<Source> source() {
        Optional<String> ref = repository.param(OpeningBalanceConstants.CODE_AREA_REMAINING_SOURCE)
                .map(OpeningBalanceRepository.Param::value).filter(v -> v != null && v.contains("."));
        if (ref.isEmpty()) {
            log.warn("Chưa khai {}/{} — số dư khởi tạo không kiểm tích lượng m²", OpeningBalanceConstants.PARAM_TYPE,
                    OpeningBalanceConstants.CODE_AREA_REMAINING_SOURCE);
            return Optional.empty();
        }
        String docTypeCode = ref.get().substring(0, ref.get().indexOf('.')).trim();
        String fieldKey = ref.get().substring(ref.get().indexOf('.') + 1).trim();
        Optional<DocTypeField> field = docTypeRepository.findByCodeIgnoreCase(docTypeCode)
                .flatMap(t -> docTypeFieldRepository.findByDocTypeId(t.getDocTypeId()).stream()
                        .filter(f -> f.getGridKey() == null && fieldKey.equalsIgnoreCase(f.getFieldKey()))
                        .findFirst());
        if (field.isEmpty() || field.get().getDependsOn() == null || field.get().getDependsOn().isBlank()) {
            log.warn("Nguồn tích lượng m² {} không có hoặc không khai DEPENDS_ON — không kiểm", ref.get());
            return Optional.empty();
        }
        List<String> params = Arrays.stream(field.get().getDependsOn().split(","))
                .map(s -> s.trim().replace("?", "")).filter(s -> !s.isEmpty()).toList();
        return Optional.of(new Source(docTypeCode, field.get().getFieldKey(), params));
    }

    /** Còn lại (m²) tại {@code warehouseId} theo nguồn; rỗng = vị trí chưa khai m² (nguồn không trả số). */
    public Optional<BigDecimal> remaining(Source source, Long warehouseId) {
        Map<String, String> params = new LinkedHashMap<>();
        source.params().forEach(p -> params.put(p, String.valueOf(warehouseId)));
        List<DocFieldOptionDto> options = optionService.getOptions(source.docTypeCode(), source.fieldKey(), null, params);
        return options.stream().map(DocFieldOptionDto::getValue)
                .filter(v -> v != null && !v.isBlank())
                .findFirst()
                .flatMap(OpeningBalanceAreaSource::number);
    }

    private static Optional<BigDecimal> number(String value) {
        try {
            return Optional.of(new BigDecimal(value.trim()));
        } catch (NumberFormatException e) {
            log.warn("Nguồn tích lượng m² trả giá trị không phải số: {}", value);
            return Optional.empty();
        }
    }
}
