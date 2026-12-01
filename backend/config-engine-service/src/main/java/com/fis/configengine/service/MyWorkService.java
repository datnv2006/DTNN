package com.fis.configengine.service;

import com.fis.configengine.dto.MyWorkDto;

/** Màn "Việc của tôi" — việc ký duyệt chứng từ + báo cáo của người đang đăng nhập. */
public interface MyWorkService {

    /**
     * Việc đang chờ duyệt (task Flowable giao cho mình) + việc đã thực hiện (dòng {@code DOC_SIGNATURE} mình ký/từ
     * chối) trong {@code doneDays} ngày qua. {@code doneDays} null/ngoài khoảng ⇒ dùng mặc định.
     */
    MyWorkDto summary(Integer doneDays);
}
