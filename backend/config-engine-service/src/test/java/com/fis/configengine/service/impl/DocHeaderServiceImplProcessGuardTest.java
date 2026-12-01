package com.fis.configengine.service.impl;

import com.fis.configengine.dto.DocHeaderDto;
import com.fis.configengine.entity.MenuItemProcess;
import com.fis.configengine.repository.MenuItemProcessRepository;
import com.fis.core.helper.MessageHelper;
import jakarta.validation.ValidationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * T-107 D-3: tạo chứng từ với processKey / hình thức / loại hàng không thuộc luồng — chặn theo cấu hình MENU_ITEM_PROCESS,
 * không viết cứng mã.
 */
class DocHeaderServiceImplProcessGuardTest {

    private DocHeaderServiceImpl service;
    private MenuItemProcessRepository menus;

    @BeforeEach
    void setUp() {
        service = mock(DocHeaderServiceImpl.class, CALLS_REAL_METHODS);
        menus = mock(MenuItemProcessRepository.class);
        MessageHelper messages = mock(MessageHelper.class);
        when(messages.getMessage(anyString(), any(Object[].class))).thenAnswer(inv -> inv.getArgument(0));
        ReflectionTestUtils.setField(service, "menuItemProcessRepository", menus);
        ReflectionTestUtils.setField(service, "messageHelper", messages);
        // Cấu hình như DEV: NHAP_LTM_DTHAU gom LT + MUOI × NHAP_DTHAU; dòng tắt (STATUS=0) không tính
        when(menus.findByProcessKeyOrderByMenuItemProcessIdAsc("NHAP_LTM_DTHAU")).thenReturn(List.of(
                combo("LT", "NHAP_DTHAU", 1), combo("MUOI", "NHAP_DTHAU", 1), combo("LT", "NHAP_TTIEP", 0)));
    }

    private static MenuItemProcess combo(String category, String method, int status) {
        MenuItemProcess p = new MenuItemProcess();
        p.setCategoryCode(category);
        p.setMethod(method);
        p.setProcessKey("NHAP_LTM_DTHAU");
        p.setStatus(status);
        return p;
    }

    private static DocHeaderDto dto(String processKey, String method, String category) {
        DocHeaderDto d = new DocHeaderDto();
        d.setRequestedProcessKey(processKey);
        d.setMethod(method);
        d.setCategoryCode(category);
        return d;
    }

    private void carrier(DocHeaderDto d) {
        ReflectionTestUtils.invokeMethod(service, "requireProcessOfCarrier", d, "NHAP_LTM_DTHAU");
    }

    @Test
    @DisplayName("C-28: processKey vật tư trên QĐ lương thực ⇒ chặn")
    void otherProcessKeyRejected() {
        DocHeaderDto otherProcess = dto("NHAP_VT_DTHAU", "NHAP_DTHAU", null);
        assertThatThrownBy(() -> carrier(otherProcess))
                .isInstanceOf(ValidationException.class).hasMessage("businessMinutes.validation.process.mismatch");
    }

    @Test
    @DisplayName("C-R14: hình thức không dẫn tới luồng của QĐ (kể cả tổ hợp đã tắt) ⇒ chặn")
    void methodOutsideFlowRejected() {
        DocHeaderDto notInProcess = dto(null, "NHAP_TTIEP", null);
        assertThatThrownBy(() -> carrier(notInProcess))
                .isInstanceOf(ValidationException.class).hasMessage("businessMinutes.validation.method.notInProcess");
        DocHeaderDto disabledCombo = dto(null, "NHAP_CLKK_DK", null);
        assertThatThrownBy(() -> carrier(disabledCombo))
                .isInstanceOf(ValidationException.class);
    }

    @Test
    @DisplayName("Loại hàng không thuộc luồng ⇒ chặn")
    void categoryOutsideFlowRejected() {
        DocHeaderDto otherCategory = dto(null, "NHAP_DTHAU", "VT");
        assertThatThrownBy(() -> carrier(otherCategory))
                .isInstanceOf(ValidationException.class).hasMessage("businessMinutes.validation.category.notInProcess");
    }

    @Test
    @DisplayName("Đúng luồng, hoặc client không gửi processKey/hình thức/loại hàng (form động) ⇒ cho qua")
    void matchingOrAbsentPasses() {
        assertThatCode(() -> carrier(dto("NHAP_LTM_DTHAU", "NHAP_DTHAU", "MUOI"))).doesNotThrowAnyException();
        assertThatCode(() -> carrier(dto(null, null, null))).doesNotThrowAnyException();
        assertThatCode(() -> carrier(dto(" nhap_ltm_dthau ", "nhap_dthau", "lt"))).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("Quy trình không khai ở MENU_ITEM_PROCESS (vd QLCL) ⇒ chỉ xét processKey")
    void processWithoutMenuComboOnlyChecksKey() {
        assertThatCode(() -> ReflectionTestUtils.invokeMethod(service, "requireProcessOfCarrier",
                dto(null, "BAT_KY", "BAT_KY"), "QLCL_LAB")).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("Đường menu: processKey client khác quy trình tra theo menu ⇒ chặn")
    void menuPathClientKey() {
        DocHeaderDto otherKey = dto("NHAP_VT_TTIEP", "NHAP_TTIEP", "VT");
        assertThatThrownBy(() -> ReflectionTestUtils.invokeMethod(service, "requireClientProcessKey",
                otherKey, "NHAP_VT_DTHAU")).isInstanceOf(ValidationException.class);
        assertThatCode(() -> ReflectionTestUtils.invokeMethod(service, "requireClientProcessKey",
                dto(null, "NHAP_DTHAU", "VT"), "NHAP_VT_DTHAU")).doesNotThrowAnyException();
    }
}
