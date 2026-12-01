package com.fis.configengine.service.quality;

import com.business.common.service.support.ApDomainCatalog;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.text.Normalizer;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Loại hàng của biên bản chất lượng và nhóm hàng của màn Kiểm tra chất lượng — đọc từ AP_DOMAIN (đệm 60s), không còn
 * mã cứng trong code:
 * <ul>
 *   <li>{@code BBBGHS_GOODS_KIND}: CODE = mã loại hàng, NAME = nhãn in (vd GAO → Gạo, THOC → Thóc, MUOI → Muối);</li>
 *   <li>{@code BBBGHS_FOOD_KIND}: CODE = mã loại hàng lương thực / muối — mã đã lưu thì giữ nguyên, và chỉ các loại này được
 *       suy từ Tên hàng (nhãn lấy ở {@code BBBGHS_GOODS_KIND}); loại khác (vật tư) giữ mã đã lưu;</li>
 *   <li>{@code BBBGHS_CERT_LABEL}: CODE = mã loại hàng, VALUE = dòng chữ "Chứng thư…" in trên biên bản bàn giao hồ sơ
 *       (loại không khai thì dùng {@link #DEFAULT_CERT_LABEL});</li>
 *   <li>{@code GOODS_GROUP_NAME_WORDS}: CODE = mã nhóm hàng (LT, MUOI), NAME = tên hàng in khi chưa suy được, VALUE = các từ
 *       mở đầu Tên hàng của nhóm (cách nhau dấu phẩy) — lọc chứng từ không có hợp đồng.</li>
 * </ul>
 */
@Component
@RequiredArgsConstructor
public class QualityGoodsKinds {

    static final String KIND_TYPE = "BBBGHS_GOODS_KIND";
    static final String FOOD_KIND_TYPE = "BBBGHS_FOOD_KIND";
    static final String CERT_LABEL_TYPE = "BBBGHS_CERT_LABEL";
    static final String GROUP_TYPE = "GOODS_GROUP_NAME_WORDS";
    /** Dòng chữ mặc định — chỉ là câu chữ in, không phải mã: loại hàng chưa khai ở {@code BBBGHS_CERT_LABEL}. */
    static final String DEFAULT_CERT_LABEL = "Chứng thư giám định, Giấy xác nhận an toàn thực phẩm";
    /** Chữ in khi không biết loại hàng: "Số mẫu hàng…". */
    static final String DEFAULT_SAMPLE_NAME = "hàng";
    /** Tên hàng in ở Phiếu kiểm nghiệm khi không suy được từ loại hàng lẫn nhóm hàng. */
    static final String DEFAULT_GOODS_LABEL = "Gạo (Thóc)";

    private final ApDomainCatalog catalog;

    /**
     * Mã loại hàng của biên bản: đã lưu mã lương thực / muối thì giữ, không thì suy từ Tên hàng (bỏ dấu, chữ thường, mở đầu bằng
     * nhãn loại hàng). Không suy đoán khi tên không khớp rõ ràng — trả lại giá trị đã lưu.
     */
    public String handoverGoodsKind(Map<String, ?> attrs) {
        String stored = text(attrs.get("GOODS_CATEGORY"));
        List<ApDomainCatalog.Entry> foods = catalog.entries(FOOD_KIND_TYPE);
        if (foods.stream().anyMatch(k -> k.code().equals(stored))) {
            return stored;
        }
        String name = fold(text(attrs.get("GOODS_NAME")));
        for (ApDomainCatalog.Entry food : foods) {
            String label = fold(label(food.code()));
            if (!label.isEmpty() && Pattern.compile("^" + Pattern.quote(label) + "(?:\\b|_).*").matcher(name).matches()) {
                return food.code();
            }
        }
        return stored;
    }

    /** Nhãn của loại hàng ({@code NAME}); chưa khai ⇒ rỗng. */
    public String label(String kind) {
        return find(KIND_TYPE, kind).map(ApDomainCatalog.Entry::name).filter(n -> !n.isBlank()).orElse("");
    }

    /** Tên mẫu in chữ thường ("gạo", "muối"); loại lạ ⇒ {@link #DEFAULT_SAMPLE_NAME}. */
    public String sampleName(String kind) {
        String label = label(kind);
        return label.isEmpty() ? DEFAULT_SAMPLE_NAME : label.toLowerCase(Locale.ROOT);
    }

    /** Dòng chữ "Chứng thư…" của loại hàng. */
    public String certLabel(String kind) {
        return find(CERT_LABEL_TYPE, kind).map(ApDomainCatalog.Entry::value).filter(v -> !v.isBlank())
                .orElse(DEFAULT_CERT_LABEL);
    }

    /** Tên hàng in theo nhóm hàng ({@code GOODS_GROUP}); nhóm trống / lạ ⇒ {@link #DEFAULT_GOODS_LABEL}. */
    public String groupLabel(String group) {
        return find(GROUP_TYPE, group).map(ApDomainCatalog.Entry::name).filter(n -> !n.isBlank())
                .orElse(DEFAULT_GOODS_LABEL);
    }

    /** Từ mở đầu Tên hàng của nhóm (chữ thường, NFC); nhóm chưa khai ⇒ rỗng. */
    public List<String> goodsNameWords(String group) {
        return find(GROUP_TYPE, group).map(ApDomainCatalog.Entry::values).orElse(List.of()).stream()
                .map(w -> Normalizer.normalize(w.toLowerCase(Locale.ROOT), Normalizer.Form.NFC)).toList();
    }

    private Optional<ApDomainCatalog.Entry> find(String type, String code) {
        return code == null || code.isBlank() ? Optional.empty()
                : catalog.entries(type).stream().filter(e -> e.code().equalsIgnoreCase(code.trim())).findFirst();
    }

    private static String fold(String value) {
        return value == null ? "" : Normalizer.normalize(value.trim(), Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "").toLowerCase(Locale.ROOT);
    }

    private static String text(Object value) {
        return value == null ? "" : value.toString().trim();
    }
}
