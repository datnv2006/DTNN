package com.fis.inventory.service;

import com.fis.inventory.entity.StockMovement;
import com.fis.inventory.model.request.StockLedgerPostRequest;

import java.util.Collection;

/** Ghi sổ kho dùng chung cho các màn Tồn kho ban đầu / Nhập / Xuất của Bộ/Ngành. */
public interface StockLedgerService {

    String IMPORT = "IMPORT";
    String EXPORT = "EXPORT";
    /** Tồn kho ban đầu của Bộ/Ngành — chiều nhập, mỗi (kho, hàng) tối đa 1 dòng APPROVED. */
    String OPENING = "OPENING";
    String STATUS_APPROVED = "APPROVED";
    String STATUS_CANCELLED = "CANCEL";

    /** Loại biến động làm tăng tồn (nhập, tồn đầu). */
    static boolean isInbound(String movementType) {
        return IMPORT.equals(movementType) || OPENING.equals(movementType);
    }

    /**
     * Ghi phiếu APPROVED, cập nhật tồn và BALANCE_AFTER; xuất vượt tồn thì từ chối. Khi request mang
     * {@code movementId} thì ghi lên chính dòng đó (sau {@link #reverse}) thay vì tạo dòng mới.
     */
    StockMovement post(StockLedgerPostRequest request);

    /** Huỷ phiếu APPROVED và hoàn kho (nhập: trừ lại; xuất: cộng lại); dòng vẫn còn với trạng thái CANCEL. */
    StockMovement cancel(Long movementId, String user);

    /**
     * Hoàn tác tác động của phiếu lên tồn/lô và gỡ các dòng chi tiết của nó, nhưng GIỮ dòng STOCK_MOVEMENT để
     * {@link #post} ghi lại lên cùng MOVEMENT_ID (Sửa). Lô do phiếu nhập tạo ra bị xóa nếu không còn dòng chi tiết nào
     * khác trỏ tới; hàng đã xuất bớt khỏi lô thì từ chối.
     */
    void reverse(Long movementId, String user);

    /**
     * Sửa tại chỗ phiếu nhập/tồn đầu khi KHO + HÀNG không đổi: điều chỉnh lô, dòng chi tiết và tổng tồn theo CHÊNH LỆCH
     * số lượng (đơn giá lô cập nhật theo request), nên vẫn sửa được khi lô đã xuất bớt miễn số lượng mới không thấp hơn
     * phần đã xuất. Khác kho/hàng thì rơi về {@link #reverse} + {@link #post}. Request phải mang {@code movementId}.
     */
    StockMovement adjust(StockLedgerPostRequest request);

    /**
     * Khóa các dòng STOCK_INVENTORY theo thứ tự id TĂNG DẦN (tránh deadlock khi một thao tác chạm hai dòng tồn). Phải
     * gọi trước khi đọc bất kỳ dòng tồn nào của giao dịch.
     */
    void lockInventories(Collection<Long> inventoryIds);

    /** Xóa cứng phiếu: {@link #reverse} rồi xóa dòng STOCK_MOVEMENT. */
    void delete(Long movementId, String user);
}
