package com.fis.configengine.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.parser.PartTree;

import com.fis.configengine.entity.MenuItemProcess;

/**
 * Lỗi chỉ lộ lúc service KHỞI ĐỘNG (unit test khác đều mock repository): chèn method mới vào giữa {@code @Query} và
 * {@code findActive} làm annotation dính sang method mới ⇒ Spring Data dựng repository lỗi ⇒ config-engine không lên.
 */
class MenuItemProcessRepositoryShapeTest {

    @Test
    @DisplayName("@Query nằm trên findActive; method tra ngược là derived query hợp lệ với entity")
    void repository_dung_hinh() throws Exception {
        assertThat(MenuItemProcessRepository.class
                .getMethod("findActive", String.class, String.class, String.class)
                .isAnnotationPresent(Query.class)).isTrue();
        assertThat(MenuItemProcessRepository.class
                .getMethod("findByProcessKeyOrderByMenuItemProcessIdAsc", String.class)
                .isAnnotationPresent(Query.class)).isFalse();
        // PartTree là đúng bộ parse Spring Data dùng lúc khởi động — sai tên thuộc tính là ném ở đây.
        assertThatCode(() -> new PartTree("findByProcessKeyOrderByMenuItemProcessIdAsc", MenuItemProcess.class))
                .doesNotThrowAnyException();
    }
}
