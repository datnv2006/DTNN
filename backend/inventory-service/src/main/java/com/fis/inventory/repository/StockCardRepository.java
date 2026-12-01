package com.fis.inventory.repository;

import com.fis.data.repository.BaseRepository;
import com.fis.inventory.entity.StockCard;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

/**
 * Repository Sổ kho / Thẻ kho / Thẻ kiểm kê (STOCK_CARD).
 */
@Repository
public interface StockCardRepository extends BaseRepository<StockCard, Long> {

    boolean existsByCardNo(String cardNo);

    /**
     * Số phiếu đã có thẻ {@code cardType} ở một trong các trạng thái {@code approvalStatuses} — Thẻ kho truyền các
     * trạng thái "còn hiệu lực" (Dự thảo / Chờ duyệt / Đã duyệt): thẻ Từ chối / Đã hủy nhả phiếu để Tổng hợp thẻ sinh
     * lại (the-kho.md §Mục đích). {@code excludeCardId} = -1 khi không bỏ thẻ nào.
     */
    @Query("""
            SELECT DISTINCT c.voucherNo
            FROM StockCard c
            WHERE c.cardType = :cardType
              AND c.voucherDirection = :direction
              AND c.voucherNo IN :voucherNos
              AND c.approvalStatus IN :approvalStatuses
              AND c.stockCardId <> :excludeCardId
            """)
    List<String> findLinkedVoucherNos(@Param("cardType") String cardType,
                                      @Param("direction") String direction,
                                      @Param("voucherNos") Collection<String> voucherNos,
                                      @Param("approvalStatuses") Collection<String> approvalStatuses,
                                      @Param("excludeCardId") Long excludeCardId);

    /** Thẻ {@code cardType} của MỘT phiếu (chiều, số phiếu) đang ở một trong các trạng thái {@code approvalStatuses}. */
    List<StockCard> findByCardTypeAndVoucherDirectionAndVoucherNoAndApprovalStatusIn(String cardType,
                                                                                     String voucherDirection,
                                                                                     String voucherNo,
                                                                                     Collection<String> approvalStatuses);
}
