package com.fis.configengine.service.validation;

import com.fis.configengine.dto.DocTypeConfigDto;
import com.fis.configengine.entity.DocFieldKey;
import com.fis.configengine.repository.DocFieldKeyRepository;
import com.fis.core.helper.MessageHelper;
import jakarta.validation.ValidationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** T-107 D-1 (vượt sức chứa cột ⇒ 400 nêu ô, không ORA-12899) và D-7 ("abc" ở ô số ⇒ 400 nghiệp vụ). */
class DocValueShapeGuardTest {

    private DocFieldKeyRepository keys;
    private DocValueShapeGuard guard;
    private DocTypeConfigDto config;

    @BeforeEach
    void setUp() {
        keys = mock(DocFieldKeyRepository.class);
        MessageHelper messages = mock(MessageHelper.class);
        // Câu báo = khoá + tham số, đủ để kiểm đúng loại lỗi và đúng ô
        when(messages.getMessage(anyString(), any(Object[].class)))
                .thenAnswer(inv -> inv.getArgument(0) + " " + Arrays.toString(Arrays.copyOfRange(
                        inv.getArguments(), 1, inv.getArguments().length)));
        guard = new DocValueShapeGuard(keys, messages);
        config = new DocTypeConfigDto();
        config.setDataTypeByFieldKey(Map.of("DOC_QTY", "NUMBER", "BASIS_CONTENT", "STRING", "CONTRACT_NO", "STRING"));
        config.setLabelByFieldKey(Map.of("DOC_QTY", "Số lượng", "BASIS_CONTENT", "Căn cứ", "CONTRACT_NO", "Số hợp đồng",
                "NOTE", "Ghi chú"));
        config.setGridNameByKey(Map.of("GOODS", "Chi tiết hàng hóa"));
        when(keys.findByFieldKeyIn(anyCollection())).thenReturn(List.of(
                key("BASIS_CONTENT", "ATTR"), key("CONTRACT_NO", "HEADER"), key("NOTE", "CONTENT")));
    }

    private static DocFieldKey key(String fieldKey, String storage) {
        DocFieldKey k = new DocFieldKey();
        k.setFieldKey(fieldKey);
        k.setStorage(storage);
        return k;
    }

    @Test
    @DisplayName("D-1: Căn cứ (DOC_ATTR NVARCHAR2 2000) — 2000 ký tự qua, 2001 ký tự báo nêu ô + độ dài tối đa")
    void attrLengthFromColumn() {
        assertThatCode(() -> guard.check(config, Map.of("BASIS_CONTENT", "x".repeat(2000)), null, null, null))
                .doesNotThrowAnyException();
        Map<String, String> tooLong = Map.of("BASIS_CONTENT", "x".repeat(2001));
        assertThatThrownBy(() -> guard.check(config, tooLong, null, null, null))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("value.tooLong").hasMessageContaining("Căn cứ").hasMessageContaining("2000");
    }

    @Test
    @DisplayName("D-1: khoá STORAGE=HEADER đo theo byte của cột DOC_HEADER (VARCHAR2 50 BYTE) — chữ có dấu 2–3 byte")
    void headerColumnInBytes() {
        assertThatCode(() -> guard.check(config, Map.of("CONTRACT_NO", "H".repeat(50)), null, null, null))
                .doesNotThrowAnyException();
        // 25 chữ "Đ" = 50 byte: vừa; 26 = 52 byte: vượt dù chỉ 26 ký tự
        assertThatCode(() -> guard.check(config, Map.of("CONTRACT_NO", "Đ".repeat(25)), null, null, null))
                .doesNotThrowAnyException();
        Map<String, String> tooManyBytes = Map.of("CONTRACT_NO", "Đ".repeat(26));
        assertThatThrownBy(() -> guard.check(config, tooManyBytes, null, null, null))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("value.tooLongBytes").hasMessageContaining("Số hợp đồng").hasMessageContaining("52");
    }

    @Test
    @DisplayName("D-1: khoá STORAGE=CONTENT (CLOB) không giới hạn")
    void contentUnlimited() {
        assertThatCode(() -> guard.check(config, Map.of("NOTE", "x".repeat(10000)), null, null, null))
                .doesNotThrowAnyException();
    }

    @Test
    @DisplayName("D-1: ô lưới quá 2000 ký tự báo nêu cột + bảng + dòng")
    void gridLength() {
        Map<String, List<Map<String, String>>> grids = Map.of("GOODS",
                List.of(Map.of("GOODS_NAME", "a"), Map.of("GOODS_NAME", "y".repeat(2001))));
        assertThatThrownBy(() -> guard.check(config, Map.of(), grids, null, null))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("value.tooLong").hasMessageContaining("bảng Chi tiết hàng hóa, dòng 2");
    }

    @Test
    @DisplayName("D-7: 'abc' ở cột số của lưới ⇒ 400 nêu cột/bảng/dòng, không lộ thông điệp Java")
    void gridNumber() {
        Map<String, List<Map<String, String>>> grids = Map.of("GOODS", List.of(Map.of("DOC_QTY", "abc")));
        assertThatThrownBy(() -> guard.check(config, Map.of(), grids, null, null))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("value.notNumber").hasMessageContaining("Số lượng (bảng Chi tiết hàng hóa, dòng 1)")
                .hasMessageNotContaining("Character");
    }

    @Test
    @DisplayName("D-7: số hợp lệ (thập phân, âm, có khoảng trắng / dấu phẩy nghìn) qua; ô trống bỏ qua")
    void validNumbers() {
        Map<String, List<Map<String, String>>> grids = Map.of("GOODS", List.of(
                Map.of("DOC_QTY", "12.5"), Map.of("DOC_QTY", "-1"), Map.of("DOC_QTY", " 1,000 "), Map.of("DOC_QTY", "")));
        assertThatCode(() -> guard.check(config, Map.of("DOC_QTY", "0.001"), grids, null, null)).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("Sửa: giá trị KHÔNG đổi so với bản đã lưu thì không kiểm (dữ liệu cũ không chặn sửa ô khác)")
    void unchangedStoredValuesSkipped() {
        Map<String, String> stored = Map.of("DOC_QTY", "100 tấn");
        Map<String, List<Map<String, String>>> storedGrids = Map.of("GOODS", List.of(Map.of("DOC_QTY", "x")));
        assertThatCode(() -> guard.check(config, Map.of("DOC_QTY", "100 tấn"),
                Map.of("GOODS", List.of(Map.of("DOC_QTY", "x"))), stored, storedGrids)).doesNotThrowAnyException();
        Map<String, String> notNumber = Map.of("DOC_QTY", "abc");
        assertThatThrownBy(() -> guard.check(config, notNumber, null, stored, storedGrids))
                .isInstanceOf(ValidationException.class);
    }
}
