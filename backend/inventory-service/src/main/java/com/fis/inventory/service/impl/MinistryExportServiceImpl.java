package com.fis.inventory.service.impl;

import com.fis.common.model.request.SearchRequest;
import com.fis.common.model.response.PageableResponse;
import com.fis.core.helper.MessageHelper;
import com.fis.core.util.CoreUtils;
import com.fis.inventory.dto.MinistryExportDto;
import com.fis.inventory.dto.MinistryExportImportResultDto;
import com.fis.inventory.entity.StockMovement;
import com.fis.inventory.model.request.MinistryExportFilterRequest;
import com.fis.inventory.model.request.MinistryExportReq;
import com.fis.inventory.repository.StockMovementRepository;
import com.fis.inventory.service.MinistryExportService;
import com.fis.inventory.service.StockLedgerService;
import jakarta.validation.ValidationException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;

/**
 * Xuất hàng từ các Bộ/Ngành (md Bo_nganh/2-xuat-hang-bo-nganh.md): mỗi bản ghi là một phiếu EXPORT trong sổ kho chung,
 * chặn cứng xuất vượt Tồn kho thực hiện (đã gồm Tồn kho ban đầu). Không kế thừa {@code BaseServiceImpl} vì cùng lý do
 * với {@link MinistryImportServiceImpl}.
 */
@Slf4j
@Service
@Transactional
@RequiredArgsConstructor
public class MinistryExportServiceImpl implements MinistryExportService {

    private static final MinistryDirection DIRECTION = MinistryDirection.EXPORT;

    private final StockMovementRepository movementRepository;
    private final StockLedgerService ledger;
    private final MinistryScopeHelper scope;
    private final MinistryMovementQuery query;
    private final MinistryMovementWriter writer;
    private final MinistryRecordValidator validator;
    private final MinistryExportAssembler assembler;
    private final MinistryAttachments attachments;
    private final MinistryExcelHelper excel;
    private final MinistryFileProcessor fileProcessor;
    private final PlatformTransactionManager transactionManager;
    private final MessageHelper messageHelper;

    @Override
    @Transactional(readOnly = true)
    public PageableResponse<MinistryExportDto> search(SearchRequest<MinistryExportFilterRequest> request) {
        MinistryExportFilterRequest filter = request.getFilter() != null ? request.getFilter()
                : new MinistryExportFilterRequest();
        log.info("Tìm xuất hàng Bộ/Ngành: bộ={}, từ khóa={}", MinistryMovementQuery.logSafe(filter.getMinistryCode()), MinistryMovementQuery.logSafe(filter.getKeyword()));
        Page<StockMovement> page = movementRepository.findAll(spec(filter), query.pageable(request));
        return PageableResponse.<MinistryExportDto>builder()
                .content(assembler.toDtos(page.getContent()))
                .pageNumber(page.getNumber()).pageSize(page.getSize()).totalPages(page.getTotalPages())
                .totalElements(page.getTotalElements()).numberOfElements(page.getNumberOfElements()).build();
    }

    @Override
    @Transactional(readOnly = true)
    public MinistryExportDto getById(Long id) {
        return toDetail(scope.loadMovement(id, DIRECTION));
    }

    @Override
    public MinistryExportDto create(MinistryExportReq req) {
        log.info("Bắt đầu tạo xuất hàng Bộ/Ngành");
        try {
            MinistryRecord rec = checked(req);
            Map<Long, String> files = attachments.validate(req.getFiles(), DIRECTION, null);
            StockMovement mv = writer.post(rec, DIRECTION);
            attachments.sync(DIRECTION, mv.getMovementId(), files);
            log.info("Tạo xuất hàng Bộ/Ngành thành công: movementId={}", mv.getMovementId());
            return toDetail(mv);
        } catch (RuntimeException e) {
            log.error("Lỗi khi tạo xuất hàng Bộ/Ngành: {}", e.getMessage(), e);
            throw e;
        }
    }

    /** Sửa giữ nguyên MOVEMENT_ID, Ngày tạo, Người tạo; tồn kiểm tra sau khi hoàn tác chính bản ghi này. */
    @Override
    public MinistryExportDto update(Long id, MinistryExportReq req) {
        log.info("Bắt đầu sửa xuất hàng Bộ/Ngành: movementId={}", id);
        try {
            StockMovement old = scope.loadMovementForUpdate(id, DIRECTION);
            validator.assertEditable(old, DIRECTION, false);
            MinistryRecord rec = checked(req);
            Map<Long, String> files = attachments.validate(req.getFiles(), DIRECTION, id);
            StockMovement mv = writer.replace(old, rec, DIRECTION);
            attachments.sync(DIRECTION, id, files);
            log.info("Sửa xuất hàng Bộ/Ngành thành công: movementId={}", id);
            return toDetail(mv);
        } catch (RuntimeException e) {
            log.error("Lỗi khi sửa xuất hàng Bộ/Ngành {}: {}", id, e.getMessage(), e);
            throw e;
        }
    }

    /** Xóa cứng (BA 26/10): hoàn kho các lô đã trừ, xóa dòng sổ kho và File đính kèm. */
    @Override
    public void delete(Long id) {
        log.info("Bắt đầu xóa xuất hàng Bộ/Ngành: movementId={}", id);
        try {
            StockMovement mv = scope.loadMovementForUpdate(id, DIRECTION);
            validator.assertEditable(mv, DIRECTION, true);
            ledger.delete(id, CoreUtils.getUsername());
            attachments.deleteAll(DIRECTION, id);
            log.info("Xóa xuất hàng Bộ/Ngành thành công: movementId={}", id);
        } catch (RuntimeException e) {
            log.error("Lỗi khi xóa xuất hàng Bộ/Ngành {}: {}", id, e.getMessage(), e);
            throw e;
        }
    }

    @Override
    @Transactional(readOnly = true)
    public byte[] export(MinistryExportFilterRequest filter) {
        MinistryExportFilterRequest f = filter != null ? filter : new MinistryExportFilterRequest();
        Specification<StockMovement> spec = spec(f);
        query.assertExportSize(movementRepository.count(spec));
        List<StockMovement> all = movementRepository.findAll(spec, query.sort(null));
        log.info("Xuất Excel xuất hàng Bộ/Ngành: {} dòng", all.size());
        return excel.exportList(DIRECTION, assembler.toDtos(all).stream().map(MinistryExcelHelper.ListRow::of).toList());
    }

    @Override
    @Transactional(readOnly = true)
    public byte[] template() {
        return excel.template(DIRECTION);
    }

    @Override
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public MinistryExportImportResultDto importFile(MultipartFile file) {
        log.info("Bắt đầu nhập xuất hàng Bộ/Ngành từ file");
        TransactionTemplate perRow = new TransactionTemplate(transactionManager);
        MinistryFileProcessor.Outcome outcome = fileProcessor.process(file, DIRECTION,
                rec -> perRow.executeWithoutResult(status -> writer.post(rec, DIRECTION)));
        return MinistryExportImportResultDto.builder().total(outcome.total()).success(outcome.success())
                .failed(outcome.failed()).fileName(MinistryExportImportResultDto.RESULT_FILE_NAME)
                .resultFileName(MinistryExportImportResultDto.RESULT_FILE_NAME)
                .resultFileBase64(outcome.errorFileBase64()).build();
    }

    private MinistryRecord checked(MinistryExportReq req) {
        if (req == null) {
            throw new ValidationException(messageHelper.getMessage("ministry.body.missing"));
        }
        MinistryRecord rec = MinistryRecord.of(req);
        validator.validate(rec, DIRECTION);
        return rec;
    }

    private MinistryExportDto toDetail(StockMovement mv) {
        MinistryExportDto dto = assembler.toDtos(List.of(mv)).get(0);
        dto.setFiles(attachments.load(DIRECTION, mv.getMovementId()));
        return dto;
    }

    private Specification<StockMovement> spec(MinistryExportFilterRequest f) {
        return query.build(new MinistryMovementQuery.Criteria(DIRECTION, f.getMinistryCode(), f.getGoodsCategoryId(),
                f.getGoodsId(), f.getWarehouseId(), f.getMethod(), f.getDateFrom(), f.getDateTo(), f.getKeyword()));
    }
}
