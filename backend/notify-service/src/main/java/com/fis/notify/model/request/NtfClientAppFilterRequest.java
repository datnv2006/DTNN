package com.fis.notify.model.request;

import lombok.Data;

/** Bộ lọc màn danh sách ứng dụng nhận thông báo. Chỉ field lọc; validate check-tay ở service. */
@Data
public class NtfClientAppFilterRequest {

    /** Tìm nhanh: phủ appCode + appName. */
    private String keyword;

    private String channelCode;

    /** App có phục vụ phân hệ này. */
    private String moduleCode;

    private Integer status;
}
