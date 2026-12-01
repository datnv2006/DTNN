package com.business.common.util;

import java.text.Normalizer;
import java.util.Locale;

/**
 * Bỏ dấu tiếng Việt cho các phép so khớp "tìm gần đúng".
 *
 * <p><b>Vì sao gộp bảng ánh xạ vào một chỗ:</b> chuỗi tìm kiếm được bỏ dấu ở <b>Java</b>, còn giá
 * trị trong cột được bỏ dấu ở <b>Oracle</b> bằng {@code TRANSLATE(cột, ACCENTED, PLAIN)}. Hai vế
 * phải dùng <b>đúng cùng một bảng</b>, nếu không sẽ có ký tự khớp ở vế này mà không khớp ở vế kia —
 * kết quả là lọc thiếu dòng, API vẫn trả 200, nhìn y hệt như dữ liệu không tồn tại. Vì vậy
 * {@link #ACCENTED} / {@link #PLAIN} vừa là bảng tra của {@link #boDau(String)} vừa là tham số
 * truyền thẳng vào {@code TRANSLATE}.</p>
 *
 * <p><b>Không dùng {@link Normalizer} để bỏ dấu</b> (NFD rồi xoá dấu phụ) như phía prototype JS,
 * vì cách đó không thể tái hiện được bằng SQL thuần. NFD chỉ được dùng để <b>gộp</b> chuỗi đầu vào
 * về dạng dựng sẵn (NFC) — bàn phím iOS/macOS gửi lên dạng tách rời, khi đó {@code 'à'} là 2 ký tự
 * và tra bảng sẽ trượt.</p>
 *
 * <p><b>Chữ {@code đ} phải khai riêng.</b> U+0111 là một <i>chữ cái</i> độc lập, không phải
 * {@code d} cộng dấu, nên không có phân rã Unicode. Prototype JS cũng phải
 * {@code .replace(/đ/g,'d')} riêng sau {@code normalize('NFD')} vì lý do này.</p>
 *
 * @since 23/09/2026
 */
public final class VietnameseText {

    /**
     * Ánh xạ theo nhóm: {@code { chữ cái cơ sở, các biến thể có dấu }}.
     *
     * <p>Chỉ khai chữ thường — chữ hoa được sinh ra ở khối {@code static} bên dưới, tránh gõ tay
     * 134 ký tự rồi đếm lệch.</p>
     */
    private static final String[][] NHOM_KY_TU = {
            { "a", "àáảãạăằắẳẵặâầấẩẫậ" },
            { "e", "èéẻẽẹêềếểễệ" },
            { "i", "ìíỉĩị" },
            { "o", "òóỏõọôồốổỗộơờớởỡợ" },
            { "u", "ùúủũụưừứửữự" },
            { "y", "ỳýỷỹỵ" },
            { "d", "đ" },
    };

    /** Các ký tự có dấu — đối số thứ 2 của {@code TRANSLATE}. Cùng độ dài với {@link #PLAIN}. */
    public static final String ACCENTED;

    /** Ký tự thay thế tương ứng theo vị trí — đối số thứ 3 của {@code TRANSLATE}. */
    public static final String PLAIN;

    static {
        StringBuilder coDau = new StringBuilder();
        StringBuilder khongDau = new StringBuilder();
        for (String[] nhom : NHOM_KY_TU) {
            String coSo = nhom[0];
            String bienThe = nhom[1];
            String bienTheHoa = bienThe.toUpperCase(Locale.ROOT);
            // Chữ hoa của tiếng Việt luôn ánh xạ 1:1; canh lại phòng JDK đổi quy tắc case-mapping.
            if (bienTheHoa.length() != bienThe.length()) {
                throw new IllegalStateException(
                        "Chữ hoa của nhóm '" + coSo + "' không ánh xạ 1:1, TRANSLATE sẽ lệch vị trí");
            }
            coDau.append(bienThe).append(bienTheHoa);
            khongDau.append(coSo.repeat(bienThe.length()))
                    .append(coSo.toUpperCase(Locale.ROOT).repeat(bienTheHoa.length()));
        }
        ACCENTED = coDau.toString();
        PLAIN = khongDau.toString();
        // Oracle TRANSLATE: 'to' ngắn hơn 'from' thì ký tự thừa bị XOÁ khỏi kết quả, không báo lỗi.
        if (ACCENTED.length() != PLAIN.length()) {
            throw new IllegalStateException("ACCENTED (" + ACCENTED.length() + ") và PLAIN ("
                    + PLAIN.length() + ") phải cùng độ dài");
        }
    }

    private VietnameseText() {
        // Lớp tiện ích, không khởi tạo.
    }

    /**
     * Bỏ dấu tiếng Việt, <b>giữ nguyên hoa/thường</b> và mọi ký tự khác.
     *
     * <p>Tương đương {@code TRANSLATE(x, ACCENTED, PLAIN)} của Oracle trên cùng chuỗi đầu vào.</p>
     *
     * @param input chuỗi cần bỏ dấu; {@code null} trả về {@code null}
     * @return chuỗi đã bỏ dấu
     */
    public static String boDau(String input) {
        if (input == null) {
            return null;
        }
        // Gộp về dạng dựng sẵn: đầu vào tách rời (NFD) thì tra bảng theo ký tự sẽ không khớp.
        String nfc = Normalizer.normalize(input, Normalizer.Form.NFC);
        StringBuilder ketQua = new StringBuilder(nfc.length());
        for (int i = 0; i < nfc.length(); i++) {
            char c = nfc.charAt(i);
            int viTri = ACCENTED.indexOf(c);
            ketQua.append(viTri < 0 ? c : PLAIN.charAt(viTri));
        }
        return ketQua.toString();
    }

    /**
     * Bỏ dấu rồi chuyển hoa — dạng chuẩn hoá dùng cho cả hai vế của phép {@code LIKE}.
     *
     * @param input chuỗi cần chuẩn hoá; {@code null} trả về {@code null}
     * @return chuỗi đã bỏ dấu và viết hoa
     */
    public static String chuanHoa(String input) {
        String daBoDau = boDau(input);
        return daBoDau == null ? null : daBoDau.toUpperCase(Locale.ROOT);
    }
}
