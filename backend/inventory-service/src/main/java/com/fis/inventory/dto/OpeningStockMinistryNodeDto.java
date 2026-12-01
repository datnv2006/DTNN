package com.fis.inventory.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;

/**
 * Nút cây kho của một Bộ/Ngành — dùng cho combobox Bộ/Ngành (nút gốc) và ô chọn Kho dự trữ (toàn bộ nhánh con) ở màn
 * Tồn kho ban đầu của Bộ/Ngành.
 *
 * <p>Nút gốc ({@code parentId} null) chính là Bộ/Ngành; {@code id} của nó là {@code ministryId} mà
 * {@code OpeningStockFilterRequest} / {@code OpeningStockDto} nhận.</p>
 */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class OpeningStockMinistryNodeDto {

    private Long id;
    private String code;
    private String name;
    private Long parentId;

    @Builder.Default
    private List<OpeningStockMinistryNodeDto> children = new ArrayList<>();
}
