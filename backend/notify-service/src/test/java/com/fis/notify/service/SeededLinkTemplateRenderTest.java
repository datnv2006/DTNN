package com.fis.notify.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fis.common.freemarker.FreeMarkerRenderer;
import com.fis.integration.template.TemplateService;

import freemarker.cache.StringTemplateLoader;
import freemarker.core.TemplateClassResolver;
import freemarker.template.Configuration;
import freemarker.template.TemplateExceptionHandler;

/**
 * Render CHÍNH các chuỗi {@code LINK_TEMPLATE} đã seed lên DB DEV 12/10 bằng FreeMarker thật, cấu hình như chạy thật
 * (handler IGNORE + bản strict). Biến đúng hình dạng {@code SignRequestNotifier} gửi: mọi giá trị là chuỗi.
 *
 * <p>Nguồn: {@code Document/database/seed-261012-ntf-template-link.sql} (#10) và
 * {@code seed-261012-ntf-template-doc-sign-request.sql} (#11), đường dẫn chứng từ đổi sang route menu ở
 * {@code seed-261012-ntf-template-ket-qua-ky.sql}. Sửa seed thì sửa cả hằng ở đây.
 */
class SeededLinkTemplateRenderTest {

    static final String DOC_LINK = "<#if menuCode?has_content>/document-dynamic/menu/${menuCode}/${docHeaderId}?"
            + "<#if goods?has_content>goods=${goods}&</#if><#if method?has_content>method=${method}&</#if>"
            + "docCode=${docTypeCode}&mode=view"
            + "<#elseif direction == \"IMPORT\" || direction == \"EXPORT\">"
            + "/document-dynamic/${direction?lower_case}/${docHeaderId}?docCode=${docTypeCode}&mode=view</#if>";
    static final String REPORT_LINK = "/report/viewer/${reportConfigCode}?instanceId=${reportInstanceId}";

    private NotifyLinkResolver resolver;

    @BeforeEach
    void setUp() {
        StringTemplateLoader loader = new StringTemplateLoader();
        Configuration cfg = new Configuration(Configuration.VERSION_2_3_32);
        cfg.setTemplateLoader(loader);
        cfg.setLogTemplateExceptions(false);
        cfg.setWrapUncheckedExceptions(true);
        cfg.setTemplateExceptionHandler(TemplateExceptionHandler.IGNORE_HANDLER);
        cfg.setNewBuiltinClassResolver(TemplateClassResolver.SAFER_RESOLVER);
        TemplateService templateService = new TemplateService(new FreeMarkerRenderer(cfg, loader), new ObjectMapper());
        resolver = new NotifyLinkResolver(templateService, new NotifyLinkPolicy());
    }

    @Test
    @DisplayName("Chứng từ có menu -> route menu kèm goods/method (dựng được cây quy trình)")
    void chung_tu_route_menu() {
        assertThat(resolver.resolve("WEB", null, DOC_LINK, docVars("IMPORT", "NHAP_HANG_QT", "LT", "NHAP_DTHAU")).link())
                .isEqualTo("/document-dynamic/menu/NHAP_HANG_QT/1234?goods=LT&method=NHAP_DTHAU&docCode=PNK&mode=view");
        assertThat(resolver.resolve("WEB", null, DOC_LINK, docVars("IMPORT", "MENU_X", "", "")).link())
                .isEqualTo("/document-dynamic/menu/MENU_X/1234?docCode=PNK&mode=view");
    }

    @Test
    @DisplayName("Không map menu / config-engine bản cũ (thiếu biến menuCode) -> route :direction như trước")
    void chung_tu_khong_menu() {
        assertThat(resolver.resolve("WEB", null, DOC_LINK, docVars("EXPORT", "", "", "")).link())
                .isEqualTo("/document-dynamic/export/1234?docCode=PNK&mode=view");
        Map<String, Object> cu = Map.of("direction", "IMPORT", "docHeaderId", "1234", "docTypeCode", "PNK");
        assertThat(resolver.resolve("WEB", null, DOC_LINK, cu).link())
                .isEqualTo("/document-dynamic/import/1234?docCode=PNK&mode=view");
    }

    @Test
    @DisplayName("Chứng từ DIRECTION=NONE -> không link, KHÔNG báo lỗi (thông báo vẫn gửi bình thường)")
    void chung_tu_none() {
        NotifyLinkResolver.Result r = resolver.resolve("WEB", null, DOC_LINK, docVars("NONE", "", "", ""));
        assertThat(r.link()).isNull();
        assertThat(r.error()).isNull();
    }

    @Test
    @DisplayName("Báo cáo -> mở đúng bản; thiếu biến (report-service bản cũ) -> null + lỗi, không ném")
    void bao_cao() {
        Map<String, Object> vars = Map.of("reportConfigCode", "BC_CL_GAO", "reportInstanceId", "45");
        assertThat(resolver.resolve("WEB", null, REPORT_LINK, vars).link())
                .isEqualTo("/report/viewer/BC_CL_GAO?instanceId=45");

        NotifyLinkResolver.Result old = resolver.resolve("WEB", null, REPORT_LINK, Map.of("reportCode", "X"));
        assertThat(old.link()).isNull();
        assertThat(old.error()).isNotNull();
    }

    private static Map<String, Object> docVars(String direction, String menuCode, String goods, String method) {
        return Map.of("direction", direction, "docHeaderId", "1234", "docTypeCode", "PNK", "code", "01/PNK",
                "menuCode", menuCode, "goods", goods, "method", method);
    }
}
