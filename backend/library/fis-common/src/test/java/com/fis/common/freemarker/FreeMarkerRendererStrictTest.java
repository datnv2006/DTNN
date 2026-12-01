package com.fis.common.freemarker;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import freemarker.cache.StringTemplateLoader;
import freemarker.core.TemplateClassResolver;
import freemarker.template.Configuration;

/**
 * Canh giữ CẶP hành vi của {@link FreeMarkerRenderer}: bản thường NUỐT lỗi, bản {@code strict}
 * NÉM lỗi.
 *
 * <p><b>Vì sao cần test này.</b> Sự khác nhau đó không nhìn thấy được ở chữ ký hàm — cả hai đều
 * {@code String -> String}. Đã trả giá thật: màn xem trước template của notify-service gọi bản
 * thường, nên gõ thiếu {@code </#if>} thì API trả HTTP 200 với body là NGUYÊN VĂN template và
 * {@code error = null}, trong khi log service có hẳn dòng ERROR "You have an unclosed #if"
 * (đo trên DEV 2026-09-09). Khối {@code catch} ở màn đó thành code chết mà không ai biết.
 *
 * <p>Test cũng chốt luôn: đổi bản thường thành ném lỗi là làm vỡ đường gọi endpoint bên thứ 3
 * của {@code fis-integration} — nên nếu ai sửa {@code renderText} cho "nhất quán", test
 * {@link #ban_thuong_nuot_loi_va_tra_lai_chuoi_goc} sẽ đỏ và nói rõ lý do.
 *
 * @since 2026-09-09
 */
class FreeMarkerRendererStrictTest {

    private FreeMarkerRenderer renderer;

    @BeforeEach
    void setUp() {
        StringTemplateLoader loader = new StringTemplateLoader();
        Configuration cfg = new Configuration(Configuration.VERSION_2_3_32);
        cfg.setTemplateLoader(loader);
        cfg.setLogTemplateExceptions(false);
        cfg.setWrapUncheckedExceptions(true);
        // BẮT BUỘC phải giống FreeMarkerConfig của fis-common, KHÔNG được để mặc định:
        // nó đặt TEMPLATE_EXCEPTION_HANDLER_KEY = "ignore". Handler đó NUỐT lỗi lúc PROCESS rồi
        // cho render chạy tiếp, nên bản test dùng handler mặc định (rethrow) sẽ xanh trong khi
        // chạy thật lại im lặng. Đã dính đúng cái đó: test "thiếu biến -> ném lỗi" xanh ở local
        // nhưng trên DEV `${x(...)}` chỉ ra chuỗi rỗng và không có exception nào.
        cfg.setTemplateExceptionHandler(freemarker.template.TemplateExceptionHandler.IGNORE_HANDLER);
        // Giống FreeMarkerSecurityConfig của notify-service: chặn ?new() tới Execute/ObjectConstructor.
        cfg.setNewBuiltinClassResolver(TemplateClassResolver.SAFER_RESOLVER);
        renderer = new FreeMarkerRenderer(cfg, loader);
    }

    @Test
    @DisplayName("Cả 2 bản đều render đúng khi template hợp lệ")
    void template_dung_thi_ca_hai_ban_render_giong_nhau() {
        Map<String, Object> model = Map.of("ten", "Nguyễn Văn A");

        assertThat(renderer.renderText("Xin chào ${ten}", model)).isEqualTo("Xin chào Nguyễn Văn A");
        assertThat(renderer.renderTextStrict("Xin chào ${ten}", model)).isEqualTo("Xin chào Nguyễn Văn A");
    }

    @Test
    @DisplayName("Bản THƯỜNG nuốt lỗi và trả lại chính chuỗi template gốc")
    void ban_thuong_nuot_loi_va_tra_lai_chuoi_goc() {
        String hong = "<#if ten>chua dong if";

        // ĐÂY LÀ HÀNH VI CỐ Ý, không phải bug: đường gọi endpoint bên thứ 3 của fis-integration
        // thà gửi đi thứ gì đó còn hơn làm vỡ cả lượt tích hợp.
        // Nhưng chính nó làm màn xem trước im lặng -> mới phải có bản strict.
        assertThat(renderer.renderText(hong, Map.of()))
                .as("đổi chỗ này thành ném lỗi là đổi hành vi của IntegrationServiceImpl")
                .isEqualTo(hong);
    }

    @Test
    @DisplayName("Bản STRICT ném TemplateRenderException khi sai cú pháp")
    void ban_strict_nem_loi_khi_sai_cu_phap() {
        assertThatThrownBy(() -> renderer.renderTextStrict("<#if ten>chua dong if", Map.of()))
                .isInstanceOf(TemplateRenderException.class)
                .hasMessageContaining("#if");
    }

    @Test
    @DisplayName("Bản STRICT ném lỗi khi template dùng biến chưa khai")
    void ban_strict_nem_loi_khi_thieu_bien() {
        // Thiếu biến là lỗi hay gặp nhất ở màn soạn template: gõ ${docNo} mà quên khai trong
        // Biến mẫu. Bản thường trả lại nguyên văn nên người soạn không hề biết.
        assertThatThrownBy(() -> renderer.renderTextStrict("Ma ${chuaKhaiBienNay}", Map.of()))
                .isInstanceOf(TemplateRenderException.class);
    }

    @Test
    @DisplayName("SAFER_RESOLVER chặn ?new() tới Execute — và bản STRICT làm việc đó LỘ RA")
    void ban_strict_lam_lo_ra_viec_ssti_bi_chan() {
        String ssti = "AAA<#assign x=\"freemarker.template.utility.Execute\"?new()>BBB${x(\"whoami\")}CCC";

        // ĐIỀU DUY NHẤT quan trọng về bảo mật: kết quả KHÔNG chứa output của lệnh.
        //
        // Bản thường trả về đúng PHẦN LITERAL ("AAABBBCCC") chứ không phải chuỗi template gốc:
        // handler `ignore` nuốt lỗi lúc process rồi cho render chạy tiếp, nên `t.process` kết thúc
        // bình thường và `catch ... return source` KHÔNG hề chạy.
        // Khớp đúng số đo trên DEV 2026-09-09: gửi chuỗi này lên nhận về "AAABBBCCC".
        assertThat(renderer.renderText(ssti, Map.of()))
                .as("tuyệt đối không được chứa kết quả lệnh")
                .doesNotContain("root")
                .isEqualTo("AAABBBCCC");

        // Bản strict nói thẳng là đã bị chặn, thay vì để người đọc tự đoán từ chỗ bị khuyết.
        assertThatThrownBy(() -> renderer.renderTextStrict(ssti, Map.of()))
                .isInstanceOf(TemplateRenderException.class);
    }

    @Test
    @DisplayName("Nguồn rỗng/null KHÔNG bị coi là lỗi ở cả 2 bản")
    void nguon_rong_khong_phai_loi() {
        // Template rỗng là chuyện bình thường — kênh SMS không có tiêu đề. Nếu bản strict ném
        // lỗi ở đây thì mọi lượt xem trước của template SMS sẽ báo lỗi giả.
        assertThat(renderer.renderTextStrict(null, Map.of())).isNull();
        assertThat(renderer.renderTextStrict("", Map.of())).isEmpty();
        assertThat(renderer.renderTextStrict("   ", Map.of())).isEqualTo("   ");
    }

    @Test
    @DisplayName("Bản HTML strict vẫn escape HTML như bản thường")
    void ban_html_strict_van_escape() {
        Map<String, Object> model = Map.of("ten", "<script>alert(1)</script>");

        assertThat(renderer.renderHtmlStrict("<p>${ten}</p>", model))
                .doesNotContain("<script>")
                .contains("&lt;script&gt;");
    }
}
