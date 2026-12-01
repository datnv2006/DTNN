package com.fis.inventory.service.impl;

import com.fis.common.model.request.SearchRequest;
import com.fis.common.model.response.PageableResponse;
import com.fis.core.helper.MessageHelper;
import com.fis.core.util.CoreUtils;
import com.fis.inventory.dto.MinistryImportDto;
import com.fis.inventory.dto.MinistryImportResultDto;
import com.fis.inventory.entity.StockMovement;
import com.fis.inventory.model.request.MinistryImportFilterRequest;
import com.fis.inventory.model.request.MinistryImportRequest;
import com.fis.inventory.repository.StockMovementRepository;
import com.fis.inventory.service.MinistryImportService;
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
 * Nhập hàng từ các Bộ/Ngành (md Bo_nganh/1-nhap-hang-bo-nganh.md): mỗi bản ghi là một phiếu IMPORT trong sổ kho chung.
 *
 * <p>Không kế thừa {@code BaseServiceImpl}: lớp đó phơi CRUD tổng quát ({@code save}, {@code deleteById}…) lên
 * STOCK_MOVEMENT, mà bản ghi sổ kho chỉ được thay đổi qua {@link StockLedgerService} để tồn và lô luôn khớp.</p>
 */
@Slf4j
@Service
@Transactional
@RequiredArgsConstructor
public class MinistryImportServiceImpl implements MinistryImportService {

    private static final MinistryDirection DIRECTION = MinistryDirection.IMPORT;

    private final StockMovementRepository movementRepository;
    private final StockLedgerService ledger;
    private final MinistryScopeHelper scope;
    private final MinistryMovementQuery query;
    private final MinistryMovementWriter writer;
    private final MinistryRecordValidator validator;
    private final MinistryImportAssembler assembler;
    private final MinistryAttachments attachments;
    private final MinistryExcelHelper excel;
    private final MinistryFileProcessor fileProcessor;
    private final PlatformTransactionManager transactionManager;
    private final MessageHelper messageHelper;

    @Override
    @Transactional(readOnly = true)
    public PageableResponse<MinistryImportDto> search(SearchRequest<MinistryImportFilterRequest> request) {
        MinistryImportFilterRequest filter = request.getFilter() != null ? request.getFilter()
                : new MinistryImportFilterRequest();
        log.info("Tìm nhập hàng Bộ/Ngành: bộ={}, từ khóa={}", MinistryMovementQuery.logSafe(filter.getMinistryCode()), MinistryMovementQuery.logSafe(filter.getKeyword()));
        Page<StockMovement> page = movementRepository.findAll(spec(filter), query.pageable(request));
        return PageableResponse.<MinistryImportDto>builder()
                .content(assembler.toDtos(page.getContent()))
                .pageNumber(page.getNumber()).pageSize(page.getSize()).totalPages(page.getTotalPages())
                .totalElements(page.getTotalElements()).numberOfElements(page.getNumberOfElements()).build();
    }

    @Override
    @Transactional(readOnly = true)
    public MinistryImportDto getById(Long id) {
        return toDetail(scope.loadMovement(id, DIRECTION));
    }

    @Override
    public MinistryImportDto create(MinistryImportRequest request) {
        log.info("Bắt đầu tạo nhập hàng Bộ/Ngành");
        try {
            MinistryRecord rec = checked(request);
            Map<Long, String> files = attachments.validate(request.getFiles(), DIRECTION, null);
            StockMovement mv = writer.post(rec, DIRECTION);
            attachments.sync(DIRECTION, mv.getMovementId(), files);
            log.info("Tạo nhập hàng Bộ/Ngành thành công: movementId={}", mv.getMovementId());
            return toDetail(mv);
        } catch (RuntimeException e) {
            log.error("Lỗi khi tạo nhập hàng Bộ/Ngành: {}", e.getMessage(), e);
            throw e;
        }
    }

    /** Sửa giữ nguyên MOVEMENT_ID, Ngày tạo, Người tạo: hoàn tác tác động cũ rồi ghi lại lên cùng dòng. */
    @Override
    public MinistryImportDto update(Long id, MinistryImportRequest request) {
        log.info("Bắt đầu sửa nhập hàng Bộ/Ngành: movementId={}", id);
        try {
            StockMovement old = scope.loadMovementForUpdate(id, DIRECTION);
            validator.assertEditable(old, DIRECTION, false);
            MinistryRecord rec = checked(request);
            Map<Long, String> files = attachments.validate(request.getFiles(), DIRECTION, id);
            StockMovement mv = writer.replace(old, rec, DIRECTION);
            attachments.sync(DIRECTION, id, files);
            log.info("Sửa nhập hàng Bộ/Ngành thành công: movementId={}", id);
            return toDetail(mv);
        } catch (RuntimeException e) {
            log.error("Lỗi khi sửa nhập hàng Bộ/Ngành {}: {}", id, e.getMessage(), e);
            throw e;
        }
    }

    /** Xóa cứng (BA 26/10): hoàn tác tồn/lô, xóa dòng sổ kho và File đính kèm. */
    @Override
    public void delete(Long id) {
        log.info("Bắt đầu xóa nhập hàng Bộ/Ngành: movementId={}", id);
        try {
            StockMovement mv = scope.loadMovementForUpdate(id, DIRECTION);
            validator.assertEditable(mv, DIRECTION, true);
            ledger.delete(id, CoreUtils.getUsername());
            attachments.deleteAll(DIRECTION, id);
            log.info("Xóa nhập hàng Bộ/Ngành thành công: movementId={}", id);
        } catch (RuntimeException e) {
            log.error("Lỗi khi xóa nhập hàng Bộ/Ngành {}: {}", id, e.getMessage(), e);
            throw e;
        }
    }

    @Override
    @Transactional(readOnly = true)
    public byte[] export(MinistryImportFilterRequest filter) {
        MinistryImportFilterRequest f = filter == null ? new MinistryImportFilterRequest() : filter;
        Specification<StockMovement> spec = spec(f);
        query.assertExportSize(movementRepository.count(spec));
        List<StockMovement> all = movementRepository.findAll(spec, query.sort(null));
        log.info("Xuất Excel nhập hàng Bộ/Ngành: {} dòng", all.size());
        return excel.exportList(DIRECTION, assembler.toDtos(all).stream().map(MinistryExcelHelper.ListRow::of).toList());
    }

    @Override
    @Transactional(readOnly = true)
    public byte[] template() {
        return excel.template(DIRECTION);
    }

    @Override
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public MinistryImportResultDto importFile(MultipartFile file) {
        log.info("Bắt đầu nhập hàng Bộ/Ngành từ file");
        TransactionTemplate perRow = new TransactionTemplate(transactionManager);
        MinistryFileProcessor.Outcome outcome = fileProcessor.process(file, DIRECTION,
                rec -> perRow.executeWithoutResult(status -> writer.post(rec, DIRECTION)));
        return MinistryImportResultDto.builder().total(outcome.total()).imported(outcome.success())
                .failed(outcome.failed()).fileName(MinistryImportResultDto.RESULT_FILE_NAME)
                .errorFileBase64(outcome.errorFileBase64()).build();
    }

    private MinistryRecord checked(MinistryImportRequest request) {
        if (request == null) {
            throw new ValidationException(messageHelper.getMessage("ministry.body.missing"));
        }
        MinistryRecord rec = MinistryRecord.of(request);
        validator.validate(rec, DIRECTION);
        return rec;
    }

    private MinistryImportDto toDetail(StockMovement mv) {
        MinistryImportDto dto = assembler.toDtos(List.of(mv)).get(0);
        dto.setFiles(attachments.load(DIRECTION, mv.getMovementId()));
        return dto;
    }

    private Specification<StockMovement> spec(MinistryImportFilterRequest f) {
        return query.build(new MinistryMovementQuery.Criteria(DIRECTION, f.getMinistryCode(), f.getGoodsCategoryId(),
                f.getGoodsId(), f.getWarehouseId(), f.getMethod(), f.getImportDateFrom(), f.getImportDateTo(),
                f.getKeyword()));
    }
}
