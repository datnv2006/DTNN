package com.fis.report.jasper;

import static org.assertj.core.api.Assertions.assertThat;

import java.awt.Font;
import java.util.Locale;

import net.sf.jasperreports.engine.DefaultJasperReportsContext;
import net.sf.jasperreports.engine.fonts.FontFamily;
import net.sf.jasperreports.engine.fonts.FontInfo;
import net.sf.jasperreports.engine.fonts.FontUtil;
import org.junit.jupiter.api.Test;

/**
 * Container chạy report-service không có font hệ thống: họ font mẫu dùng phải được đăng ký qua font extension
 * ({@code jasperreports_extension.properties} → {@code fonts/fis-fonts.xml}). Font hệ thống của máy DEV không
 * tính — {@link FontUtil#getFontInfo} chỉ thấy font đăng ký qua extension.
 */
class FisFontExtensionTest {

    @Test
    void timesNewRomanDangKyQuaExtension() {
        FontInfo info = FontUtil.getInstance(DefaultJasperReportsContext.getInstance())
                .getFontInfo("Times New Roman", Locale.forLanguageTag("vi-VN"));

        assertThat(info).isNotNull();
        FontFamily family = info.getFontFamily();
        assertThat(family.getNormalFace().getTtf()).isEqualTo("fonts/TrueType/times.ttf");
        for (Font font : new Font[] {family.getNormalFace().getFont(), family.getBoldFace().getFont(),
                family.getItalicFace().getFont(), family.getBoldItalicFace().getFont()}) {
            assertThat(font.canDisplayUpTo("Chất lượng gạo xuất kho — Điểm kho, Ngăn/lô")).isEqualTo(-1);
        }
    }
}
