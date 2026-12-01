package com.fis.configengine.model.request;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/** Lưu cả màn Số dư khởi tạo: mốc khởi tạo + TOÀN BỘ dòng (dòng có trong DB mà không gửi lên = xóa). */
@Data
public class OpeningBalanceSaveRequest {

    /** Ngày khởi tạo hệ thống, {@code yyyy-MM-dd}. */
    private String openingDate;
    private List<OpeningBalanceLine> lines = new ArrayList<>();
}
