package com.fis.inventory.service.impl;

import com.fis.common.constants.ZoneIdConstants;
import com.fis.inventory.constants.PreservationCodes;
import com.fis.common.util.ValidationUtils;
import com.fis.core.helper.MessageHelper;
import com.fis.core.util.CoreUtils;
import com.fis.inventory.dto.PreservationCriteriaOptionDto;
import com.fis.inventory.dto.PreservationLogDto;
import com.fis.inventory.dto.PreservationLogItemDto;
import com.fis.inventory.entity.DocSignature;
import com.fis.inventory.entity.PreservationBook;
import com.fis.inventory.entity.PreservationLog;
import com.fis.inventory.entity.PreservationLogItem;
import com.fis.inventory.model.mapper.PreservationBookMapper;
import com.fis.inventory.model.request.PreservationIncidentRequest;
import com.fis.inventory.repository.DocSignatureRepository;
import com.fis.inventory.repository.PreservationBookRepository;
import com.fis.inventory.repository.PreservationLogItemRepository;
import com.fis.inventory.repository.PreservationLogRepository;
import com.fis.inventory.service.PreservationLogService;
import jakarta.validation.ValidationException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.CollectionUtils;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/** Ghi chép bảo quản của Sổ theo dõi bảo quản: thông tin chung + kết quả từng chỉ tiêu. */
@Slf4j
@Service
@Transactional
@RequiredArgsConstructor
public class PreservationLogServiceImpl implements PreservationLogService {

    private static final String STATUS_DRAFT = "DuThao";
    private static final String STATUS_APPROVED = "DaDuyet";

    /**
     * "Đột xuất": kiểm tra ngoài kỳ, danh mục chỉ tiêu không khai mã này → nạp tất cả chỉ tiêu của loại hàng. Mã
     * STORAGE_CHECK theo sheet BA: 0 Hàng ngày · 1 tuần · 2 tháng · 3 quý · 4 năm · 5 Đột xuất; mã cũ NGAY/TUAN/THANG/
     * QUY/NAM/DOT_XUAT vẫn nhận (đọc), chỉ ghi mã mới.
     */
    static final String CHECK_TYPE_ADHOC = PreservationCodes.CheckType.ADHOC;
    private static final Set<String> CHECK_TYPES = Set.of("0", "1", "2", "3", "4", CHECK_TYPE_ADHOC);
    /** Mã giả khi không lọc theo Loại kiểm tra — danh sách IN của native query không được rỗng. */
    private static final String NO_CHECK_TYPE = "-";

    /** Khóa giả cho tham số id rỗng: native query không nhận tham số số NULL (Oracle báo lệch kiểu). */
    private static final long NO_ID = -1L;

    /** Chữ ký từng dòng nhật ký nằm ở bảng dùng chung DOC_SIGNATURE (anh Hà 05/10). */
    static final String SIGN_OWNER_TABLE = "PRESERVATION_LOG";
    /** Người ký dòng nhật ký là người thực hiện kiểm tra — 1 vai duy nhất, UK theo vai nên ký lại bị chặn. */
    static final String SIGN_ROLE_PERFORMER = "PERFORMER";

    /** Trạng thái dòng nhật ký (So-bao-quan.md 12/10): chỉ 2 giá trị — ký số = lưu = Đã duyệt; hủy có lý do = Đã hủy. */
    static final String LOG_ROW_APPROVED = "DA_DUYET";
    static final String LOG_ROW_CANCELLED = "DA_HUY";
    static final int CANCEL_REASON_MAX = 1000;

    /** Xử lý sự cố (So-bao-quan.md 21/10): Phạm vi xử lý · Hình thức trình (chỉ khi Ngoài thẩm quyền) — khớp CHECK của DB. */
    static final String INCIDENT_IN_AUTHORITY = PreservationCodes.IncidentScope.IN_AUTHORITY;
    static final String INCIDENT_OUT_AUTHORITY = PreservationCodes.IncidentScope.OUT_AUTHORITY;
    private static final Set<String> INCIDENT_SCOPES = Set.of(INCIDENT_IN_AUTHORITY, INCIDENT_OUT_AUTHORITY);
    private static final Set<String> INCIDENT_SUBMIT_FORMS = Set.of("TO_TRINH", "CONG_VAN");
    static final int INCIDENT_HANDLING_MAX = 1000;
    /** Đối tượng có sự cố của Sổ Vật tư - thiết bị (So-bao-quan.md 28/10): Hàng hóa / Phụ kiện. */
    static final String INCIDENT_TARGET_GOODS = "GOODS";
    static final String INCIDENT_TARGET_ACCESSORY = "ACCESSORY";
    private static final Set<String> INCIDENT_TARGETS = Set.of(INCIDENT_TARGET_GOODS, INCIDENT_TARGET_ACCESSORY);
    /** Cột {@code INCIDENT_ACCESSORY_NAME} dài 260 ký tự. */
    static final int INCIDENT_ACCESSORY_NAME_MAX = 260;
    /** Trạng thái xử lý của dòng có sự cố: chưa nhập kết quả = Đang xử lý, đã nhập = Đã xử lý. */
    static final String INCIDENT_PROCESSING = "DANG_XU_LY";
    static final String INCIDENT_RESOLVED = "DA_XU_LY";

    private static final int CONTENT_MAX = 500;
    private static final int REQUIREMENT_MAX = 255;

    private final PreservationBookRepository bookRepository;
    private final PreservationLogRepository logRepository;
    private final PreservationLogItemRepository itemRepository;
    private final DocSignatureRepository signatureRepository;
    private final PreservationBookMapper mapper;
    private final MessageHelper messageHelper;
    private final PreservationIncidentAttachments incidentAttachments;

    @Override
    @Transactional(readOnly = true)
    public List<PreservationLogDto> getLogs(Long bookId) {
        log.info("Lấy nhật ký bảo quản theo sổ: bookId={}", bookId);
        return toDtos(logRepository.findByBookIdOrderByLogIdAsc(bookId));
    }

    @Override
    public PreservationLogDto addLog(Long bookId, PreservationLogDto dto) {
        log.info("Thêm ghi chép bảo quản: bookId={}", bookId);
        PreservationBook book = findBookOrThrow(bookId);
        requireCanAdd(book);
        validate(dto);
        requirePin(dto.getPin());

        PreservationLog entity = mapper.toLogEntity(dto);
        entity.setLogId(null);
        // Hủy chỉ qua API Hủy ghi chép — không nhận từ FE.
        entity.setCancelReason(null);
        entity.setCancelledBy(null);
        entity.setCancelledAt(null);
        entity.setBookId(bookId);
        // Vị trí + mặt hàng của lần ghi luôn theo bìa sổ, không nhận từ FE.
        entity.setInventoryLotId(book.getInventoryLotId());
        entity.setGoodsId(book.getGoodsId());
        // Ô "Có sự cố" người dùng tick; kết quả xử lý chỉ nhập sau, qua API Lưu kết quả xử lý sự cố.
        entity.setHasIncident(Boolean.TRUE.equals(dto.getHasIncident()) ? 1 : 0);
        applySummary(entity, dto.getItems());
        entity.setCreatedAt(LocalDateTime.now(ZoneIdConstants.ASIA_HO_CHI_MINH));
        entity.setCreatedBy(CoreUtils.getUsername());
        PreservationLog saved = logRepository.save(entity);
        saveItems(saved.getLogId(), dto.getItems());
        // So-bao-quan.md 12/10: "Bắt buộc đã ký số mới cho lưu" ⇒ ký cùng giao dịch với lưu, không có dòng chưa ký.
        writeSignature(saved);

        log.info("Thêm ghi chép bảo quản thành công: bookId={}, logId={}", bookId, saved.getLogId());
        return toDtos(List.of(saved)).get(0);
    }

    @Override
    public PreservationLogDto updateLog(Long bookId, Long logId, PreservationLogDto dto) {
        log.info("Sửa ghi chép bảo quản: bookId={}, logId={}", bookId, logId);
        requireDraft(findBookOrThrow(bookId));
        PreservationLog existing = findLogOrThrow(bookId, logId);
        requireNotCancelled(existing);
        validate(dto);
        requirePin(dto.getPin());

        existing.setLogDate(dto.getLogDate());
        existing.setCheckType(dto.getCheckType()); // validate() đã quy về mã STORAGE_CHECK mới
        existing.setPerformer(dto.getPerformer());
        existing.setPerformerPosition(dto.getPerformerPosition());
        existing.setNote(dto.getNote());
        boolean hadIncident = Integer.valueOf(1).equals(existing.getHasIncident());
        existing.setHasIncident(Boolean.TRUE.equals(dto.getHasIncident()) ? 1 : 0);
        if (hadIncident && !Boolean.TRUE.equals(dto.getHasIncident())) {
            // Bỏ tick "Có sự cố" → các cột xử lý về "—" (đặc tả), gỡ luôn file đính kèm kết quả xử lý.
            clearIncident(existing);
            incidentAttachments.sync(logId, Set.of());
        }
        existing.setContent(dto.getContent());
        applySummary(existing, dto.getItems());
        existing.setUpdatedAt(LocalDateTime.now(ZoneIdConstants.ASIA_HO_CHI_MINH));
        existing.setUpdatedBy(CoreUtils.getUsername());
        PreservationLog saved = logRepository.save(existing);

        // Ghi đè cả bộ chỉ tiêu của lần ghi: đổi Loại kiểm tra là nạp lại bộ khác hẳn.
        itemRepository.deleteByLogId(logId);
        itemRepository.flush();
        saveItems(logId, dto.getItems());
        // Chữ ký là ký lên nội dung cũ — sửa nội dung thì ký lại bằng PIN gửi kèm (lưu = đã ký).
        signatureRepository.deleteByOwnerTableAndOwnerId(SIGN_OWNER_TABLE, logId);
        signatureRepository.flush();
        writeSignature(saved);

        log.info("Sửa ghi chép bảo quản thành công: logId={}", logId);
        return toDtos(List.of(saved)).get(0);
    }

    @Override
    public void deleteLog(Long bookId, Long logId) {
        log.info("Xóa ghi chép bảo quản: bookId={}, logId={}", bookId, logId);
        requireDraft(findBookOrThrow(bookId));
        PreservationLog existing = findLogOrThrow(bookId, logId);
        requireNotCancelled(existing);
        // Xóa chỉ tiêu trước: PRESERVATION_LOG_ITEM.LOG_ID không có FK cascade.
        itemRepository.deleteByLogId(logId);
        signatureRepository.deleteByOwnerTableAndOwnerId(SIGN_OWNER_TABLE, logId);
        logRepository.delete(existing);
        log.info("Xóa ghi chép bảo quản thành công: logId={}", logId);
    }

    @Override
    public PreservationLogDto signLog(Long bookId, Long logId, String pin) {
        log.info("Ký số ghi chép bảo quản: bookId={}, logId={}", bookId, logId);
        // Ký được ở mọi lúc được ghi chép (Dự thảo, hoặc Đã duyệt + Đã mở) — cùng điều kiện với Thêm.
        requireCanAdd(findBookOrThrow(bookId));
        PreservationLog entity = findLogOrThrow(bookId, logId);
        requireNotCancelled(entity);
        if (ValidationUtils.isNullOrBlank(pin)) {
            throw new ValidationException(messageHelper.getMessage("preservationBook.validation.log.sign.pinRequired"));
        }
        if (signatureRepository.existsByOwnerTableAndOwnerId(SIGN_OWNER_TABLE, logId)) {
            throw new ValidationException(messageHelper.getMessage("preservationBook.validation.log.sign.alreadySigned"));
        }
        // Đặc tả: đủ kết quả mọi chỉ tiêu mới cho ký. Lúc lưu đã chặn, kiểm lại vì dữ liệu cũ có thể thiếu.
        List<String> missing = itemRepository.findByLogIdInOrderBySeqNoAscLogItemIdAsc(List.of(logId)).stream()
                .filter(item -> item.getIsPass() == null)
                .map(item -> Objects.toString(item.getCriteriaName(), ""))
                .toList();
        if (!missing.isEmpty()) {
            throw new ValidationException(messageHelper.getMessage(
                    "preservationBook.validation.log.item.resultRequired", String.join(", ", missing)));
        }

        writeSignature(entity);
        log.info("Ký số ghi chép bảo quản thành công: logId={}", logId);
        return toDtos(List.of(entity)).get(0);
    }

    @Override
    public PreservationLogDto cancelLog(Long bookId, Long logId, String reason) {
        log.info("Hủy ghi chép bảo quản: bookId={}, logId={}", bookId, logId);
        findBookOrThrow(bookId);
        PreservationLog entity = findLogOrThrow(bookId, logId);
        requireNotCancelled(entity);
        // So-bao-quan.md 12/10: nút Hủy bản ghi chỉ hiện khi xem ghi chép ĐÃ KÝ SỐ và chưa hủy.
        if (!signatureRepository.existsByOwnerTableAndOwnerId(SIGN_OWNER_TABLE, logId)) {
            throw new ValidationException(messageHelper.getMessage("preservationBook.validation.log.cancel.notSigned"));
        }
        String trimmed = reason == null ? "" : reason.trim();
        if (trimmed.isEmpty()) {
            throw new ValidationException(messageHelper.getMessage("preservationBook.validation.log.cancel.reasonRequired"));
        }
        if (trimmed.length() > CANCEL_REASON_MAX) {
            throw new ValidationException(messageHelper.getMessage(
                    "preservationBook.validation.log.cancel.reasonTooLong", CANCEL_REASON_MAX));
        }
        LocalDateTime now = LocalDateTime.now(ZoneIdConstants.ASIA_HO_CHI_MINH);
        entity.setCancelReason(trimmed);
        entity.setCancelledBy(CoreUtils.getUsername());
        entity.setCancelledAt(now);
        entity.setUpdatedAt(now);
        entity.setUpdatedBy(CoreUtils.getUsername());
        PreservationLog saved = logRepository.save(entity);
        log.info("Hủy ghi chép bảo quản thành công: logId={}", logId);
        return toDtos(List.of(saved)).get(0);
    }

    @Override
    public PreservationLogDto saveIncident(Long bookId, Long logId, PreservationIncidentRequest request) {
        log.info("Lưu kết quả xử lý sự cố: bookId={}, logId={}", bookId, logId);
        findBookOrThrow(bookId);
        PreservationLog entity = findLogOrThrow(bookId, logId);
        // Icon "Nhập kết quả xử lý sự cố" chỉ có ở dòng có sự cố, chưa hủy (So-bao-quan.md dòng 67, 127, 201).
        requireNotCancelled(entity);
        if (!Integer.valueOf(1).equals(entity.getHasIncident())) {
            throw new ValidationException(messageHelper.getMessage("preservationBook.validation.log.incident.none"));
        }
        PreservationIncidentRequest body = request == null ? new PreservationIncidentRequest() : request;
        // Khối đầu popup (Đối tượng có sự cố / Phụ kiện / Số lượng) — chỉ Sổ Vật tư - thiết bị; kiểm TRƯỚC Phạm vi xử lý cho đúng
        // thứ tự trên màn.
        IncidentTarget target = resolveTarget(body);
        // Phạm vi xử lý: nhận cả IN_AUTHORITY/OUT_AUTHORITY (cũ), ghi 0/1 (PRO_RANGE theo sheet BA).
        String scope = PreservationCodes.IncidentScope.ALIAS.normalize(upperTrim(body.getIncidentScope()));
        if (scope == null || !INCIDENT_SCOPES.contains(scope)) {
            throw new ValidationException(messageHelper.getMessage("preservationBook.validation.log.incident.scopeRequired"));
        }
        String submitForm = null;
        if (INCIDENT_OUT_AUTHORITY.equals(scope)) {
            submitForm = upperTrim(body.getIncidentSubmitForm());
            if (submitForm == null || !INCIDENT_SUBMIT_FORMS.contains(submitForm)) {
                throw new ValidationException(messageHelper.getMessage(
                        "preservationBook.validation.log.incident.submitFormRequired"));
            }
        }
        String handling = body.getIncidentHandling() == null ? "" : body.getIncidentHandling().trim();
        if (handling.isEmpty()) {
            throw new ValidationException(messageHelper.getMessage(
                    "preservationBook.validation.log.incident.handlingRequired"));
        }
        if (handling.length() > INCIDENT_HANDLING_MAX) {
            throw new ValidationException(messageHelper.getMessage(
                    "preservationBook.validation.log.incident.handlingTooLong", INCIDENT_HANDLING_MAX));
        }
        Set<Long> documentIds = new LinkedHashSet<>(safe(body.getDocumentIds()).stream().filter(Objects::nonNull).toList());
        incidentAttachments.validate(documentIds, logId);

        LocalDateTime now = LocalDateTime.now(ZoneIdConstants.ASIA_HO_CHI_MINH);
        entity.setIncidentTarget(target.target());
        entity.setIncidentAccessoryId(target.accessoryId());
        entity.setIncidentAccessoryName(target.accessoryName());
        entity.setIncidentQty(target.qty());
        entity.setIncidentScope(scope);
        entity.setIncidentSubmitForm(submitForm);
        entity.setIncidentHandling(handling);
        entity.setIncidentResolvedAt(now);
        entity.setIncidentResolvedBy(CoreUtils.getUsername());
        entity.setUpdatedAt(now);
        entity.setUpdatedBy(CoreUtils.getUsername());
        PreservationLog saved = logRepository.save(entity);
        logRepository.flush();
        incidentAttachments.sync(logId, documentIds);
        log.info("Lưu kết quả xử lý sự cố thành công: logId={}, scope={}, files={}", logId, scope, documentIds.size());
        return toDtos(List.of(saved)).get(0);
    }

    @Override
    @Transactional(readOnly = true)
    public List<PreservationCriteriaOptionDto> getCriteria(Long goodsCategoryId, Long goodsId, String checkType) {
        String type = ValidationUtils.isNullOrBlank(checkType)
                || PreservationCodes.CheckType.ALIAS.is(checkType, CHECK_TYPE_ADHOC)
                ? null
                : PreservationCodes.CheckType.ALIAS.normalize(checkType);
        // Chỉ tiêu có thể còn lưu mã cũ (NGAY…) tới khi dữ liệu chuyển sang mã mới ⇒ lọc theo cả hai.
        List<String> checkTypes = type == null ? List.of(NO_CHECK_TYPE) : PreservationCodes.CheckType.ALIAS.codesOf(type);
        log.info("Nạp chỉ tiêu sổ bảo quản: goodsCategoryId={}, goodsId={}, checkType={}",
                goodsCategoryId, goodsId, type);
        List<Object[]> rows = logRepository.findApplicableCriteria(
                goodsCategoryId == null ? NO_ID : goodsCategoryId, goodsId == null ? NO_ID : goodsId, type, checkTypes);

        Map<Long, PreservationCriteriaOptionDto> byId = new LinkedHashMap<>();
        for (Object[] row : rows) {
            Long id = toLong(row[0]);
            byId.put(id, PreservationCriteriaOptionDto.builder()
                    .criteriaId(id)
                    .criteriaCode(toText(row[1]))
                    .criteriaName(toText(row[2]))
                    .dataType(toText(row[3]))
                    .measureUnit(toText(row[4]))
                    .checkType(toText(row[5]))
                    .indicatorType(toText(row[6]))
                    .requirement(toText(row[7]))
                    .values(new ArrayList<>())
                    .build());
        }
        if (!byId.isEmpty()) {
            for (Object[] value : logRepository.findCriteriaValues(byId.keySet())) {
                PreservationCriteriaOptionDto owner = byId.get(toLong(value[0]));
                if (owner != null) {
                    owner.getValues().add(new PreservationCriteriaOptionDto.ValueOption(
                            toText(value[1]), toText(value[2])));
                }
            }
        }
        return new ArrayList<>(byId.values());
    }

    // ───────────────────────────── nội bộ ─────────────────────────────

    /**
     * Chỉ thêm ghi chép khi bìa Đã duyệt VÀ sổ Đã mở — So-bao-quan.md: "Chỉ thêm ghi chép sau khi bìa sổ được duyệt
     * (Trạng thái sổ = Đã mở)"; bìa Dự thảo không còn thêm được (bug tester 26/10). Sổ Đã đóng / chưa duyệt → chặn với
     * đúng câu của đặc tả. Phải chặn ở backend: ẩn nút trên UI không ngăn được request gọi thẳng vào endpoint.
     */
    private void requireCanAdd(PreservationBook book) {
        String logStatus = PreservationBookServiceImpl.effectiveLogStatus(book.getLogStatus(), book.getApprovalStatus());
        if (PreservationBookServiceImpl.LOG_STATUS_CLOSED.equals(logStatus)) {
            throw new ValidationException(messageHelper.getMessage("preservationBook.validation.log.bookClosed"));
        }
        boolean approvedOpen = STATUS_APPROVED.equals(book.getApprovalStatus())
                && PreservationBookServiceImpl.LOG_STATUS_OPEN.equals(logStatus);
        if (!approvedOpen) {
            throw new ValidationException(messageHelper.getMessage("preservationBook.validation.log.bookNotOpen"));
        }
    }

    private void requirePin(String pin) {
        if (ValidationUtils.isNullOrBlank(pin)) {
            throw new ValidationException(messageHelper.getMessage("preservationBook.validation.log.sign.required"));
        }
    }

    /** Dòng Đã hủy chỉ còn Xem (So-bao-quan.md 12/10). */
    private void requireNotCancelled(PreservationLog entity) {
        if (entity.getCancelledAt() != null) {
            throw new ValidationException(messageHelper.getMessage("preservationBook.validation.log.cancelled"));
        }
    }

    /** Chữ ký vai Người thực hiện của một dòng nhật ký — người ký là tài khoản đang đăng nhập. */
    private void writeSignature(PreservationLog entity) {
        String username = CoreUtils.getUsername();
        String fullName = signatureRepository.findFullName(username);
        LocalDateTime now = LocalDateTime.now(ZoneIdConstants.ASIA_HO_CHI_MINH);
        signatureRepository.save(DocSignature.builder()
                .ownerTable(SIGN_OWNER_TABLE)
                .ownerId(entity.getLogId())
                .signRole(SIGN_ROLE_PERFORMER)
                .signOrder(1)
                .signSide("INTERNAL")
                .signResult("SIGNED")
                .signerName(ValidationUtils.isNullOrBlank(fullName) ? username : fullName)
                .position(entity.getPerformerPosition())
                .signedAt(now)
                .createdBy(username)
                .createdAt(now)
                .build());
    }

    private void requireDraft(PreservationBook book) {
        if (!STATUS_DRAFT.equals(book.getApprovalStatus())) {
            throw new ValidationException(messageHelper.getMessage("preservationBook.validation.log.editNotDraft"));
        }
    }

    /** Đặc tả: bắt buộc Loại kiểm tra + Ngày kiểm tra + Người thực hiện; mỗi chỉ tiêu phải tích Đạt/Không đạt, Không đạt phải có lý do. */
    private void validate(PreservationLogDto dto) {
        if (dto == null || ValidationUtils.isNullOrBlank(dto.getCheckType())
                || !CHECK_TYPES.contains(PreservationCodes.CheckType.ALIAS.normalize(dto.getCheckType()))) {
            throw new ValidationException(messageHelper.getMessage("preservationBook.validation.log.checkType.required"));
        }
        dto.setCheckType(PreservationCodes.CheckType.ALIAS.normalize(dto.getCheckType()));
        if (dto.getLogDate() == null) {
            throw new ValidationException(messageHelper.getMessage("preservationBook.validation.log.logDate.required"));
        }
        if (ValidationUtils.isNullOrBlank(dto.getPerformer())) {
            throw new ValidationException(messageHelper.getMessage("preservationBook.validation.log.performer.required"));
        }
        List<String> missingResult = new ArrayList<>();
        List<String> missingReason = new ArrayList<>();
        for (PreservationLogItemDto item : safe(dto.getItems())) {
            String name = Objects.toString(item.getCriteriaName(), "");
            if (item.getIsPass() == null) {
                missingResult.add(name);
            } else if (item.getIsPass() == 0 && ValidationUtils.isNullOrBlank(item.getFailReason())) {
                missingReason.add(name);
            }
        }
        if (!missingResult.isEmpty()) {
            throw new ValidationException(messageHelper.getMessage(
                    "preservationBook.validation.log.item.resultRequired", String.join(", ", missingResult)));
        }
        if (!missingReason.isEmpty()) {
            throw new ValidationException(messageHelper.getMessage(
                    "preservationBook.validation.log.item.reasonRequired", String.join(", ", missingReason)));
        }
    }

    /** Tóm tắt "N/M chỉ tiêu đạt" vào RESULT; CONTENT để trống thì lấy luôn tóm tắt này. */
    private void applySummary(PreservationLog entity, List<PreservationLogItemDto> items) {
        List<PreservationLogItemDto> rows = safe(items);
        if (!rows.isEmpty()) {
            long passed = rows.stream().filter(item -> Integer.valueOf(1).equals(item.getIsPass())).count();
            entity.setResult(passed + "/" + rows.size() + " chỉ tiêu đạt");
        }
        if (ValidationUtils.isNullOrBlank(entity.getContent())) {
            entity.setContent(entity.getResult());
        }
        entity.setContent(truncate(entity.getContent(), CONTENT_MAX));
    }

    private void saveItems(Long logId, List<PreservationLogItemDto> items) {
        List<PreservationLogItem> entities = new ArrayList<>();
        int seq = 1;
        for (PreservationLogItemDto dto : safe(items)) {
            PreservationLogItem entity = mapper.toLogItemEntity(dto);
            entity.setLogItemId(null);
            entity.setLogId(logId);
            entity.setSeqNo(dto.getSeqNo() == null ? seq : dto.getSeqNo());
            entity.setRequirement(truncate(entity.getRequirement(), REQUIREMENT_MAX));
            // Đạt → không giữ lý do (đặc tả: chọn Đạt thì ô lý do khóa và tự xóa nội dung).
            if (Integer.valueOf(1).equals(entity.getIsPass())) {
                entity.setFailReason(null);
            }
            entity.setCreatedAt(LocalDateTime.now(ZoneIdConstants.ASIA_HO_CHI_MINH));
            entity.setCreatedBy(CoreUtils.getUsername());
            entities.add(entity);
            seq++;
        }
        if (!entities.isEmpty()) {
            itemRepository.saveAll(entities);
        }
    }

    /** Bơm chỉ tiêu cho cả danh sách lần ghi bằng 1 query. */
    private List<PreservationLogDto> toDtos(List<PreservationLog> logs) {
        if (CollectionUtils.isEmpty(logs)) {
            return new ArrayList<>();
        }
        Map<Long, List<PreservationLogItemDto>> itemsByLog = new LinkedHashMap<>();
        List<Long> logIds = logs.stream().map(PreservationLog::getLogId).filter(Objects::nonNull).toList();
        if (!logIds.isEmpty()) {
            for (PreservationLogItem item : itemRepository.findByLogIdInOrderBySeqNoAscLogItemIdAsc(logIds)) {
                itemsByLog.computeIfAbsent(item.getLogId(), key -> new ArrayList<>()).add(mapper.toLogItemDto(item));
            }
        }
        Map<Long, DocSignature> signatures = new HashMap<>();
        if (!logIds.isEmpty()) {
            signatureRepository.findByOwnerTableAndOwnerIdIn(SIGN_OWNER_TABLE, logIds)
                    .forEach(signature -> signatures.put(signature.getOwnerId(), signature));
        }
        List<PreservationLogDto> result = new ArrayList<>(logs.size());
        for (PreservationLog entity : logs) {
            PreservationLogDto dto = mapper.toLogDto(entity);
            dto.setItems(itemsByLog.getOrDefault(entity.getLogId(), new ArrayList<>()));
            DocSignature signature = signatures.get(entity.getLogId());
            dto.setSigned(signature != null);
            dto.setStatus(entity.getCancelledAt() != null ? LOG_ROW_CANCELLED : LOG_ROW_APPROVED);
            dto.setPin(null);
            applyIncident(dto, entity);
            if (signature != null) {
                dto.setSignerName(signature.getSignerName());
                dto.setSignedAt(signature.getSignedAt());
            }
            result.add(dto);
        }
        return result;
    }

    /** Cột Xử lý sự cố · Trạng thái xử lý · Phạm vi xử lý của bảng nhật ký + file đính kèm kết quả xử lý. */
    private void applyIncident(PreservationLogDto dto, PreservationLog entity) {
        boolean incident = Integer.valueOf(1).equals(entity.getHasIncident());
        dto.setHasIncident(incident);
        if (!incident) {
            dto.setIncidentStatus(null);
            dto.setIncidentFiles(new ArrayList<>());
            return;
        }
        dto.setIncidentStatus(entity.getIncidentResolvedAt() == null ? INCIDENT_PROCESSING : INCIDENT_RESOLVED);
        dto.setIncidentFiles(entity.getIncidentResolvedAt() == null
                ? new ArrayList<>() : incidentAttachments.load(entity.getLogId()));
    }

    private PreservationBook findBookOrThrow(Long bookId) {
        return bookRepository.findById(bookId)
                .orElseThrow(() -> new ValidationException(messageHelper.getMessage("preservationBook.notFound")));
    }

    private PreservationLog findLogOrThrow(Long bookId, Long logId) {
        return logRepository.findById(logId)
                .filter(entity -> Objects.equals(entity.getBookId(), bookId))
                .orElseThrow(() -> new ValidationException(
                        messageHelper.getMessage("preservationBook.validation.log.notFound")));
    }

    /** Khối "Đối tượng có sự cố" đã kiểm xong — mọi trường null khi sổ không gửi đối tượng (Lương thực / Muối). */
    private record IncidentTarget(String target, Long accessoryId, String accessoryName, Long qty) {
    }

    /**
     * Kiểm khối Đối tượng có sự cố của popup Nhập kết quả xử lý sự cố (So-bao-quan.md dòng 205-207): đối tượng GOODS /
     * ACCESSORY; Phụ kiện bắt buộc khi chọn Phụ kiện; Số lượng không bắt buộc nhưng đã nhập thì phải là số nguyên &gt; 0.
     * Không gửi {@code incidentTarget} ⇒ sổ không có khối này, lưu null cả 4 cột.
     */
    private IncidentTarget resolveTarget(PreservationIncidentRequest body) {
        String target = upperTrim(body.getIncidentTarget());
        if (target == null) {
            return new IncidentTarget(null, null, null, null);
        }
        if (!INCIDENT_TARGETS.contains(target)) {
            throw new ValidationException(messageHelper.getMessage(
                    "preservationBook.validation.log.incident.targetInvalid", body.getIncidentTarget()));
        }
        boolean accessory = INCIDENT_TARGET_ACCESSORY.equals(target);
        Long accessoryId = null;
        String accessoryName = null;
        if (accessory) {
            accessoryId = body.getIncidentAccessoryId();
            if (accessoryId == null) {
                throw new ValidationException(messageHelper.getMessage(
                        "preservationBook.validation.log.incident.accessoryRequired"));
            }
            String name = body.getIncidentAccessoryName() == null ? "" : body.getIncidentAccessoryName().trim();
            accessoryName = name.isEmpty() ? null : truncate(name, INCIDENT_ACCESSORY_NAME_MAX);
        }
        Long qty = null;
        if (body.getIncidentQty() != null) {
            java.math.BigDecimal value = body.getIncidentQty();
            boolean integer = value.signum() == 0 || value.stripTrailingZeros().scale() <= 0;
            if (!integer || value.signum() <= 0 || value.compareTo(java.math.BigDecimal.valueOf(999_999_999_999L)) > 0) {
                throw new ValidationException(messageHelper.getMessage(accessory
                        ? "preservationBook.validation.log.incident.qtyInvalid.accessory"
                        : "preservationBook.validation.log.incident.qtyInvalid.goods"));
            }
            qty = value.longValueExact();
        }
        return new IncidentTarget(target, accessoryId, accessoryName, qty);
    }

    private static void clearIncident(PreservationLog entity) {
        entity.setIncidentTarget(null);
        entity.setIncidentAccessoryId(null);
        entity.setIncidentAccessoryName(null);
        entity.setIncidentQty(null);
        entity.setIncidentScope(null);
        entity.setIncidentSubmitForm(null);
        entity.setIncidentHandling(null);
        entity.setIncidentResolvedAt(null);
        entity.setIncidentResolvedBy(null);
    }

    private static String upperTrim(String value) {
        return ValidationUtils.isNullOrBlank(value) ? null : value.trim().toUpperCase();
    }

    private static <T> List<T> safe(List<T> list) {
        return list == null ? List.of() : list;
    }

    private static String truncate(String value, int max) {
        return value == null || value.length() <= max ? value : value.substring(0, max);
    }

    private static Long toLong(Object value) {
        return value instanceof Number number ? number.longValue() : null;
    }

    private static String toText(Object value) {
        return value == null ? null : value.toString();
    }
}
