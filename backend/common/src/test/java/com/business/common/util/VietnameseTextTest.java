package com.business.common.util;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.text.Normalizer;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Canh bảng ánh xạ bỏ dấu của {@link VietnameseText}.
 *
 * <p>Bảng này được dùng ở <b>hai nơi</b>: {@link VietnameseText#boDau(String)} chạy trong JVM cho
 * vế từ khoá, và {@code TRANSLATE(cột, ACCENTED, PLAIN)} chạy trong Oracle cho vế cột. Sai ở bảng
 * là sai ở cả hai — nhưng theo kiểu <b>lọc thiếu dòng</b>, không phải ném lỗi.</p>
 *
 * @since 23/09/2026
 */
class VietnameseTextTest {

    /** 67 ký tự thường + 67 hoa. Con số này đổi nghĩa là ai đó thêm/bớt ký tự trong bảng. */
    private static final int SO_KY_TU_CO_DAU = 134;

    @Test
    @DisplayName("ACCENTED và PLAIN phải cùng độ dài — lệch thì Oracle TRANSLATE XOÁ ký tự thừa")
    void bangAnhXa_cungDoDai() {
        assertThat(VietnameseText.ACCENTED)
                .hasSameSizeAs(VietnameseText.PLAIN)
                .hasSize(SO_KY_TU_CO_DAU);
    }

    @Test
    @DisplayName("ACCENTED không được lặp ký tự — TRANSLATE lấy lần xuất hiện ĐẦU, phần sau vô hiệu")
    void bangAnhXa_khongLapKyTu() {
        assertThat(VietnameseText.ACCENTED.chars().distinct().count())
                .as("mỗi ký tự có dấu chỉ được khai đúng 1 lần")
                .isEqualTo(SO_KY_TU_CO_DAU);
    }

    @Test
    @DisplayName("PLAIN chỉ chứa chữ cái ASCII — lọt ký tự có dấu là bỏ dấu không triệt để")
    void bangAnhXa_thayTheToanAscii() {
        assertThat(VietnameseText.PLAIN).matches("[a-zA-Z]+");
    }

    @ParameterizedTest
    @CsvSource({
            "Lương thực,          Luong thuc",
            "Đường kính trắng,    Duong kinh trang",
            "GẠO TẺ,              GAO TE",
            "Vật tư - Thiết bị,   Vat tu - Thiet bi",
            "Kiểm tra chất lượng, Kiem tra chat luong",
            "Số lượng ĐỢT 1,      So luong DOT 1",
    })
    @DisplayName("boDau giữ nguyên hoa/thường, dấu câu, chữ số")
    void boDau_giuNguyenPhanConLai(String input, String mongDoi) {
        assertThat(VietnameseText.boDau(input)).isEqualTo(mongDoi);
    }

    @Test
    @DisplayName("chữ đ/Đ phải thành d/D — U+0111 KHÔNG có phân rã Unicode nên dễ bị bỏ sót")
    void boDau_chuD() {
        assertThat(VietnameseText.boDau("đĐ")).isEqualTo("dD");
    }

    @Test
    @DisplayName("đầu vào dạng tách rời (NFD) vẫn bỏ dấu được — bàn phím iOS/macOS gửi dạng này")
    void boDau_dauVaoNfd() {
        String nfd = Normalizer.normalize("Lương thực", Normalizer.Form.NFD);
        assertThat(nfd).as("chuỗi mẫu phải thật sự ở dạng tách rời").isNotEqualTo("Lương thực");
        assertThat(VietnameseText.boDau(nfd)).isEqualTo("Luong thuc");
    }

    @Test
    @DisplayName("boDau là luỹ đẳng — chạy 2 lần cho cùng kết quả")
    void boDau_luyDang() {
        String mot = VietnameseText.boDau("Bảo quản hàng dự trữ");
        assertThat(VietnameseText.boDau(mot)).isEqualTo(mot);
    }

    @Test
    @DisplayName("null vào thì null ra, không ném NPE")
    void boDau_null() {
        assertThat(VietnameseText.boDau(null)).isNull();
        assertThat(VietnameseText.chuanHoa(null)).isNull();
    }

    @Test
    @DisplayName("chuanHoa = boDau + viết hoa")
    void chuanHoa_boDauRoiVietHoa() {
        assertThat(VietnameseText.chuanHoa("Lương Thực")).isEqualTo("LUONG THUC");
        assertThat(VietnameseText.chuanHoa("luong thuc")).isEqualTo("LUONG THUC");
    }

    @Test
    @DisplayName("mọi ký tự trong ACCENTED đều được boDau xử lý đúng như PLAIN khai")
    void boDau_khopVoiBangAnhXa() {
        for (int i = 0; i < VietnameseText.ACCENTED.length(); i++) {
            String coDau = String.valueOf(VietnameseText.ACCENTED.charAt(i));
            String mongDoi = String.valueOf(VietnameseText.PLAIN.charAt(i));
            assertThat(VietnameseText.boDau(coDau))
                    .as("ký tự thứ %d (%s)", i, coDau)
                    .isEqualTo(mongDoi);
        }
    }
}
