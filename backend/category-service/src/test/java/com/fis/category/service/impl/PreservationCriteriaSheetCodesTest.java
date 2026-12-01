package com.fis.category.service.impl;

import com.business.common.entity.ApDomain;
import com.business.common.repository.ApDomainRepository;
import com.business.common.service.support.LegacyCodeAlias;
import com.business.common.service.support.SheetLegacyCodes;
import com.fis.category.repository.GoodsCategoryRepository;
import com.fis.category.repository.GoodsRepository;
import com.fis.category.repository.PreservationCriteriaValueRepository;
import com.fis.category.model.mapper.PreservationCriteriaMapper;
import com.fis.core.helper.MessageHelper;
import jakarta.validation.ValidationException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

/** Chỉ tiêu bảo quản theo sheet BA: Kiểu dữ liệu / Loại chỉ tiêu / Loại kiểm tra — đọc cả mã cũ lẫn mới, ghi mã mới. */
@ExtendWith(MockitoExtension.class)
class PreservationCriteriaSheetCodesTest {

    private static final List<String> INDICATOR_TYPES = List.of("INDICATOR", "INDICATOR_TYPE");

    @Mock private MessageHelper messageHelper;
    @Mock private PreservationCriteriaMapper mapper;
    @Mock private PreservationCriteriaValueRepository valueRepository;
    @Mock private GoodsCategoryRepository goodsCategoryRepository;
    @Mock private GoodsRepository goodsRepository;
    @Mock private ApDomainRepository apDomainRepository;

    @InjectMocks
    private PreservationCriteriaServiceImpl service;

    private static ApDomain domain(String code, String name) {
        ApDomain d = new ApDomain();
        d.setCode(code);
        d.setName(name);
        return d;
    }

    private String resolve(List<String> types, LegacyCodeAlias alias, String input) {
        return ReflectionTestUtils.invokeMethod(service, "resolveDomainCode", types, alias, input, "invalid.key");
    }

    @Test
    void normalizeDataTypeWritesNewCodesAndReadsOld() {
        assertThat(PreservationCriteriaServiceImpl.normalizeDataType("NUMBER")).isEqualTo("SO");
        assertThat(PreservationCriteriaServiceImpl.normalizeDataType("Số")).isEqualTo("SO");
        assertThat(PreservationCriteriaServiceImpl.normalizeDataType("DROPDOWN")).isEqualTo("LIST-1");
        assertThat(PreservationCriteriaServiceImpl.normalizeDataType("LIST-N")).isEqualTo("LIST-N");
        assertThat(PreservationCriteriaServiceImpl.normalizeDataType(null)).isEqualTo("CHUOI");
        assertThat(PreservationCriteriaServiceImpl.formatDataType("BOOL")).isEqualTo("Có/Không");
        assertThat(PreservationCriteriaServiceImpl.formatDataType("YES/NO")).isEqualTo("Có/Không");
    }

    @Test
    void valuelistTypesCoverOldAndNewCodes() {
        for (String type : new String[] {"DROPDOWN", "LIST-1", "MULTISELECT", "LIST-N", "CHECKLIST", "CHECKBOX"}) {
            assertThat(PreservationCriteriaServiceImpl.isValuelistType(type)).as(type).isTrue();
        }
        for (String type : new String[] {"NUMBER", "SO", "TEXT", "CHUOI", "DATE", "BOOL", "YES/NO"}) {
            assertThat(PreservationCriteriaServiceImpl.isValuelistType(type)).as(type).isFalse();
        }
        assertThat(PreservationCriteriaServiceImpl.ALLOWED_DATA_TYPES).containsExactlyInAnyOrder(
                "SO", "CHUOI", "DATE", "YES/NO", "LIST-1", "LIST-N", "CHECKBOX");
    }

    @Test
    void indicatorLegacyInputResolvesToNewCodeWhenNewTypeActive() {
        when(apDomainRepository.findByTypeActive("INDICATOR"))
                .thenReturn(List.of(domain("0", "Cảm quan"), domain("1", "Kỹ thuật"), domain("2", "Hóa lý")));
        lenient().when(apDomainRepository.findByTypeActive("INDICATOR_TYPE"))
                .thenReturn(List.of(domain("CAM_QUAN", "Cảm quan"), domain("KY_THUAT", "Kỹ thuật")));

        assertThat(resolve(INDICATOR_TYPES, SheetLegacyCodes.Indicator.ALIAS, "CAM_QUAN")).isEqualTo("0");
        assertThat(resolve(INDICATOR_TYPES, SheetLegacyCodes.Indicator.ALIAS, "kỹ thuật")).isEqualTo("1");
        assertThat(resolve(INDICATOR_TYPES, SheetLegacyCodes.Indicator.ALIAS, "2")).isEqualTo("2");
        assertThat(resolve(INDICATOR_TYPES, SheetLegacyCodes.Indicator.ALIAS, "  ")).isNull();
    }

    @Test
    void indicatorWithoutNewCodeIsKeptWhenLegacyRowStillExists() {
        when(apDomainRepository.findByTypeActive(anyString())).thenReturn(List.of(domain("0", "Cảm quan")));
        when(apDomainRepository.existsByTypeAndCode("INDICATOR_TYPE", "VI_SINH")).thenReturn(true);

        // VI_SINH chưa có mã trong sheet (giữ nguyên mã cũ) — dòng INDICATOR_TYPE bị tắt sau bước 4 vẫn không chặn sửa.
        assertThat(resolve(INDICATOR_TYPES, SheetLegacyCodes.Indicator.ALIAS, "vi_sinh")).isEqualTo("VI_SINH");
    }

    @Test
    void indicatorUnknownIsRejected() {
        when(apDomainRepository.findByTypeActive(anyString())).thenReturn(List.of(domain("0", "Cảm quan")));
        when(messageHelper.getMessage("invalid.key", "ZZZ")).thenReturn("E-IND");

        assertThatThrownBy(() -> resolve(INDICATOR_TYPES, SheetLegacyCodes.Indicator.ALIAS, "ZZZ"))
                .isInstanceOf(ValidationException.class).hasMessage("E-IND");
    }

    @Test
    void storageCheckResolvesFollowDomainThatIsActive() {
        // Trước bước 4: danh mục còn mã chữ ⇒ nhập mã mới 1 vẫn quy về dòng cùng nghĩa đang hiệu lực (TUAN).
        when(apDomainRepository.findByTypeActive("STORAGE_CHECK"))
                .thenReturn(List.of(domain("NGAY", "Hàng ngày"), domain("TUAN", "Hàng tuần")));
        assertThat(resolve(List.of("STORAGE_CHECK"), SheetLegacyCodes.StorageCheck.ALIAS, "1")).isEqualTo("TUAN");

        // Sau bước 4: danh mục đã là mã số ⇒ nhập mã cũ ra mã mới.
        when(apDomainRepository.findByTypeActive("STORAGE_CHECK"))
                .thenReturn(List.of(domain("0", "Hàng ngày"), domain("1", "Hàng tuần")));
        assertThat(resolve(List.of("STORAGE_CHECK"), SheetLegacyCodes.StorageCheck.ALIAS, "TUAN")).isEqualTo("1");
    }

    @Test
    void importStatusKeepsChuaHieuLucInsteadOfTurningItIntoHieuLuc() {
        assertThat((Integer) ReflectionTestUtils.invokeMethod(PreservationCriteriaServiceImpl.class,
                "parseImportStatus", "Chưa hiệu lực")).isEqualTo(3);
        assertThat((Integer) ReflectionTestUtils.invokeMethod(PreservationCriteriaServiceImpl.class,
                "parseImportStatus", "3")).isEqualTo(3);
        assertThat((Integer) ReflectionTestUtils.invokeMethod(PreservationCriteriaServiceImpl.class,
                "parseImportStatus", "Hết hiệu lực")).isZero();
        assertThat((Integer) ReflectionTestUtils.invokeMethod(PreservationCriteriaServiceImpl.class,
                "parseImportStatus", "Hiệu lực")).isEqualTo(1);
    }
}
