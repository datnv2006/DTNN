package com.fis.configengine.service.impl;

import com.fis.common.util.ValidationUtils;
import com.fis.configengine.constants.AppConstants;
import com.fis.configengine.entity.DocHeader;
import com.fis.configengine.model.request.DocHeaderFilterRequest;
import com.fis.configengine.service.approval.DocSignPermission;
import com.fis.configengine.service.quality.QualityGoodsKinds;
import com.fis.configengine.specification.DocHeaderSpecification;
import com.fis.core.helper.MessageHelper;
import com.fis.core.util.CoreUtils;
import jakarta.validation.ValidationException;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * Điều kiện lọc của màn danh sách biên bản — tách khỏi {@link DocHeaderServiceImpl}; tìm kiếm và xuất danh sách dùng CHUNG
 * {@link #build} để hai chỗ không lệch điều kiện. Không tiêm ngược {@link DocHeaderServiceImpl}.
 */
@Service
@RequiredArgsConstructor
public class DocHeaderListFilter {

    /**
     * Quý / kỳ lọc danh sách (bộ lọc Định kỳ của màn Kiểm tra chất lượng): số 0..12 như ô INSPECTION_PERIOD_NO lưu — Quý
     * Lương thực/Muối 1..4, Mốc định kỳ Vật tư theo AP_DOMAIN PERIODIC_MILESTONE bắt đầu từ 0 (sheet Danh mục dùng chung 01/11).
     */
    private static final java.util.regex.Pattern INSPECTION_PERIOD_NO_PATTERN =
            java.util.regex.Pattern.compile("^(\\d|1[0-2])$");

    private final MessageHelper messageHelper;
    private final DocSignPermission signPermission;
    private final DocListSearchResolver docListSearchResolver;
    private final DocListVisibilityService listVisibility;
    private final DocExecutionStatusService executionStatus;
    /** Từ mở đầu Tên hàng theo nhóm hàng (AP_DOMAIN GOODS_GROUP_NAME_WORDS); null khi dựng tay trong test. */
    private QualityGoodsKinds goodsKinds;

    @Autowired(required = false)
    void setGoodsKinds(QualityGoodsKinds goodsKinds) {
        this.goodsKinds = goodsKinds;
    }

    /**
     * Điều kiện của màn danh sách — tìm kiếm và xuất danh sách dùng CHUNG một hàm này để hai chỗ không
     * lệch điều kiện lọc.
     */
    Specification<DocHeader> build(DocHeaderFilterRequest filter) {
        // Bắt buộc có chiều: bỏ trống thì specification trả CẢ 2 chiều, lưới nhập lẫn phiếu xuất.
        requireDirection(filter.getDirection());
        Specification<DocHeader> scope = DocHeaderSpecification.hasDirection(filter.getDirection())
                .and(DocHeaderSpecification.isActive())
                .and(listVisibility.visibleRecords(filter.getDirection(), filter.getMethod(), filter.getDocTypeCode(),
                        signPermission::openTaskOwnerIds, CoreUtils.getUsername()))
                .and(docListSearchResolver.resolve(filter))
                .and(DocHeaderSpecification.hasDocNo(filter.getDocNo()))
                .and(DocHeaderSpecification.hasDocTypeCode(filter.getDocTypeCode()))
                .and(DocHeaderSpecification.hasPlanYear(filter.getPlanYear()))
                .and(DocHeaderSpecification.hasApprovalStatus(filter.getApprovalStatus()))
                .and(DocHeaderSpecification.hasMethod(filter.getMethod()))
                .and(DocHeaderSpecification.hasProcessKey(filter.getProcessKey()))
                .and(DocHeaderSpecification.hasInspectionKind(filter.getInspectionKind()))
                .and(DocHeaderSpecification.hasGoodsGroup(filter.getGoodsGroup(),
                        goodsKinds == null ? List.of() : goodsKinds.goodsNameWords(filter.getGoodsGroup())))
                .and(DocHeaderSpecification.hasInspectionPeriodNo(
                        requireInspectionPeriodNo(filter.getInspectionPeriodNo())))
                .and(DocHeaderSpecification.hasInspectionDate(requireInspectionDate(filter.getInspectionDate())))
                .and(DocHeaderSpecification.excludesApprovalStatuses(filter.getExcludeApprovalStatuses()));
        return executionStatus.filterList(scope, filter);
    }

    /** Quý / mốc lọc danh sách: "0".."12" (màn QLCL gửi Quý 1..4 hoặc Mốc VT 0..2); sai định dạng báo 400 thay vì lọc ra rỗng. {@code null} = không lọc. */
    private String requireInspectionPeriodNo(String raw) {
        if (ValidationUtils.isBlank(raw)) {
            return null;
        }
        String periodNo = raw.trim();
        if (!INSPECTION_PERIOD_NO_PATTERN.matcher(periodNo).matches()) {
            throw new ValidationException(messageHelper.getMessage(
                    "businessMinutes.search.field.invalidValue", "INSPECTION_PERIOD_NO"));
        }
        return periodNo;
    }

    /** Ngày kiểm tra lọc danh sách: {@code yyyy-MM-dd}; sai định dạng báo 400. Trả về đúng dạng DOC_ATTR lưu. */
    private String requireInspectionDate(String raw) {
        if (ValidationUtils.isBlank(raw)) {
            return null;
        }
        try {
            return java.time.LocalDate.parse(raw.trim()).toString();
        } catch (java.time.format.DateTimeParseException e) {
            throw new ValidationException(messageHelper.getMessage(
                    "businessMinutes.search.field.invalidValue", "INSPECTION_FROM_DATE"));
        }
    }

    /** Chiều chứng từ là bắt buộc từ khi gộp 2 service (2026-09-22). */
    void requireDirection(String direction) {
        if (!AppConstants.Direction.hopLe(direction)) {
            throw new ValidationException(
                    messageHelper.getMessage("businessMinutes.validation.direction.required"));
        }
    }
}
