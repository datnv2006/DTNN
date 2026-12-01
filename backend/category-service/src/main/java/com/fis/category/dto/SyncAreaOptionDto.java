package com.fis.category.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Một địa bàn ({@code SYNC_AREA}) trong ô chọn Tỉnh/Thành phố hoặc Phường/Xã — FE lọc xã theo {@code parentId}. */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class SyncAreaOptionDto {

    private Long id;
    /** Mã đơn vị hành chính chính thức: tỉnh 2 chữ số, xã 5 chữ số. */
    private String code;
    private String name;
    /** Tỉnh cha của xã {@code -> SYNC_AREA.AREA_ID}; {@code null} với tỉnh. */
    private Long parentId;
}
