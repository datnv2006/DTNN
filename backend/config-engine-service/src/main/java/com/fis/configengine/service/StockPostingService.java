package com.fis.configengine.service;

import com.fis.configengine.entity.DocHeader;

/**
 * Ghi sổ kho theo cấu hình chứng từ: {@code DOC_TYPE.STOCK_EFFECT} khác NONE thì mọi lần đổi trạng thái duyệt của
 * chứng từ phải có action ở {@code STOCK_MOVEMENT} / {@code STOCK_INVENTORY} (hanx chốt 14/10).
 */
public interface StockPostingService {

    /**
     * Đồng bộ sổ kho với trạng thái HIỆN TẠI của chứng từ — gọi ngay sau khi đổi {@code APPROVAL_STATUS}, trong
     * cùng transaction. Gọi lại nhiều lần với cùng trạng thái không ghi thêm gì.
     */
    void sync(DocHeader doc);

    /**
     * Ghi sổ lúc LƯU chứng từ — chỉ cho loại cấu hình {@code STOCK_POST_ON=CREATED} ("Khi lập"); sửa thì ghi lại.
     * Gọi sau khi đã lưu lưới, trong cùng transaction.
     */
    void onSave(DocHeader doc);

    /**
     * Trước khi XOÁ chứng từ (Dự thảo): hoàn phần chứng từ đã ghi vào kho lúc lưu — Xuất hàng theo serial trả serial lại
     * tồn, Nhập hàng vào kho theo serial gộp serial về lô. Lỗi (serial đã đi tiếp) thì chặn xoá. Cùng transaction.
     */
    void onDelete(DocHeader doc);

    /**
     * Chứng từ này ghi sổ kho QUA một phiếu xuất khác (chốt serial cho phiếu mà {@code VOUCHER_NO} trỏ tới — Xuất hàng
     * theo serial), không qua dòng hàng của chính nó: {@code STOCK_EFFECT=OUT} và {@code VOUCHER_NO} trỏ được về một phiếu.
     * Loại này không cần khoá hệ thống trong lưới của chính nó (khoá kho × hàng × SL nằm trên dòng giữ của phiếu xuất).
     */
    boolean postsThroughVoucher(DocHeader doc);
}
