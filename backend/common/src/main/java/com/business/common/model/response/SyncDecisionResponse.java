package com.business.common.model.response;

import com.business.common.dto.SyncDecisionDetailDto;
import com.business.common.dto.SyncDecisionDto;
import com.business.common.enums.DecisionType;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.util.Collections;
import java.util.List;

/**
 * Response trả về cho FE khi đọc {@code SYNC_DECISION}.
 *
 * <p>Inline luôn {@link #details} (danh sách {@code SYNC_DECISION_DETAIL}) để FE
 * không phải gọi thêm API con. {@code KHAC} (văn bản) trả danh sách rỗng.</p>
 *
 * <p>Hai trường dẫn xuất giúp FE đỡ phải tự tra {@link DecisionType}:
 * <ul>
 *   <li>{@link #decisionType} — mã gốc từ DB (vd {@code "XUAT_CAP"}).</li>
 *   <li>{@link #decisionTypeLabel} — nhãn tiếng Việt (vd {@code "Xuất cấp"}); {@code null}
 *       nếu giá trị DB không nằm trong {@link DecisionType} (ví dụ nguồn thêm mới).</li>
 * </ul>
 * </p>
 *
 * @author system
 */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class SyncDecisionResponse implements Serializable {

    private static final long serialVersionUID = 1L;

    /** Toàn bộ cột của bảng {@code SYNC_DECISION}. */
    private SyncDecisionDto decision;

    /** Mã loại quyết định (giống {@code decision.decisionType} — tách ra cho FE dễ bind). */
    private String decisionType;

    /** Nhãn tiếng Việt của {@link #decisionType} (xem {@link DecisionType}). */
    private String decisionTypeLabel;

    /** Danh sách dòng giao kho — rỗng với quyết định {@code KHAC}. */
    @Builder.Default
    private List<SyncDecisionDetailDto> details = Collections.emptyList();
}