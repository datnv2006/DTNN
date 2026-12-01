package com.fis.configengine.service.impl;

import com.fis.common.util.ValidationUtils;
import com.fis.configengine.constants.AppConstants;
import com.fis.configengine.dto.DocHeaderDto;
import com.fis.configengine.dto.DocTypeConfigDto;
import com.fis.configengine.entity.DocHeader;
import com.fis.configengine.entity.DocTypeListCol;
import com.fis.configengine.model.mapper.DocHeaderMapper;
import com.fis.configengine.model.request.DocHeaderFilterRequest;
import com.fis.configengine.repository.DocHeaderRepository;
import com.fis.configengine.repository.DocTypeListColRepository;
import com.fis.configengine.service.DocTypeConfigService;
import com.fis.configengine.service.DocTypePolicyService;
import com.fis.configengine.service.quality.QualityDocumentService;
import com.fis.configengine.specification.DocHeaderSpecification;
import com.fis.core.helper.MessageHelper;
import jakarta.persistence.EntityManager;
import jakarta.validation.ValidationException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;

import java.util.*;

/**
 * Xuất danh sách biên bản ra Excel + gắn nhãn / Ngày xử lý cho dòng danh sách — tách khỏi {@link DocHeaderServiceImpl}.
 * Điều kiện lọc do {@link DocHeaderServiceImpl} dựng (chung với tìm kiếm) rồi truyền vào {@link #export}.
 * Không tiêm ngược {@link DocHeaderServiceImpl}.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DocHeaderExportService {

    private static final String FIELD_APPROVAL_STATUS = "APPROVAL_STATUS";
    private static final String DOC_HEADER_ID = "docHeaderId";

    /** Một trang tính Excel chứa tối đa 1.048.576 dòng, trừ 1 dòng tiêu đề — "Xuất danh sách" quá thì bắt lọc thêm. */
    private static final long EXPORT_MAX_ROWS = 1_048_575L;

    /** Số dòng đọc từ DB mỗi lượt khi xuất danh sách — bộ nhớ chỉ tăng theo cỡ lô, không theo tổng số dòng. */
    private static final int EXPORT_BATCH_SIZE = 1_000;

    /** Duyệt theo khoá giảm dần: lô sau luôn tiếp ngay sau lô trước, không trùng và không sót dòng. */
    private static final Sort EXPORT_ORDER = Sort.by(Sort.Direction.DESC, DOC_HEADER_ID);

    private final DocHeaderRepository repo;
    private final MessageHelper messageHelper;
    private final DocWorkflowSupport workflow;
    private final DocTypeConfigService docTypeConfigService;
    private final DocTypePolicyService docTypePolicyService;
    private final DocHeaderMapper docHeaderMapper;
    private final DocExecutionStatusService executionStatus;
    private final EntityManager entityManager;
    private final DocHeaderExcelHelper excelHelper;
    private final DocTypeListColRepository listColRepository;
    private final DocOptionLabelResolver optionLabelResolver;
    private final DocProcessedDateResolver processedDates;
    private final QualityDocumentService qualityDocuments;

    /**
     * Tên của các cột ô chọn trên danh sách (Chi cục · Điểm kho · Kho · Ngăn/Lô… đang lưu ID): một phiên tra nhãn cho cả trang,
     * chỉ các cột danh sách đang hiện. Không tra được thì không gắn tên, lưới hiện giá trị gốc như trước.
     */
    void applyListLabels(List<DocHeaderDto> rows, String docTypeCode) {
        if (optionLabelResolver == null || ValidationUtils.isBlank(docTypeCode) || rows.isEmpty()) {
            return;
        }
        applyListLabels(optionLabelResolver.open(docTypeCode), listColRepository.findActiveByDocTypeCode(docTypeCode), rows);
    }

    static void applyListLabels(DocOptionLabelResolver.Session labels, List<DocTypeListCol> columns, List<DocHeaderDto> rows) {
        List<String> keys = columns.stream()
                .filter(c -> !Integer.valueOf(0).equals(c.getIsDefault()))
                .map(DocTypeListCol::getFieldKey)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        // Mỗi (cột, ô cha) khác nhau của cả trang tra song song một lần — vòng dưới chỉ đọc đệm của phiên
        labels.prefetchListLabels(keys, rows.stream()
                .map(r -> r.getAttrs() == null ? Map.<String, String>of() : r.getAttrs()).toList());
        for (DocHeaderDto row : rows) {
            Map<String, String> attrs = row.getAttrs() == null ? Map.of() : row.getAttrs();
            Map<String, String> named = new HashMap<>();
            for (String key : keys) {
                String raw = attrs.get(key);
                String label = raw == null || raw.isBlank() ? null : labels.listLabel(key, raw, attrs);
                if (label != null && !label.isBlank() && !label.equals(raw)) {
                    named.put(key, label);
                }
            }
            row.setAttrLabels(named);
        }
    }

    private DocOptionLabelResolver.Session openLabelSession(String docTypeCode) {
        return optionLabelResolver == null || ValidationUtils.isBlank(docTypeCode) ? null
                : optionLabelResolver.open(docTypeCode);
    }

    /** Mỗi (cột, tham số nguồn) khác nhau của cả lô tra song song một lần — ghi ô chỉ đọc đệm của phiên. */
    private static void prefetchLabels(DocOptionLabelResolver.Session labelSession, List<String> labelKeys,
                                       List<DocHeaderDto> rows) {
        if (labelSession == null) {
            return;
        }
        labelSession.prefetchLabels(labelKeys, rows.stream()
                .map(r -> r.getAttrs() == null ? Map.<String, String>of() : r.getAttrs()).toList());
    }

    byte[] export(DocHeaderFilterRequest filter, Specification<DocHeader> specification) {
        long total = repo.count(specification);
        if (total > EXPORT_MAX_ROWS) {
            throw new ValidationException(messageHelper.getMessage("businessMinutes.export.tooManyRows", EXPORT_MAX_ROWS));
        }

        // Tên loại chứng từ tra theo từng mã khác nhau, không tra lại cho từng dòng.
        Map<String, String> docTypeNames = new HashMap<>();
        Map<String, String> listContext = DocListSearchResolver.listContext(filter.getDirection(), filter.getMethod(), filter.getProcessKey());
        var exportPolicy = exportPolicy(filter.getDocTypeCode(), listContext);
        var labelSession = openLabelSession(filter.getDocTypeCode());
        List<DocHeaderExcelHelper.ExportColumn> columns =
                exportColumns(filter.getDocTypeCode(), filter.getDirection(), listContext, exportPolicy);
        List<String> labelKeys = columns.stream().map(DocHeaderExcelHelper.ExportColumn::fieldKey)
                .filter(Objects::nonNull).distinct().toList();
        try (DocHeaderExcelHelper.Export export = excelHelper.start(
                code -> docTypeNames.computeIfAbsent(code, docTypeConfigService::displayName),
                columns,
                exportLabeler(labelSession, exportPolicy))) {
            Long lastId = null;
            long written = 0;
            int batchSize;
            do {
                Specification<DocHeader> batchSpec = lastId == null
                        ? specification
                        : specification.and(DocHeaderSpecification.idLessThan(lastId));
                List<DocHeader> batch = repo.findBy(batchSpec, q -> q.sortBy(EXPORT_ORDER).limit(EXPORT_BATCH_SIZE).all());
                batchSize = batch.size();
                if (batchSize > 0) {
                    List<DocHeaderDto> rows = exportRows(batch, filter.getDocTypeCode());
                    prefetchLabels(labelSession, labelKeys, rows);
                    export.append(rows);
                    written += batchSize;
                    lastId = batch.get(batchSize - 1).getDocHeaderId();
                    // Lô đã ghi xong: bỏ các entity khỏi persistence context, kẻo Hibernate giữ lại cả bảng.
                    entityManager.clear();
                }
            } while (batchSize == EXPORT_BATCH_SIZE);
            log.info("Xuất danh sách biên bản thành công - {} dòng", written);
            return export.finish();
        }
    }

    /** Cột lưu mã của ô chọn (AP_DOMAIN / SQL) in nhãn như lưới danh sách; một phiên tra nhãn cho cả file. */
    private DocHeaderExcelHelper.ValueLabeler exportLabeler(DocOptionLabelResolver.Session labels,
                                                            DocTypePolicyService.ExportPolicy policy) {
        if (labels == null) {
            return (key, raw, attrs) -> raw;
        }
        return new DocHeaderExcelHelper.ValueLabeler() {
            @Override
            public String label(String key, String raw, Map<String, String> attrs) {
                return labels.label(key, null, raw, attrs);
            }

            /**
             * Cột của đầu phiếu (vd Loại kiểm tra): chỉ khi ACTION_POLICY {@code exportHeaderLabels} bật (mặc định tắt = giá trị thô như cũ).
             * Cùng luật danh sách ({@code applyListLabels} → {@code listLabel}: chỉ ô chọn / khoá tra mã, nguồn SQL chạy không phân quyền,
             * tham số chỉ là ô cha) nên không lệch với lưới; mỗi (khoá, ô cha) chỉ tra một lần cho cả file nhờ cache của phiên.
             * Cột {@code listPlainValueKeys} hiện nguyên giá trị.
             */
            @Override
            public String labelHeaderValue(String key, String raw, Map<String, String> attrs) {
                if (!policy.headerLabels() || key == null || policy.plainKeys().contains(key.trim().toUpperCase(Locale.ROOT))) {
                    return raw;
                }
                return labels.listLabel(key, raw, attrs);
            }
        };
    }

    /** Một lô biên bản → dòng xuất: thuộc tính DOC_ATTR, cột chất lượng (trừ phiếu kiểm nghiệm), trạng thái thực hiện. */
    private List<DocHeaderDto> exportRows(List<DocHeader> batch, String docTypeCode) {
        List<Long> ids = batch.stream().map(DocHeader::getDocHeaderId).toList();
        Map<Long, Map<String, String>> attrs = workflow.getAttrsByDocHeaderIds(ids);
        var qualityConfig = ValidationUtils.isBlank(docTypeCode) ? null : docTypeConfigService.fetch(docTypeCode);
        var quality = qualityDocuments == null ? null : qualityDocuments.policy(qualityConfig);
        boolean qualityCols = quality != null && !quality.lab();
        Map<Long, Map<String, List<Map<String, String>>>> qualityGrids = qualityCols
                ? workflow.getGridAttrsByDocHeaderIds(ids)
                : Map.of();
        // Trạng thái thực hiện của cả lô trong một lượt đệm (như statusOf từng dòng)
        Map<Long, String> statuses = executionStatus.statusesOf(batch);
        List<DocHeaderDto> rows = batch.stream().map(header -> {
            DocHeaderDto dto = docHeaderMapper.toDto(header);
            dto.setAttrs(attrs.getOrDefault(header.getDocHeaderId(), Map.of()));
            if (qualityCols) {
                dto.setAttrs(qualityDocuments.exportAttrs(qualityConfig, dto.getAttrs(),
                        qualityGrids.getOrDefault(header.getDocHeaderId(), Map.of())));
            }
            dto.setExecutionStatus(statuses.get(header.getDocHeaderId()));
            return dto;
        }).toList();
        withProcessedDates(rows, batch);
        return rows;
    }

    /** Gắn Ngày xử lý ({@link DocProcessedDateResolver#FIELD_KEY}) vào {@code attrs} của từng dòng — một lượt cho cả trang/lô. */
    void withProcessedDates(List<DocHeaderDto> rows, List<DocHeader> entities) {
        if (processedDates == null || rows.isEmpty()) {
            return;
        }
        Map<Long, java.time.LocalDate> dates = processedDates.resolve(entities);
        rows.forEach(dto -> dto.setAttrs(DocProcessedDateResolver.withProcessedDate(dto.getAttrs(),
                dates.get(dto.getDocHeaderId()))));
    }

    /** Hành vi xuất theo ACTION_POLICY của loại chứng từ; chưa khai / lỗi cấu hình / không có service ⇒ tắt hết (đầu ra như cũ). */
    private DocTypePolicyService.ExportPolicy exportPolicy(String docTypeCode, Map<String, String> listContext) {
        if (docTypePolicyService == null || ValidationUtils.isBlank(docTypeCode)) {
            return DocTypePolicyService.ExportPolicy.OFF;
        }
        return docTypePolicyService.exportPolicy(docTypeConfigService.fetch(docTypeCode), listContext);
    }

    /**
     * Cột ghi ô số khi loại chứng từ bật {@code exportNumericCells} VÀ trường khai DATA_TYPE = NUMBER (tra DOC_FIELD_KEY).
     * Tắt ⇒ mọi cột ghi chữ như trước.
     */
    private static boolean isNumberField(DocTypeConfigDto config, String fieldKey, DocTypePolicyService.ExportPolicy policy) {
        var types = config.getDataTypeByFieldKey();
        return policy.numericCells() && types != null && fieldKey != null && "NUMBER".equalsIgnoreCase(types.get(fieldKey));
    }

    /**
     * Ô số KHÔNG phân cách nghìn: cột khai {@code listPlainValueKeys}, hoặc khoá mang dạng định danh theo quy ước đặt tên chung
     * ({@code *_ID} · {@code *_YEAR} · {@code *_NO}: năm kế hoạch, ID, số thứ tự) — "2026" không được thành "2,026". Còn lại (khối lượng, giá trị…) có nghìn.
     */
    private static boolean isPlainNumberField(String fieldKey, DocTypePolicyService.ExportPolicy policy) {
        if (fieldKey == null) return false;
        String key = fieldKey.trim().toUpperCase(Locale.ROOT);
        return policy.plainKeys().contains(key) || key.endsWith("_ID") || key.endsWith("_YEAR") || key.endsWith("_NO");
    }

    /** Cột xuất bám đúng cấu hình cột mặc định của danh sách; cột thao tác không xuất. */
    private List<DocHeaderExcelHelper.ExportColumn> exportColumns(String code, String direction, Map<String, String> listContext,
                                                                  DocTypePolicyService.ExportPolicy policy) {
        if (ValidationUtils.isBlank(code)) return List.of();
        var configured = DocListSearchResolver.visibleCols(listColRepository.findActiveByDocTypeCode(code), listContext);
        if (configured.isEmpty()) return List.of();
        var config = docTypeConfigService.fetch(code);
        var quality = qualityDocuments == null ? null : qualityDocuments.policy(config);
        if(quality!=null && !quality.exportFields().isEmpty()) {
            var byKey=configured.stream().collect(java.util.stream.Collectors.toMap(c->c.getFieldKey(),c->c,(a,b)->a));
            return quality.exportFields().stream().filter(byKey::containsKey).map(key->{
                var column=byKey.get(key);
                return new DocHeaderExcelHelper.ExportColumn(FIELD_APPROVAL_STATUS.equals(key) ? "$STATUS" : key,
                        exportLabel(column, config, key), 24,
                        isNumberField(config, key, policy), isPlainNumberField(key, policy));
            }).toList();
        }
        List<DocHeaderExcelHelper.ExportColumn> columns = new ArrayList<>();
        List<DocHeaderExcelHelper.ExportColumn> afterStatus = new ArrayList<>();
        configured.stream().filter(c -> !Integer.valueOf(0).equals(c.getIsDefault()))
                .filter(c -> !Set.of(FIELD_APPROVAL_STATUS, "EXECUTION_STATUS").contains(c.getFieldKey()))
                .sorted(Comparator.comparing(c -> c.getSortOrder() == null ? 0 : c.getSortOrder()))
                .forEach(c -> {
                    var column = new DocHeaderExcelHelper.ExportColumn(c.getFieldKey(),
                            ValidationUtils.isBlank(c.getLabel()) ? config.fieldLabel(c.getFieldKey()) : c.getLabel(),
                            exportWidth(c),
                            isNumberField(config, c.getFieldKey(), policy), isPlainNumberField(c.getFieldKey(), policy));
                    placeExportColumn(column, c, direction, columns, afterStatus);
                });
        columns.add(new DocHeaderExcelHelper.ExportColumn("$STATUS", messageHelper.getMessage(
                executionStatusHeader(configured, config.getRequireApproval()) ? "businessMinutes.export.header.executionStatus"
                        : "businessMinutes.export.header.status"), 24));
        columns.addAll(afterStatus);
        return columns;
    }

    private static String exportLabel(DocTypeListCol column, DocTypeConfigDto config, String key) {
        return ValidationUtils.isBlank(column.getLabel()) ? config.fieldLabel(key) : column.getLabel();
    }

    private static int exportWidth(DocTypeListCol c) {
        return c.getWidthPx() == null ? 24 : Math.max(10, c.getWidthPx() / 7);
    }

    /**
     * Ngày xử lý: ngay sau Trạng thái, chỉ danh sách nhập hàng (quy-uoc-ql-nk.md) — cùng luật lưới FE; cột khác vào thẳng
     * danh sách chính.
     */
    private static void placeExportColumn(DocHeaderExcelHelper.ExportColumn column, DocTypeListCol c, String direction,
                                          List<DocHeaderExcelHelper.ExportColumn> columns,
                                          List<DocHeaderExcelHelper.ExportColumn> afterStatus) {
        if (!DocProcessedDateResolver.FIELD_KEY.equals(c.getFieldKey())) {
            columns.add(column);
        } else if (AppConstants.Direction.IMPORT.equals(direction)) {
            afterStatus.add(column);
        }
    }

    /**
     * Tiêu đề cột Trạng thái theo LOẠI trạng thái khai ở cột danh sách đang hiện (cùng luật FE {@code statusColumnHeader}):
     * khai {@code EXECUTION_STATUS} ⇒ Trạng thái thực hiện (các màn Quyết định — quy-uoc-ql-nk.md), khai {@code APPROVAL_STATUS}
     * ⇒ Trạng thái; không khai cột nào thì như cũ theo {@code REQUIRE_APPROVAL} (QĐ xuất gửi QLVB ký bật REQUIRE_APPROVAL=1
     * mà ô vẫn là Trạng thái thực hiện).
     */
    static boolean executionStatusHeader(List<DocTypeListCol> shown, Integer requireApproval) {
        Set<String> keys = shown.stream().filter(c -> !Integer.valueOf(0).equals(c.getIsDefault()))
                .map(c -> c.getFieldKey() == null ? "" : c.getFieldKey().trim().toUpperCase(Locale.ROOT))
                .collect(java.util.stream.Collectors.toSet());
        if (keys.contains("EXECUTION_STATUS")) {
            return true;
        }
        if (keys.contains(FIELD_APPROVAL_STATUS)) {
            return false;
        }
        return Integer.valueOf(0).equals(requireApproval);
    }
}
