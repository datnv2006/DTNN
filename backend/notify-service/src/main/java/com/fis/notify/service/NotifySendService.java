package com.fis.notify.service;

import com.business.common.model.request.NotifyRequest;

/**
 * Engine gửi thông báo: nhận một sự kiện, tra template, render, gửi từng kênh, ghi log.
 *
 * @since 2026-09-10
 */
public interface NotifySendService {

    /**
     * Xử lý một sự kiện thông báo.
     *
     * <p><b>Không ném exception cho lỗi nghiệp vụ</b> (thiếu template, template vỡ, gateway lỗi):
     * mọi nhánh đều thành một dòng {@code notify_send_log} có trạng thái riêng. Ném lên thì
     * listener sẽ bị container Kafka retry rồi bỏ (hoặc Rabbit requeue vô hạn ở nhánh drain) — trong khi thiếu
     * template thì thử lại một triệu lần vẫn thiếu.
     *
     * @return số lượt đã ghi log (= số người nhận × số kênh đã xử lý)
     */
    int process(NotifyRequest request);
}
