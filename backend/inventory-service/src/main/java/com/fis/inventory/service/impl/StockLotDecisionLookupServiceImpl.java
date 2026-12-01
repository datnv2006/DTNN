package com.fis.inventory.service.impl;

import com.business.common.service.support.DocExecutionConfig;
import com.fis.inventory.constants.AppConstants;
import com.fis.inventory.dto.StockLotDecisionDto;
import com.fis.inventory.entity.DocAttr;
import com.fis.inventory.repository.DocAttrRepository;
import com.fis.inventory.service.StockLotDecisionLookupService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Biên bản lấy mẫu (04-bien-ban-lay-mau.md): đã chọn Điểm kho, Kho, Ngăn, Lô thì Số quyết định tự gợi ý theo Biên bản nhập
 * đầy kho của Lô.
 *
 * <p>"Biên bản nhập đầy kho mới nhất của Lô" chọn như nguồn Khối lượng lô hàng của Bảng kê số lượng mẫu: id lớn nhất trong các
 * Biên bản nhập đầy kho (loại cấu hình ở {@code full-stock-doc-types}) chưa xoá, không Từ chối / Đã hủy, có Số lượng nhập hợp lệ. Biên bản đó không ghi Số quyết định ⇒ không gợi
 * ý (không lùi về biên bản cũ hơn để khỏi gợi ý quyết định không cùng đợt nhập với số lượng ở Bảng kê).</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class StockLotDecisionLookupServiceImpl implements StockLotDecisionLookupService {

    /** DOC_EXECUTION_CONFIG: loại Biên bản nhập đầy kho (nguồn Số quyết định gợi ý). */
    static final String FULL_STOCK_DOC_TYPES = "full-stock-doc-types";
    static final String ACTUAL_QTY = "ACTUAL_QTY";
    static final String DECISION_NO = "DECISION_NO";
    /** Số lượng nhập hợp lệ: số không dấu, có thể có phần thập phân (cùng điều kiện nguồn Khối lượng lô hàng). */
    private static final Pattern VALID_QTY = Pattern.compile("^\\d+([.]\\d+)?$");
    private static final Pattern LOT_ID = Pattern.compile("^\\d{1,18}$");
    /** Số biên bản xét tối đa cho một Lô — dừng ở biên bản đầu tiên có số lượng hợp lệ nên hiếm khi cần hết. */
    private static final int MAX_CANDIDATES = 50;

    private final DocAttrRepository docAttrRepository;
    private final DocExecutionConfig executionConfig;

    @Override
    @Transactional(readOnly = true)
    public StockLotDecisionDto importDecision(String lotId) {
        String lot = lotId == null ? "" : lotId.trim();
        if (!LOT_ID.matcher(lot).matches()) {
            return StockLotDecisionDto.builder().build();
        }
        List<String> receiptTypes = executionConfig.list(FULL_STOCK_DOC_TYPES);
        if (receiptTypes.isEmpty()) {
            return StockLotDecisionDto.builder().build();
        }
        // Id lưu trong DOC_ATTR là số thường (không số 0 đầu) — chuẩn hoá để "0219" cũng khớp "219"
        String normalizedLot = String.valueOf(Long.parseLong(lot));
        List<Long> receipts = docAttrRepository.findLatestDocIdsByLot(receiptTypes, normalizedLot,
                List.of(AppConstants.ApprovalStatus.REJECTED, AppConstants.ApprovalStatus.CANCELLED),
                PageRequest.of(0, MAX_CANDIDATES));
        if (receipts.isEmpty()) {
            log.info("Lô {} chưa có Biên bản nhập đầy kho — không gợi ý Số quyết định", normalizedLot);
            return StockLotDecisionDto.builder().build();
        }
        Map<Long, Map<String, String>> attrs = new HashMap<>();
        for (DocAttr attr : docAttrRepository.findByDocHeaderIdInAndFieldKeyIn(receipts, List.of(ACTUAL_QTY, DECISION_NO))) {
            attrs.computeIfAbsent(attr.getDocHeaderId(), id -> new HashMap<>()).put(attr.getFieldKey(), attr.getValue());
        }
        for (Long receipt : receipts) {
            Map<String, String> values = attrs.getOrDefault(receipt, Map.of());
            if (!hasValidQty(values.get(ACTUAL_QTY))) {
                continue;
            }
            String decisionNo = values.get(DECISION_NO) == null ? "" : values.get(DECISION_NO).trim();
            return decisionNo.isEmpty() ? StockLotDecisionDto.builder().build()
                    : StockLotDecisionDto.builder().decisionNo(decisionNo).build();
        }
        return StockLotDecisionDto.builder().build();
    }

    private static boolean hasValidQty(String qty) {
        return qty != null && VALID_QTY.matcher(qty.trim()).matches();
    }
}
