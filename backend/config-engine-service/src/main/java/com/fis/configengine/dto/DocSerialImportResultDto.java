package com.fis.configengine.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/** File serial hợp lệ — các dòng để FE nạp vào danh sách chọn và hiện bảng kết quả. Chưa ghi gì vào CSDL. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DocSerialImportResultDto {

    private List<Row> rows;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Row {
        private String serialNo;
        private String goodsCode;
        private String compartmentCode;
        private String lotCode;
    }
}
