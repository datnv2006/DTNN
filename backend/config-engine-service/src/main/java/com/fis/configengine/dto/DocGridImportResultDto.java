package com.fis.configengine.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.Map;

/**
 * Kết quả đọc tệp Excel nhập lưới ({@code POST /business-minutes/grid-import}): chỉ đọc, chưa ghi gì — FE đưa các dòng vào
 * lưới trên form, người dùng soát rồi mới lưu.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DocGridImportResultDto {

    /** Mỗi dòng dữ liệu là {@code FIELD_KEY -> giá trị chữ} của cột lưới nhận ra được; ô trống không có khoá. */
    private List<Map<String, String>> rows;

    /** Tiêu đề cột trong tệp không khớp cột nào của lưới — bị bỏ qua, để báo cho người dùng biết. */
    private List<String> ignoredColumns;
}
