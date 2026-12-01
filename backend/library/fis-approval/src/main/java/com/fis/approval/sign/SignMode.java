package com.fis.approval.sign;

/**
 * Hai cách tạo chữ ký. Chốt 2026-08-24: <b>làm cả hai</b> vì SA chưa chốt được hướng nào, và chọn
 * sai rồi sửa ngược thì đắt hơn nhiều so với viết thêm một cài đặt.
 */
public enum SignMode {

    /**
     * Ký chồng lên chính file PDF. Mỗi lượt ký sinh một object mới bất biến — ghi đè object đã ký là
     * mất khả năng chứng minh ai ký lên nội dung nào.
     */
    PDF,

    /**
     * Ký lên hash của file. File giữ nguyên một object từ lúc đóng băng; chữ ký + hash nằm ở
     * {@code DOC_SIGNATURE}. Sinh lại file ở chế độ này là vô hiệu <b>toàn bộ</b> chữ ký cùng lúc.
     */
    HASH
}
