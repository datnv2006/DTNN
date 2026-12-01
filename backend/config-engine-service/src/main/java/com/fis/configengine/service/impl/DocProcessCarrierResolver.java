package com.fis.configengine.service.impl;

import com.fis.configengine.constants.AppConstants;
import com.fis.configengine.dto.DocHeaderDto;
import com.fis.configengine.entity.DocHeader;
import com.fis.configengine.repository.DocHeaderRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Chứng từ nhập hàng mà biên bản QLCL tham chiếu — để biên bản lập từ tab màn QLCL (không có menu, nên không tra
 * được MENU_ITEM_PROCESS) mượn {@code PROCESS_KEY} + {@code PROCESS_INSTANCE_ID} của luồng đang chạy (anh Hà 07/10).
 *
 * <p>Ưu tiên Số quyết định / Số lệnh ({@code DECISION_NO}, {@code ORDER_NO}) khớp {@code DOC_NO}; không có hoặc
 * không khớp thì Số hợp đồng ({@code CONTRACT_NO}) khớp {@code CONTRACT_NO} — cột đầu phiếu trước, không khớp mới tìm ở DOC_ATTR (cùng chiều, bỏ loại QLCL). Bỏ chứng từ đã xoá mềm, lấy bản mới
 * nhất.</p>
 */
@Component
@RequiredArgsConstructor
public class DocProcessCarrierResolver {

    private final DocHeaderRepository repository;

    public Optional<DocHeader> find(DocHeaderDto dto) {
        Map<String, String> attrs = dto.getAttrs() == null ? Map.of() : dto.getAttrs();
        String decisionNo = firstNonBlank(attrs.get("DECISION_NO"), attrs.get("ORDER_NO"),
                dto.getDecisionNo(), dto.getOrderNo());
        if (decisionNo != null) {
            Optional<DocHeader> byDocNo = firstActive(
                    repository.findByDocNoAndProcessKeyIsNotNullOrderByDocHeaderIdDesc(decisionNo));
            if (byDocNo.isPresent()) {
                return byDocNo;
            }
        }
        String contractNo = firstNonBlank(attrs.get("CONTRACT_NO"), dto.getContractNo());
        if (contractNo != null) {
            Optional<DocHeader> byColumn = firstActive(
                    repository.findByContractNoAndProcessKeyIsNotNullOrderByDocHeaderIdDesc(contractNo));
            if (byColumn.isPresent()) {
                return byColumn;
            }
            // Không khớp cột: Số HĐ của Lệnh/Phiếu nhập kho nằm ở DOC_ATTR — chỉ cùng chiều + loại không phải QLCL
            String direction = dto.getDirection() == null || dto.getDirection().isBlank()
                    ? AppConstants.Direction.IMPORT : dto.getDirection().trim();
            return firstActive(repository.findActiveCarriersByContractNoInAttr(contractNo, direction));
        }
        return Optional.empty();
    }

    private static Optional<DocHeader> firstActive(List<DocHeader> rows) {
        return rows.stream()
                .filter(Objects::nonNull)
                .filter(h -> h.getStatus() == null || h.getStatus() != 0)
                .findFirst();
    }

    private static String firstNonBlank(String... values) {
        for (String v : values) {
            if (v != null && !v.isBlank()) {
                return v.trim();
            }
        }
        return null;
    }
}
