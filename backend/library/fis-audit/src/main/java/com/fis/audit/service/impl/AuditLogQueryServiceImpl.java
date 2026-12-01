package com.fis.audit.service.impl;

import com.fis.audit.document.ColumnLog;
import com.fis.audit.document.TableLog;
import com.fis.audit.model.request.AuditLogFilterRequest;
import com.fis.audit.model.response.AuditDetailRes;
import com.fis.audit.model.response.AuditLogRes;
import com.fis.audit.model.response.ColumnDiffRes;
import com.fis.audit.service.AuditLogQueryService;
import com.fis.common.model.request.SearchRequest;
import com.fis.common.model.response.PageableResponse;
import com.fis.common.util.ValidationUtils;
import com.fis.core.exception.NotFoundException;
import com.fis.core.helper.MessageHelper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Cài đặt tra cứu lịch sử thay đổi dữ liệu (chỉ đọc) trên MongoDB - màn S11.
 * Tái dùng document {@link TableLog}/{@link ColumnLog} (cùng library {@code fis-audit}) do
 * consumer Kafka audit ghi; dùng {@link MongoTemplate} để lọc động trên collection {@code table_log}
 * và {@code column_log}. Read-only (Rule 1).
 *
 * @author system
 * @since 2026-07-01
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AuditLogQueryServiceImpl implements AuditLogQueryService {

    // Tên field trong document TableLog (mapping mặc định theo tên thuộc tính Java) - dùng cho Criteria/Sort
    private static final String FIELD_APP_CODE = "appCode";
    private static final String FIELD_TABLE_NAME = "tableName";
    private static final String FIELD_ACTION_TYPE = "actionType";
    private static final String FIELD_USER_ID = "userId";
    private static final String FIELD_ROW_ID = "rowId";
    private static final String FIELD_ACTION_DATE = "actionDate";

    // Field trong document ColumnLog trỏ về table_log._id
    private static final String FIELD_TABLE_LOG_ID = "tableLogId";

    private final MongoTemplate mongoTemplate;
    private final MessageHelper messageHelper;

    @Override
    public PageableResponse<AuditLogRes> searchAuditLogs(SearchRequest<AuditLogFilterRequest> request) {
        log.info("Tra cứu lịch sử thay đổi dữ liệu với filter: {}", request == null ? null : request.getFilter());

        try {
            AuditLogFilterRequest filter = request == null ? null : request.getFilter();

            // Dựng điều kiện lọc động dùng chung cho đếm tổng và lấy trang dữ liệu
            Criteria criteria = buildCriteria(filter);

            // Xác định page/size (page nhận từ FE là 1-based) - chuẩn hóa như S02/S10
            int page = 0;
            int size = 10;
            if (request != null && request.getPagination() != null) {
                page = request.getPagination().getPage() - 1;
                if (page < 0) {
                    page = 0;
                }
                size = request.getPagination().getSize();
            }

            // Đếm tổng theo điều kiện lọc (dùng cho phân trang)
            Query countQuery = new Query(criteria);
            long totalElements = mongoTemplate.count(countQuery, TableLog.class);

            // Truy vấn trang dữ liệu, mặc định sắp theo actionDate giảm dần (UI: mới nhất trước)
            Query dataQuery = new Query(criteria)
                    .with(Sort.by(Sort.Direction.DESC, FIELD_ACTION_DATE))
                    .skip((long) page * size)
                    .limit(size);
            List<TableLog> tableLogs = mongoTemplate.find(dataQuery, TableLog.class);

            // Map document -> response row
            List<AuditLogRes> content = new ArrayList<>(tableLogs.size());
            for (TableLog tableLog : tableLogs) {
                content.add(toAuditLogRes(tableLog));
            }

            int totalPages = size == 0 ? 0 : (int) Math.ceil((double) totalElements / size);

            log.info("Tra cứu lịch sử thay đổi thành công - tổng: {}", totalElements);

            return PageableResponse.<AuditLogRes>builder()
                    .content(content)
                    .pageNumber(page)
                    .pageSize(size)
                    .totalPages(totalPages)
                    .totalElements(totalElements)
                    .numberOfElements(content.size())
                    .build();

        } catch (Exception e) {
            log.error("Lỗi khi tra cứu lịch sử thay đổi: {}", e.getMessage(), e);
            throw e;
        }
    }

    @Override
    public AuditDetailRes getAuditDetail(String tableLogId) {
        log.info("Lấy chi tiết diff lịch sử thay đổi: {}", tableLogId);

        try {
            // Lấy bản ghi mức bảng theo id; không thấy -> NotFoundException
            TableLog tableLog = mongoTemplate.findById(tableLogId, TableLog.class);
            if (tableLog == null) {
                log.error("Không tìm thấy table_log với id: {}", tableLogId);
                throw new NotFoundException(messageHelper.getMessage("auditLog.notFound"));
            }

            // Lấy danh sách diff từng cột theo tableLogId (có thể rỗng nếu chưa parse xong)
            Query columnQuery = new Query(Criteria.where(FIELD_TABLE_LOG_ID).is(tableLogId));
            List<ColumnLog> columnLogs = mongoTemplate.find(columnQuery, ColumnLog.class);
            List<ColumnDiffRes> columns = new ArrayList<>(columnLogs.size());
            for (ColumnLog columnLog : columnLogs) {
                columns.add(toColumnDiffRes(columnLog));
            }

            log.info("Lấy chi tiết diff thành công: {} - số cột: {}", tableLogId, columns.size());

            return AuditDetailRes.builder()
                    .tableLogId(tableLog.getId())
                    .moduleLogId(tableLog.getModuleLogId())
                    .appCode(tableLog.getAppCode())
                    .tableName(tableLog.getTableName())
                    .rowId(tableLog.getRowId())
                    .actionType(tableLog.getActionType())
                    .userId(tableLog.getUserId())
                    .actionDate(tableLog.getActionDate())
                    .columns(columns)
                    .build();

        } catch (Exception e) {
            log.error("Lỗi khi lấy chi tiết diff lịch sử thay đổi: {}", e.getMessage(), e);
            throw e;
        }
    }

    /**
     * Dựng điều kiện lọc động cho collection table_log từ bộ lọc S11.
     * Mỗi điều kiện tách rõ ràng để dễ đọc và debug; bộ lọc rỗng -> không thêm điều kiện.
     */
    private Criteria buildCriteria(AuditLogFilterRequest filter) {
        Criteria criteria = new Criteria();
        if (filter == null) {
            return criteria;
        }

        List<Criteria> conditions = new ArrayList<>();

        // Lọc theo ứng dụng phát sự kiện (khớp chính xác, in hoa — dùng index appCode + actionDate)
        if (!ValidationUtils.isNullOrEmpty(filter.getAppCode())) {
            conditions.add(Criteria.where(FIELD_APP_CODE).is(filter.getAppCode().trim().toUpperCase()));
        }

        // Lọc theo tên bảng: tìm CHỨA, không phân biệt hoa thường (quy tắc chung "Tìm nhanh").
        // Regex không neo đầu nên không dùng index tableName — khoảng ngày (FE luôn gửi) giới hạn phạm vi quét.
        if (!ValidationUtils.isNullOrEmpty(filter.getTableName())) {
            String escaped = Pattern.quote(filter.getTableName().trim());
            conditions.add(Criteria.where(FIELD_TABLE_NAME).regex(escaped, "i"));
        }

        // Lọc theo action (khớp chính xác, in hoa)
        if (!ValidationUtils.isNullOrEmpty(filter.getAction())) {
            conditions.add(Criteria.where(FIELD_ACTION_TYPE).is(filter.getAction().trim().toUpperCase()));
        }

        // Lọc theo người thực hiện (không phân biệt hoa thường - regex ignore-case, literal-safe)
        if (!ValidationUtils.isNullOrEmpty(filter.getUserId())) {
            String escaped = Pattern.quote(filter.getUserId().trim());
            conditions.add(Criteria.where(FIELD_USER_ID).regex(escaped, "i"));
        }

        // Lọc theo id bản ghi bị thay đổi
        if (!ValidationUtils.isNullOrEmpty(filter.getRowId())) {
            conditions.add(Criteria.where(FIELD_ROW_ID).is(filter.getRowId().trim()));
        }

        // Lọc theo khoảng thời gian thao tác
        Criteria dateCriteria = buildDateRangeCriteria(filter);
        if (dateCriteria != null) {
            conditions.add(dateCriteria);
        }

        if (conditions.isEmpty()) {
            return criteria;
        }
        return new Criteria().andOperator(conditions.toArray(new Criteria[0]));
    }

    /**
     * Dựng điều kiện khoảng thời gian actionDate (from/to) - trả null khi không lọc theo ngày.
     */
    private Criteria buildDateRangeCriteria(AuditLogFilterRequest filter) {
        boolean hasFrom = filter.getFromDate() != null;
        boolean hasTo = filter.getToDate() != null;
        if (!hasFrom && !hasTo) {
            return null;
        }

        Criteria dateCriteria = Criteria.where(FIELD_ACTION_DATE);
        if (hasFrom) {
            dateCriteria = dateCriteria.gte(filter.getFromDate());
        }
        if (hasTo) {
            dateCriteria = dateCriteria.lte(filter.getToDate());
        }
        return dateCriteria;
    }

    /**
     * Map {@link TableLog} sang response một dòng danh sách.
     */
    private AuditLogRes toAuditLogRes(TableLog tableLog) {
        return AuditLogRes.builder()
                .id(tableLog.getId())
                .moduleLogId(tableLog.getModuleLogId())
                .appCode(tableLog.getAppCode())
                .tableName(tableLog.getTableName())
                .rowId(tableLog.getRowId())
                .actionType(tableLog.getActionType())
                .userId(tableLog.getUserId())
                .actionDate(tableLog.getActionDate())
                .build();
    }

    /**
     * Map {@link ColumnLog} sang response diff một cột (Rule 4: null giữ nguyên, FE render '—').
     */
    private ColumnDiffRes toColumnDiffRes(ColumnLog columnLog) {
        return ColumnDiffRes.builder()
                .columnName(columnLog.getColumnName())
                .oldValue(columnLog.getOldValue())
                .newValue(columnLog.getNewValue())
                .build();
    }
}
