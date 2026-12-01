package com.fis.configengine.service;

import com.fis.configengine.dto.DocTypeConfigDto;

/** Đọc cấu hình giao diện động của loại chứng từ (DOC_TYPE + các bảng cấu hình con). */
public interface DocTypeConfigService {

    DocTypeConfigDto fetch(String docTypeCode);

    /** Tên loại chứng từ để hiển thị; không tìm thấy hoặc chưa đặt tên thì trả lại mã. */
    String displayName(String docTypeCode);
}
