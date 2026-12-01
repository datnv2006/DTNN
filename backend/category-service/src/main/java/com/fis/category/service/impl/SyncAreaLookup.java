package com.fis.category.service.impl;

import com.business.common.entity.SyncArea;
import com.business.common.repository.SyncAreaRepository;
import com.business.common.util.VietnameseText;
import com.fis.category.dto.SyncAreaOptionDto;
import com.fis.core.helper.MessageHelper;
import jakarta.validation.ValidationException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.text.Normalizer;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * Tra danh mục địa bàn hành chính {@code SYNC_AREA} (đồng bộ Danh mục dùng chung, mã chính thức: tỉnh 2 chữ số,
 * xã 5 chữ số — hanx chốt 12/10 và 30/10). Dùng chung cho Tổ chức ĐGSPH và Danh mục kho, thay AP_DOMAIN
 * {@code VN_PROVINCE}/{@code VN_WARD}.
 */
@Component
@RequiredArgsConstructor
public class SyncAreaLookup {

    static final String LEVEL_PROVINCE = "TINH";
    static final String LEVEL_WARD = "XA";
    private static final Integer ACTIVE = 1;
    private static final Pattern PROVINCE_PREFIX = Pattern.compile("^(TP\\.?|THANH PHO|TINH)\\s+");
    private static final Pattern DIGITS = Pattern.compile("\\d+");

    private final SyncAreaRepository syncAreaRepository;
    private final MessageHelper messageHelper;

    /** Danh sách chọn một cấp ({@code TINH} hoặc {@code XA}) đang hiệu lực, theo thứ tự danh mục nguồn. */
    public List<SyncAreaOptionDto> listAreas(String level) {
        String lv = level == null ? "" : level.trim().toUpperCase(Locale.ROOT);
        if (!LEVEL_PROVINCE.equals(lv) && !LEVEL_WARD.equals(lv)) {
            throw new ValidationException(messageHelper.getMessage("syncArea.validation.level.invalid", level));
        }
        return activeAreas(lv).stream()
                .map(a -> SyncAreaOptionDto.builder().id(a.getAreaId()).code(a.getCode()).name(a.getName())
                        .parentId(a.getParentId()).build())
                .toList();
    }

    /** Tỉnh/Thành phố đang hiệu lực. */
    public List<SyncArea> activeProvinces() {
        return activeAreas(LEVEL_PROVINCE);
    }

    /** Phường/Xã đang hiệu lực thuộc một tỉnh. */
    public List<SyncArea> activeWards(Long provinceId) {
        return syncAreaRepository.findByParentId(provinceId).stream()
                .filter(a -> LEVEL_WARD.equalsIgnoreCase(a.getAreaLevel()) && (a.getStatus() == null || ACTIVE.equals(a.getStatus())))
                .toList();
    }

    private List<SyncArea> activeAreas(String level) {
        return syncAreaRepository.findByAreaLevelAndStatusOrderBySortOrderAscCodeAsc(level, ACTIVE);
    }

    /**
     * Chọn địa bàn trong {@code areas}: theo ID nếu có; không thì tên/mã khớp đúng, mã số bỏ số 0 đầu
     * ({@code 1} ≡ {@code 01} — Excel hay mất số 0), rồi tên bỏ dấu/tiền tố "TP." (chỉ nhận khi duy nhất).
     */
    public static SyncArea pick(List<SyncArea> areas, Long id, String text) {
        if (id != null) {
            return areas.stream().filter(a -> id.equals(a.getAreaId())).findFirst().orElse(null);
        }
        String exact = nfc(text);
        if (exact.isEmpty()) {
            return null;
        }
        SyncArea hit = areas.stream()
                .filter(a -> exact.equals(nfc(a.getName())) || exact.equalsIgnoreCase(nfc(a.getCode())))
                .findFirst().orElse(null);
        if (hit == null && DIGITS.matcher(exact).matches()) {
            String number = stripZeros(exact);
            hit = areas.stream().filter(a -> DIGITS.matcher(nfc(a.getCode())).matches()
                    && number.equals(stripZeros(nfc(a.getCode())))).findFirst().orElse(null);
        }
        if (hit != null) {
            return hit;
        }
        String loose = loose(text);
        List<SyncArea> similar = areas.stream().filter(a -> loose.equals(loose(a.getName()))).toList();
        return similar.size() == 1 ? similar.get(0) : null;
    }

    private static String stripZeros(String digits) {
        String s = digits.replaceFirst("^0+", "");
        return s.isEmpty() ? "0" : s;
    }

    private static String nfc(String s) {
        return s == null ? "" : Normalizer.normalize(s.trim(), Normalizer.Form.NFC);
    }

    /** Bỏ dấu, viết hoa, gộp khoảng trắng, bỏ tiền tố "TP."/"Thành phố"/"Tỉnh": "TP Hồ Chí Minh" ≡ "TP. Hồ Chí Minh". */
    private static String loose(String s) {
        String t = Objects.requireNonNullElse(VietnameseText.chuanHoa(nfc(s)), "").replaceAll("\\s+", " ").trim();
        return PROVINCE_PREFIX.matcher(t).replaceFirst("");
    }
}
