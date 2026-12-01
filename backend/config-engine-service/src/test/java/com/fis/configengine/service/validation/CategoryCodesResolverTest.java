package com.fis.configengine.service.validation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.fis.configengine.dto.DocHeaderDto;
import com.fis.configengine.service.impl.DocAutoFieldVerifier;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Tra mã loại hàng của nhóm ở AP_DOMAIN. Mã nhóm / mã loại hàng chỉ là DỮ LIỆU test (cấu hình thật ở DB).
 */
class CategoryCodesResolverTest {

    private final List<String> asked = new ArrayList<>();
    private boolean failing;

    /** Bản không cần CSDL: bảng AP_DOMAIN giả {@code {MENU}_CATEGORY_CODE} trong bộ nhớ. */
    private final CategoryCodesResolver resolver = new CategoryCodesResolver() {
        @Override
        protected List<String> query(String menuCode, String group) {
            asked.add(menuCode + "/" + group);
            if (failing) {
                throw new IllegalStateException("ORA-00942");
            }
            if (("MENU_A".equals(menuCode) || menuCode == null) && "VT".equalsIgnoreCase(group)) {
                return List.of("VT-CHCN, VT-DVCN", " vt-chcn ");
            }
            if ("MENU_A".equals(menuCode) && "LT".equalsIgnoreCase(group)) {
                return java.util.Collections.singletonList(null);
            }
            return List.of();
        }

        @Override
        protected List<String[]> queryGroups() {
            return List.of(new String[] {"LT", "LT"}, new String[] {"MUOI", "MUOI"},
                    new String[] {"VT", "VT-CHCN, VT-DVCN"}, new String[] {"VT", "VT-CHCN"});
        }
    };

    @BeforeEach
    void register() {
        resolver.register();
    }

    @AfterEach
    void unregister() {
        CategoryCodesResolver.unregister();
    }

    @Test
    void valueIsSplitByCommaTrimmedAndDeduplicated() {
        assertEquals(List.of("VT-CHCN", "VT-DVCN", "vt-chcn"), CategoryCodesResolver.codesOf("MENU_A", "VT"));
        assertEquals("VT-CHCN,VT-DVCN,vt-chcn", CategoryCodesResolver.codesTextOf("MENU_A", "VT"));
    }

    @Test
    void noRowOrNullValueFallsBackToGroupCode() {
        assertEquals(List.of("XX"), CategoryCodesResolver.codesOf("MENU_A", "XX"));
        assertEquals(List.of("LT"), CategoryCodesResolver.codesOf("MENU_A", "LT"));
        assertEquals(List.of("VT"), CategoryCodesResolver.codesOf("MENU_B", "VT"));
    }

    @Test
    void noMenuMergesGroupAcrossMenus() {
        // ô SQL chỉ khai DEPENDS_ON=CATEGORY_CODE (không MENU_CODE) vẫn ra đúng mã loại hàng, không phải chính mã nhóm
        assertEquals(List.of("VT-CHCN", "VT-DVCN", "vt-chcn"), CategoryCodesResolver.codesOf(null, "VT"));
        assertEquals(List.of("VT-CHCN", "VT-DVCN", "vt-chcn"), CategoryCodesResolver.codesOf(" ", "VT"));
        assertEquals(List.of("null/VT"), asked); // 2 lần gọi, lần sau trúng bộ nhớ đệm
        assertEquals(List.of(), CategoryCodesResolver.codesOf("MENU_A", null));
        assertNull(CategoryCodesResolver.codesTextOf("MENU_A", "  "));
    }

    @Test
    void contextIgnoresClientCategoryValuesWhenDocumentHasGroup() {
        DocHeaderDto dto = DocHeaderDto.builder().menuCode("MENU_A").categoryCode("VT").build();
        Map<String, String> ctx = DocFieldExpressionEvaluator.buildContext(dto,
                Map.of("CATEGORY_CODE", "LT", "CATEGORY_CODES", "LT,MUOI"), "IMPORT", false);
        assertEquals("VT", ctx.get("CATEGORY_CODE"));
        assertEquals("VT-CHCN,VT-DVCN,vt-chcn", ctx.get("CATEGORY_CODES"));

        DocHeaderDto noGroup = DocHeaderDto.builder().build();
        Map<String, String> fromAttrs = DocFieldExpressionEvaluator.buildContext(noGroup,
                Map.of("CATEGORY_CODE", "VT", "CATEGORY_CODES", "GIA"), "IMPORT", false);
        assertEquals("VT", fromAttrs.get("CATEGORY_CODE"));
        assertEquals("VT-CHCN,VT-DVCN,vt-chcn", fromAttrs.get("CATEGORY_CODES")); // không lấy "GIA" của client
    }

    @Test
    void groupLookupAcrossMenusUsesNullMenu() {
        assertEquals(List.of("VT-CHCN", "VT-DVCN", "vt-chcn"), CategoryCodesResolver.codesOfGroup("vt"));
        assertEquals(List.of("ZZ"), CategoryCodesResolver.codesOfGroup("ZZ"));
        assertEquals(List.of(), CategoryCodesResolver.codesOfGroup(null));
    }

    @Test
    void successIsCachedButFailureIsNotAndNeverThrows() {
        CategoryCodesResolver.codesOf("MENU_A", "VT");
        CategoryCodesResolver.codesOf("menu_a", "vt");
        assertEquals(1, asked.size());

        failing = true;
        assertEquals(List.of("NEW"), CategoryCodesResolver.codesOf("MENU_A", "NEW"));
        assertEquals(List.of("NEW"), CategoryCodesResolver.codesOf("MENU_A", "NEW"));
        assertEquals(3, asked.size()); // lần lỗi không được nhớ
    }

    @Test
    void verifierContextCarriesCategoryCodeAndCodesButNotGoodsClass() {
        Map<String, String> ctx = DocAutoFieldVerifier.context("import", "NHAP_X", "MENU_A", "VT", false);
        assertEquals("VT", ctx.get("CATEGORY_CODE"));
        assertEquals("VT-CHCN,VT-DVCN,vt-chcn", ctx.get("CATEGORY_CODES"));
        assertNull(ctx.get("GOODS_CLASS"));
        assertEquals("IMPORT", ctx.get("DIRECTION"));
        assertEquals("CREATE", ctx.get("FORM_MODE"));

        Map<String, String> none = DocAutoFieldVerifier.context("export", null, null, null, true);
        assertNull(none.get("CATEGORY_CODE"));
        assertNull(none.get("CATEGORY_CODES"));
    }

    @Test
    void evaluatorContextUsesResolvedCodesAndConditionCanTestMembership() {
        DocHeaderDto dto = DocHeaderDto.builder().menuCode("MENU_A").categoryCode("VT").build();
        Map<String, String> ctx = DocFieldExpressionEvaluator.buildContext(dto, Map.of(), "IMPORT", false);
        assertEquals("VT-CHCN,VT-DVCN,vt-chcn", ctx.get("CATEGORY_CODES"));
        assertEquals("VT", ctx.get("CATEGORY_CODE"));
        assertEquals(true, DocFieldExpressionEvaluator.isVisible("CATEGORY_CODE IN ('VT', 'LT')", ctx));
    }

    @Test
    void groupOfMapsCategoryCodeToItsGroupAndKeepsUnknown() {
        assertEquals("VT", CategoryCodesResolver.groupOf("VT-CHCN"));   // mã loại hàng cũ lưu ở chứng từ
        assertEquals("VT", CategoryCodesResolver.groupOf(" vt "));      // đã là mã nhóm
        assertEquals("LT", CategoryCodesResolver.groupOf("LT"));        // vừa là nhóm vừa là mã loại hàng
        assertEquals("XX", CategoryCodesResolver.groupOf("XX"));        // không thuộc nhóm nào ⇒ giữ nguyên
        assertNull(CategoryCodesResolver.groupOf("  "));
    }

    @Test
    void contextFallsBackToStoredGroupAttrWhenDocumentCarriesNoGroup() {
        // chứng từ cũ mở qua link không mang mã menu: dto không có categoryCode, attr đã lưu lúc tạo là mã loại hàng cũ
        DocHeaderDto old = DocHeaderDto.builder().build();
        Map<String, String> ctx = DocFieldExpressionEvaluator.buildContext(old,
                Map.of("GOODS_CATEGORY_CODE", "VT-CHCN"), "EXPORT", true);
        assertEquals("VT", ctx.get("CATEGORY_CODE"));
        assertEquals("VT-CHCN,VT-DVCN,vt-chcn", ctx.get("CATEGORY_CODES"));
        assertEquals(true, DocFieldExpressionEvaluator.isVisible("CATEGORY_CODE = 'VT'", ctx));
        // dto có nhóm thì nhóm của dto thắng attr đã lưu
        assertEquals("LT", DocFieldExpressionEvaluator.categoryGroupOf("LT", Map.of("GOODS_CATEGORY_CODE", "VT")));
    }

    @Test
    void parseIgnoresNullsAndBlanks() {
        assertEquals(List.of("A", "B"), CategoryCodesResolver.parse(java.util.Arrays.asList(null, " A ,, B", "")));
    }
}
