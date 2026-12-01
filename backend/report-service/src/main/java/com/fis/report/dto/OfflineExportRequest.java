package com.fis.report.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Map;

/** Yêu cầu xuất offline: giá trị tham số + ghi chú (để phân biệt file trong lịch sử). */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class OfflineExportRequest {
    private Map<String, Object> params;
    private String note;
}
