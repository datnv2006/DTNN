package com.business.common.model.response;

import com.business.common.dto.SyncContractCriteriaDto;
import com.business.common.dto.SyncContractDto;
import com.business.common.dto.SyncContractGoodsDto;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.util.Collections;
import java.util.List;

/**
 * Response trả về cho FE khi đọc {@code SYNC_CONTRACT}.
 *
 * <p>Inline luôn {@link #goods} (dòng hàng hóa của hợp đồng) và {@link #criteria}
 * (chỉ tiêu chất lượng — có thể áp cho cả hợp đồng hoặc cho từng dòng hàng)
 * để FE không phải gọi thêm API con.</p>
 *
 * <p><b>PII:</b> {@code SyncContractDto.repIdNo} <b>đã được mask</b> ở tầng
 * {@code common} (xem {@code SyncServiceImpl#toContractResponse}). FE không nên
 * hiển thị trực tiếp trường này — chỉ dùng cho nghiệp vụ kiểm tra nhanh khi
 * cần xác minh CCCD người đại diện.</p>
 *
 * @author system
 */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class SyncContractResponse implements Serializable {

    private static final long serialVersionUID = 1L;

    /** Toàn bộ cột của bảng — {@code repIdNo} đã được mask ở tầng {@code common}. */
    private SyncContractDto contract;

    /** Dòng hàng hóa của hợp đồng — sắp xếp theo {@code SEQ_NO, CONTRACT_GOODS_ID}. */
    @Builder.Default
    private List<SyncContractGoodsDto> goods = Collections.emptyList();

    /**
     * Chỉ tiêu chất lượng của hợp đồng. Mỗi phần tử có {@code contractGoodsId} = id của dòng hàng
     * áp dụng, hoặc {@code null} nếu chỉ tiêu áp cho CẢ hợp đồng.
     */
    @Builder.Default
    private List<SyncContractCriteriaDto> criteria = Collections.emptyList();

    /** Điểm kho của hợp đồng ({@code SYNC_CONTRACT_SITE}) — sắp xếp theo {@code SEQ_NO, CONTRACT_SITE_ID}. */
    @Builder.Default
    private List<com.business.common.dto.SyncContractSiteDto> sites = Collections.emptyList();
}