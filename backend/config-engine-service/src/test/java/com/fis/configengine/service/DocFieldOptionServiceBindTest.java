package com.fis.configengine.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * Bind tham số câu SQL nguồn: {@code :CURRENT_USERNAME} luôn lấy từ phiên đăng nhập, không nhận từ client.
 */
class DocFieldOptionServiceBindTest {
    @Test
    void currentSubjectCannotBeSpoofedByClient() {
        try (var security = org.mockito.Mockito.mockStatic(com.fis.security.util.SecurityUtils.class)) {
            security.when(com.fis.security.util.SecurityUtils::getSubject).thenReturn("trusted-subject");
            assertEquals("trusted-subject", DocFieldOptionService.bindValue(
                    Map.of("CURRENT_SUBJECT", "forged"), "CURRENT_SUBJECT", () -> "user"));
        }
    }

    @Test
    void currentUsernameComesFromSessionNotFromClient() {
        Map<String, String> params = Map.of("CURRENT_USERNAME", "ke_gia_mao", "current_username", "ke_gia_mao_2");
        assertEquals("admin_dtnn", DocFieldOptionService.bindValue(params, "CURRENT_USERNAME", () -> "admin_dtnn"));
        assertEquals("admin_dtnn", DocFieldOptionService.bindValue(params, "current_username", () -> "admin_dtnn"));
    }

    @Test
    void currentUsernameNullWhenNoSession() {
        assertNull(DocFieldOptionService.bindValue(Map.of(), "CURRENT_USERNAME", () -> null));
    }

    @Test
    void otherParamsStillComeFromClientIgnoringCase() {
        Map<String, String> params = Map.of("warehouse_id", "9");
        assertEquals("9", DocFieldOptionService.bindValue(params, "WAREHOUSE_ID", () -> "admin_dtnn"));
        assertNull(DocFieldOptionService.bindValue(params, "STOREHOUSE_ID", () -> "admin_dtnn"));
    }

    @Test
    void currentUsernameIsDetectedAsNamedParam() {
        assertEquals(Set.of("CURRENT_USERNAME"), DocFieldOptionService.namedParams(
                "SELECT o.ORG_UNIT_ID AS VALUE FROM V_DOC_NO_USER_CONTEXT v JOIN SYNC_ORG_UNIT o "
                        + "ON o.ORG_UNIT_ID = v.CHI_CUC_ORG_ID WHERE v.USERNAME = :CURRENT_USERNAME"));
    }

    @Test
    void categoryCodesAreResolvedByServerNotTrustedFromClient() {
        Map<String, String> params = Map.of("CATEGORY_CODE", "VT", "category_codes", "LT,MUOI,VT-CHCN", "MENU_CODE", "NHAP_HANG_QT");
        Map<String, String> trusted = DocFieldOptionService.trustedCategoryParams(params);
        // không có bean tra AP_DOMAIN ⇒ CATEGORY_CODES = mã nhóm; giá trị client gửi bị bỏ
        assertEquals("VT", DocFieldOptionService.bindValue(trusted, "CATEGORY_CODES", () -> "u"));
        assertEquals("VT", DocFieldOptionService.bindValue(trusted, "CATEGORY_CODE", () -> "u"));
        assertEquals("NHAP_HANG_QT", DocFieldOptionService.bindValue(trusted, "MENU_CODE", () -> "u"));
    }

    @Test
    void clientCategoryCodesAreAlwaysDroppedAndNullWhenMissing() {
        // client tự gửi CATEGORY_CODES mà không có CATEGORY_CODE ⇒ bỏ, bind NULL (không cho mở rộng tập loại hàng)
        Map<String, String> parentOnly = Map.of("CATEGORY_CODES", "A,B");
        assertNull(DocFieldOptionService.bindValue(
                DocFieldOptionService.trustedCategoryParams(parentOnly), "CATEGORY_CODES", () -> "u"));
        // tham số có tên mà không có giá trị ⇒ bind NULL, không lỗi
        assertNull(DocFieldOptionService.bindValue(DocFieldOptionService.trustedCategoryParams(Map.of()), "CATEGORY_CODES", () -> "u"));
        assertNull(DocFieldOptionService.bindValue(DocFieldOptionService.trustedCategoryParams(null), "CATEGORY_CODE", () -> "u"));
        assertEquals(Set.of("CATEGORY_CODE", "CATEGORY_CODES"), DocFieldOptionService.namedParams(
                "SELECT 1 AS VALUE FROM T WHERE a = :CATEGORY_CODE OR INSTR(',' || :CATEGORY_CODES || ',', ',' || b || ',') > 0"));
    }
}
