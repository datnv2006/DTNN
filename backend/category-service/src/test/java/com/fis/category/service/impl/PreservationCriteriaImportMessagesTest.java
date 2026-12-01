package com.fis.category.service.impl;

import org.junit.jupiter.api.Test;

import java.text.MessageFormat;
import java.util.Locale;
import java.util.ResourceBundle;

import static org.assertj.core.api.Assertions.assertThat;

/** Thông báo import chỉ tiêu sổ BQ theo chi_tieu_so_bq.md: "File chưa đúng định dạng" kèm lý do cụ thể. */
class PreservationCriteriaImportMessagesTest {
    private static String vi(String key, Object... args) {
        var bundle = ResourceBundle.getBundle("messages/messages", Locale.forLanguageTag("vi"));
        return MessageFormat.format(bundle.getString(key), args);
    }

    @Test void invalidAndMissingColumnMessagesStartWithTheFormatErrorInVietnamese() {
        assertThat(vi("preservationCriteria.import.invalidColumn", "Cột X"))
                .isEqualTo("File chưa đúng định dạng - Cột không hợp lệ: Cột X");
        assertThat(vi("preservationCriteria.import.missingColumns", "Mã chỉ tiêu"))
                .isEqualTo("File chưa đúng định dạng - Thiếu cột bắt buộc: Mã chỉ tiêu");
        assertThat(vi("preservationCriteria.validation.file.empty")).isEqualTo("File không có dữ liệu");
    }
}
