package com.fis.file.util;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class FileUploadUtilsSlashTest {

    /** Chuỗi regex cũ — giữ lại làm chuẩn so sánh. */
    private static String legacy(String s) {
        // Bỏ '/' cuối = đảo chuỗi rồi bỏ '/' ĐẦU ("^/+" neo đầu chuỗi nên tuyến tính) — cùng nghĩa với
        // replaceAll("/+$", "") cũ nhưng không quay lui O(n^2) khi chuỗi có dãy '/' dài ở giữa.
        String noLeading = s.replaceAll("^/+", "");
        String noTrailing = new StringBuilder(
                new StringBuilder(noLeading).reverse().toString().replaceFirst("^/+", "")).reverse().toString();
        return noTrailing.replaceAll("/{2,}", "/");
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "", "/", "//", "///", "abc", "/abc", "abc/", "/abc/", "//a//b///c//", "a/b/c", "a//b", "/a b/",
            "abc/xyz", "///a", "a///", "a/./b", "x"})
    @DisplayName("trimAndCollapseSlashes khớp đúng kết quả chuỗi replaceAll cũ")
    void sameAsLegacyRegexChain(String input) {
        assertThat(FileUploadUtils.trimAndCollapseSlashes(input)).isEqualTo(legacy(input));
    }

    @Test
    @DisplayName("Chuỗi '/' rất dài chạy tuyến tính, không treo")
    void longInputIsLinear() {
        String input = "/".repeat(200_000) + "a" + "/".repeat(200_000);
        assertThat(FileUploadUtils.trimAndCollapseSlashes(input)).isEqualTo("a");
    }
}
