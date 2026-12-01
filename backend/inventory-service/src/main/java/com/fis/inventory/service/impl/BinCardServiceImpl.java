package com.fis.inventory.service.impl;

import com.business.common.service.support.DocExecutionConfig;
import com.business.common.service.support.EquipmentGoodsCategories;
import com.fis.common.constants.ZoneIdConstants;
import com.business.common.dto.SyncContractDto;
import com.business.common.service.SyncService;
import com.fis.common.model.request.SearchRequest;
import com.fis.common.model.response.PageableResponse;
import com.fis.common.util.ValidationUtils;
import com.fis.core.helper.MessageHelper;
import com.fis.core.util.CoreUtils;
import com.fis.data.service.impl.BaseServiceImpl;
import com.fis.datapermission.context.DataScopeContext;
import com.fis.data.util.JpaOrderUtils;
import com.fis.file.document.DocumentGenerator;
import com.fis.file.document.model.DocxFillData;
import com.fis.file.service.FileStorageManager;
import com.fis.inventory.constants.AppConstants;
import com.fis.inventory.dto.BinCardBookDto;
import com.fis.inventory.dto.BinCardDto;
import com.fis.inventory.dto.BinCardLineDto;
import com.fis.inventory.dto.BinCardSummaryDto;
import com.fis.inventory.entity.DocHeader;
import com.fis.inventory.entity.DocType;
import com.fis.inventory.entity.Goods;
import com.fis.inventory.entity.StockCard;
import com.fis.inventory.entity.StockLedger;
import com.fis.inventory.entity.Warehouse;
import com.fis.inventory.model.mapper.BinCardMapper;
import com.fis.inventory.model.repo.StockQtySum;
import com.fis.inventory.model.request.BinCardFilterRequest;
import com.fis.inventory.model.request.DocSubmitRequestDto;
import com.fis.inventory.model.response.DocumentFileRes;
import com.fis.inventory.model.response.FileDownloadDto;
import com.fis.inventory.repository.DocHeaderRepository;
import com.fis.inventory.repository.DocTypeRepository;
import com.fis.inventory.repository.GoodsCategoryRepository;
import com.fis.inventory.repository.GoodsRepository;
import com.fis.inventory.repository.StockCardRepository;
import com.fis.inventory.repository.StockLedgerRepository;
import com.fis.inventory.repository.WarehouseRepository;
import com.fis.inventory.service.BinCardService;
import com.fis.inventory.service.DocNoSequenceGenerator;
import com.fis.inventory.service.DocumentService;
import com.fis.inventory.specification.BinCardSpecification;
import com.fis.inventory.specification.StockCardSpecification;
import jakarta.validation.ValidationException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.CollectionUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import static com.fis.inventory.service.impl.WarehouseTreeHelper.idAt;
import static com.fis.inventory.service.impl.WarehouseTreeHelper.nameAt;
import static com.fis.inventory.service.impl.WarehouseTreeHelper.nodeAt;

/**
 * Nghiệp vụ Thẻ kho — tài liệu `business/docs/nhap-hang/luu-kho/the-kho.md`.
 *
 * <p>Header ở STOCK_CARD (CARD_TYPE = STOCK_CARD), dòng ở STOCK_LEDGER — 2 bảng này KHÔNG đổi trong
 * đợt tái cấu trúc 2026-09-22 nên đọc/xóa/liệt kê Thẻ kho đã lập vẫn hoạt động bình thường.</p>
 *
 * <p>{@code createBinCard} (qua Tổng hợp thẻ) "áp dụng" đúng MỘT phiếu nhập/xuất đã duyệt ({@code updateBinCard} chỉ
 * ghi Diễn giải)
 * ({@code DOC_HEADER}, tra theo cặp (DIRECTION, DOC_NO)) — {@code DOC_HEADER} không còn cột
 * {@code WAREHOUSE_ID}/{@code GOODS_ID}/{@code GOODS_CATEGORY_ID}/{@code UNIT_PRICE} (đẩy xuống
 * {@code DOC_ATTR} động) và hàng hóa của phiếu nằm ở {@code DOC_GRID_ATTR} (thay {@code DOC_LINE}
 * cũ) — đọc qua {@link DocWorkflowSupport#getAttrs}/{@link DocWorkflowSupport#getGridAttrs} theo
 * field-key/grid-key ở các hằng {@code VOUCHER_*} bên dưới.</p>
 *
 * <p>Xem văn bản (mẫu S21-H): điền mẫu .docx ({@code DOC_TYPE.TEMPLATE_PATH} của {@code CT-THE-NK}) rồi đổi PDF;
 * lưu một lần lúc Gửi duyệt vào quản lý văn bản ({@code DOCUMENT_LINK OBJECT_TYPE='STOCK_CARD',
 * LINK_ROLE='GENERATED_DOCUMENT'}), từ đó Xem văn bản trả bản đã lưu. Nội dung khớp {@code bin-card-print-dialog} ở FE.</p>
 *
 * <p>Liên kết Thẻ→Phiếu chỉ cần bản sao {@code STOCK_CARD.VOUCHER_DIRECTION}/{@code VOUCHER_NO}
 * (UNIQUE (DIRECTION, DOC_NO) bên DOC_HEADER) — không cần {@code DOC_CROSS_REF}.</p>
 */
@Slf4j
@Service
@Transactional
@RequiredArgsConstructor
public class BinCardServiceImpl extends BaseServiceImpl<StockCard, Long, StockCardRepository>
        implements BinCardService {

    private static final String CARD_TYPE = "STOCK_CARD";
    private static final String DOTS = "......";
    private static final String STATUS_DRAFT = AppConstants.ApprovalStatus.DRAFT;
    /** Người cập nhật thẻ khi hệ thống tự hủy theo phiếu (nhận sự kiện Đã hủy, không có người dùng đăng nhập). */
    private static final String SYSTEM_ACTOR = "system";
    /**
     * Trạng thái thẻ "còn hiệu lực" — phiếu đã có thẻ ở các trạng thái này thì Tổng hợp thẻ không sinh thêm; thẻ
     * Từ chối / Đã hủy nhả phiếu (the-kho.md §Mục đích).
     */
    private static final List<String> LIVE_STATUSES = List.of(AppConstants.ApprovalStatus.DRAFT,
            AppConstants.ApprovalStatus.PENDING, AppConstants.ApprovalStatus.APPROVED);
    /**
     * Khoá DOC_EXECUTION_CONFIG của loại chứng từ Tổng hợp thẻ quét theo chiều — Phiếu nhập kho và Phiếu xuất kho (the-kho.md
     * §Mục đích). Phiếu xuất chỉ ghi kho tới Điểm kho (không quy về một Ngăn/Lô) bị bỏ qua kèm lý do như phiếu nhập.
     */
    private static final Map<String, String> SUMMARY_DOC_TYPE_KEYS = Map.of(
            AppConstants.Direction.IMPORT, "receipt-doc-types",
            AppConstants.Direction.EXPORT, "export-issue-doc-types");
    /** {@code lastMovementId} của {@link #stockUntil} khi chỉ lấy dòng sổ duyệt TRƯỚC mốc. */
    private static final long BEFORE_MARK = -1L;
    /** Cột STOCK_CARD.CANCEL_REASON. */
    private static final int CANCEL_REASON_MAX_LENGTH = 1000;
    /** Tiền tố message key (§14 CLAUDE.md). */
    private static final String MSG = "binCard";

    private static final int EXPORT_LIMIT = 5000;
    /** Diễn giải cấp thẻ — cột STOCK_CARD.DESCRIPTION là CLOB, giới hạn do nghiệp vụ đặt. */
    private static final int DESCRIPTION_MAX_LENGTH = 10000;
    private static final int ACTIVE = 1;
    /** Tiền tố số thẻ (Thẻ Kho) — cùng khuôn "TKK" (Thẻ Kiểm Kê) của StockCardServiceImpl. */
    private static final String CARD_NO_PREFIX = "TK";
    /**
     * Chiều dùng làm KHÓA bộ đếm số thẻ (DOC_NO_SEQUENCE: bảng + chiều + năm + tiền tố). KHÔNG dùng chiều thật của
     * phiếu: STOCK_CARD chỉ có UNIQUE (CARD_NO) chung cả nhập lẫn xuất, tách bộ đếm theo chiều thì thẻ Xuất và thẻ
     * Nhập cùng cấp "TK-2026/001" → ORA-00001. Giữ IMPORT vì bộ đếm IMPORT đang là bộ đếm dẫn đầu — ĐỔI giá trị sẽ
     * tạo bộ đếm mới, đếm lại từ 001 và trùng CARD_NO của thẻ đã có.
     */
    private static final String CARD_NO_DIRECTION = AppConstants.Direction.IMPORT;
    private static final String TABLE = "STOCK_CARD";

    // Field-key / grid-key đọc phiếu nhập/xuất nguồn (DOC_ATTR / DOC_GRID_ATTR) — theo từ điển trường
    // (tu-dien-truong.md) và lưới GOODS chuẩn (cau-hinh-chung-tu.md: GOODS_ID · WAREHOUSE_ID · DOC_QTY ·
    // ACTUAL_QTY · UOM · UNIT_PRICE). Ngày lập phiếu / Ngày nhập-xuất: SIGN_DATE · RECEIVE_DATE · ISSUE_DATE — xem voucherDatesOf.
    /**
     * Nút kho của phiếu — cột của lưới GOODS (nơi chuẩn) và/hoặc trường đầu form; xem
     * {@link VoucherScope#locationOf} cho thứ tự ưu tiên.
     */
    private static final String VOUCHER_WAREHOUSE_KEY = "WAREHOUSE_ID";
    private static final String VOUCHER_GOODS_GRID = "GOODS";
    private static final String VOUCHER_GOODS_ID_KEY = "GOODS_ID";
    private static final String VOUCHER_UNIT_PRICE_KEY = "UNIT_PRICE";
    /** Số lượng thực nhập/xuất của dòng. */
    private static final String VOUCHER_QTY_KEY = "ACTUAL_QTY";
    /** Phiếu nhập kho (PNK): Ngày ký phiếu → Ngày lập phiếu của thẻ; Ngày nhập kho → Ngày nhập/xuất của thẻ. */
    private static final String IMPORT_SIGN_DATE_KEY = "SIGN_DATE";
    private static final String IMPORT_RECEIVE_DATE_KEY = "RECEIVE_DATE";
    /** Phiếu xuất kho (PXK): chỉ có một trường ngày (nhãn form "Ngày lập phiếu", từ điển "Ngày xuất kho"). */
    private static final String EXPORT_ISSUE_DATE_KEY = "ISSUE_DATE";
    /** Phiếu nhập kho vật tư: Tích lượng kho sử dụng (m²) — cùng khóa {@code StockUsedArea} của config-engine. */
    private static final String IMPORT_USED_AREA_KEY = "WH_USED_AREA";
    /** Mốc đầu khi tìm Thẻ kiểm kê "tới ngày nhập/xuất" (không giới hạn đầu kỳ). */
    private static final LocalDateTime COUNT_FROM_ANY = LocalDateTime.of(1900, 1, 1, 0, 0);

    /** Mã {@code DOC_TYPE} của Thẻ kho — mẫu in S21-H gắn ở {@code DOC_TYPE.TEMPLATE_PATH} của mã này. */
    private static final String DOC_TYPE_CODE = "CT-THE-NK";
    private static final String DOCUMENT_TYPE = "THE_KHO_S21H";
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final String DOTS_LONG = "................";

    private final MessageHelper messageHelper;
    private final BinCardMapper binCardMapper;
    private final StockLedgerRepository stockLedgerRepository;
    private final DocHeaderRepository docHeaderRepository;
    private final WarehouseRepository warehouseRepository;
    private final GoodsRepository goodsRepository;
    private final UnitNameLookup unitNameLookup;
    private final DocNoSequenceGenerator docNoGenerator;
    private final DocWorkflowSupport workflow;
    private final BinCardExcelHelper binCardExcelHelper;
    private final StockCardWorkflowSupport stockCardWorkflowSupport;
    private final WarehouseTreeHelper tree;
    /** Dữ liệu tích hợp (SYNC_*) — cùng service mà {@code GET /sync/all?type=CONTRACT} của module common gọi. */
    private final SyncService syncService;
    private final DocumentService documentService;
    private final DocumentGenerator documentGenerator;
    private final DocTypeRepository docTypeRepository;
    private final FileStorageManager fileStorageManager;
    private final GoodsCategoryRepository goodsCategoryRepository;
    private final DocExecutionConfig executionConfig;
    private final EquipmentGoodsCategories equipmentGoodsCategories;

    /**
     * <b>Tổng hợp thẻ</b> (the-kho.md §Mục đích): quét Phiếu nhập kho / Phiếu xuất kho Đã duyệt thuộc Loại hàng
     * {@code goodsCategoryId} trong phạm vi dữ liệu của người bấm, sinh thẻ Dự thảo cho phiếu chưa có thẻ còn hiệu lực
     * ({@link #LIVE_STATUSES}). Người tạo thẻ = người bấm.
     *
     * <p>Phiếu không lập được thẻ thì bỏ qua và trả về kèm lý do, lượt vẫn chạy tiếp: phiếu không quy về đúng một
     * Ngăn/Lô (thẻ chỉ có một vị trí kho), hoặc lỗi nghiệp vụ khi dựng thẻ (dòng thiếu đơn giá/số lượng…).</p>
     */
    @Override
    public BinCardSummaryDto summarize(Long goodsCategoryId) {
        log.info("Bắt đầu tổng hợp thẻ kho: goodsCategoryId={}", goodsCategoryId);
        List<DocHeader> pending = new ArrayList<>();
        // Nhập trước, xuất sau — thứ tự số thẻ trong một lượt ổn định
        for (String direction : List.of(AppConstants.Direction.IMPORT, AppConstants.Direction.EXPORT)) {
            // Phiếu trong phạm vi dữ liệu của người bấm — KHÔNG runUnscoped
            List<DocHeader> approved = docHeaderRepository.findAll(
                    BinCardSpecification.voucherHasDocTypes(executionConfig.list(SUMMARY_DOC_TYPE_KEYS.get(direction)))
                            .and(BinCardSpecification.voucherHasDirection(direction))
                            .and(BinCardSpecification.voucherHasApprovalStatus(AppConstants.ApprovalStatus.APPROVED))
                            .and(BinCardSpecification.voucherHasGoodsCategory(goodsCategoryId, VOUCHER_GOODS_GRID,
                                    VOUCHER_GOODS_ID_KEY)),
                    Sort.by(Sort.Direction.ASC, "docHeaderId"));
            // Số phiếu chỉ duy nhất trong cùng chiều (UNIQUE (DIRECTION, DOC_NO)) — kiểm "đã có thẻ" theo từng chiều
            Set<String> linked = linkedVoucherNos(direction, approved.stream().map(DocHeader::getDocNo).toList(), null);
            approved.stream().filter(header -> !linked.contains(header.getDocNo())).forEach(pending::add);
        }
        SummaryContext context = summaryContext(pending);
        String actor = CoreUtils.getUsername();

        List<String> created = new ArrayList<>();
        List<BinCardSummaryDto.SkippedVoucher> skipped = new ArrayList<>();
        for (DocHeader header : pending) {
            Long warehouseId = context.locations().get(header.getDocHeaderId());
            if (warehouseId == null) {
                skipped.add(new BinCardSummaryDto.SkippedVoucher(header.getDocNo(),
                        messageHelper.getMessage("binCard.summarize.skip.location")));
                continue;
            }
            try {
                createBinCard(header, warehouseId, actor, context);
                created.add(header.getDocNo());
            } catch (ValidationException e) {
                // Lỗi nghiệp vụ của phiếu (ném trước khi ghi DB) — bỏ qua phiếu này, các phiếu khác vẫn được tổng hợp
                skipped.add(new BinCardSummaryDto.SkippedVoucher(header.getDocNo(), e.getMessage()));
            }
        }
        log.info("Tổng hợp thẻ kho xong: tạo {} thẻ, bỏ qua {} phiếu", created.size(), skipped.size());
        return BinCardSummaryDto.builder().createdVoucherNos(created).skipped(skipped).build();
    }

    /**
     * Phiếu bị Hủy → thẻ sinh từ phiếu đó tự chuyển Đã hủy, kèm lý do hủy của phiếu, bất kể thẻ đang Dự thảo / Chờ
     * duyệt / Đã duyệt (the-kho.md §Mục đích). Gọi từ bộ nhận sự kiện Kafka nên không có người đăng nhập — người cập
     * nhật ghi {@link #SYSTEM_ACTOR}, đọc thẻ của mọi đơn vị.
     *
     * @return số thẻ đã chuyển Đã hủy (0 nếu phiếu không có thẻ còn hiệu lực — vd nhận trùng sự kiện)
     */
    @Override
    public int cancelForVoucher(String direction, String voucherNo, String reason) {
        List<StockCard> cards = DataScopeContext.runUnscoped(() -> repo
                .findByCardTypeAndVoucherDirectionAndVoucherNoAndApprovalStatusIn(CARD_TYPE, direction, voucherNo,
                        LIVE_STATUSES));
        if (cards.isEmpty()) {
            return 0;
        }
        String cancelReason = reason == null || reason.length() <= CANCEL_REASON_MAX_LENGTH ? reason
                : reason.substring(0, CANCEL_REASON_MAX_LENGTH);
        LocalDateTime now = LocalDateTime.now(ZoneIdConstants.ASIA_HO_CHI_MINH);
        for (StockCard card : cards) {
            card.setApprovalStatus(AppConstants.ApprovalStatus.CANCELLED);
            card.setCancelReason(cancelReason);
            card.setCancelledDate(now.toLocalDate());
            card.setUpdatedAt(now);
            card.setUpdatedBy(SYSTEM_ACTOR);
        }
        repo.saveAll(cards);
        return cards.size();
    }

    /**
     * Dữ liệu nạp MỘT lần cho cả lượt Tổng hợp thẻ (tránh mỗi phiếu tự truy vấn lại — N+1): trường + lưới hàng của các
     * phiếu, Ngăn/Lô hợp lệ của từng phiếu, cây kho (nút con + chuỗi tổ tiên), mốc vào sổ, lịch sử tồn, mặt hàng.
     *
     * @param locations id phiếu → Ngăn/Lô duy nhất của phiếu; phiếu không có trong map thì bỏ qua vì vị trí
     */
    private record SummaryContext(Map<Long, Map<String, String>> attrs,
                                  Map<Long, Map<String, List<Map<String, String>>>> grids,
                                  Map<Long, Long> locations,
                                  Map<Long, Set<Long>> scopes,
                                  Map<Long, Warehouse> chain,
                                  Map<Long, MovementMark> marks,
                                  StockHistory history,
                                  Map<Long, Goods> goods) {
    }

    private SummaryContext summaryContext(List<DocHeader> vouchers) {
        List<Long> ids = vouchers.stream().map(DocHeader::getDocHeaderId).toList();
        if (ids.isEmpty()) {
            return new SummaryContext(Map.of(), Map.of(), Map.of(), Map.of(), Map.of(), Map.of(), new StockHistory(),
                    Map.of());
        }
        Map<Long, Map<String, String>> attrs = workflow.getAttrsByDocHeaderIds(ids);
        Map<Long, Map<String, List<Map<String, String>>>> grids = workflow.getGridAttrsByDocHeaderIds(ids);
        Map<Long, Long> candidates = new HashMap<>();
        Set<Long> goodsIds = new HashSet<>();
        for (Long id : ids) {
            List<Map<String, String>> lines = goodsLinesOf(grids, id);
            Long location = singleLocationOf(attrs.getOrDefault(id, Map.of()), lines);
            if (location != null) {
                candidates.put(id, location);
            }
            lines.stream().map(line -> parseLong(line.get(VOUCHER_GOODS_ID_KEY))).filter(Objects::nonNull)
                    .forEach(goodsIds::add);
        }
        Map<Long, Warehouse> chain = tree.ancestorsOf(candidates.values());
        Map<Long, Long> locations = new HashMap<>();
        candidates.forEach((id, location) -> {
            if (isLotOrCompartment(chain.get(location))) {
                locations.put(id, location);
            }
        });
        Map<Long, Set<Long>> scopes = tree.nodesUnderEach(locations.values());
        return new SummaryContext(attrs, grids, locations, scopes, chain, movementMarks(ids),
                stockHistory(scopes, goodsIds, false), goodsByIds(goodsIds));
    }

    private static List<Map<String, String>> goodsLinesOf(Map<Long, Map<String, List<Map<String, String>>>> grids,
                                                          Long docHeaderId) {
        return grids.getOrDefault(docHeaderId, Map.of()).getOrDefault(VOUCHER_GOODS_GRID, List.of());
    }

    /**
     * Nút kho DUY NHẤT của phiếu: kho của từng dòng hàng (nếu dòng không ghi thì lấy kho ở đầu phiếu), dòng chưa có
     * mặt hàng bỏ qua như {@link #inScopeLines}. {@code null} nếu không có dòng nào, có dòng không xác định được kho,
     * hoặc có nhiều nút khác nhau. Cấp kho (phải là Ngăn/Lô) kiểm ở {@link #summaryContext}.
     */
    private static Long singleLocationOf(Map<String, String> headerAttrs, List<Map<String, String>> goodsLines) {
        Long headerWarehouseId = parseLong(headerAttrs.get(VOUCHER_WAREHOUSE_KEY));
        Set<Long> nodes = new HashSet<>();
        for (Map<String, String> line : goodsLines) {
            if (parseLong(line.get(VOUCHER_GOODS_ID_KEY)) == null) {
                continue;
            }
            Long lineWarehouseId = parseLong(line.get(VOUCHER_WAREHOUSE_KEY));
            Long location = lineWarehouseId != null ? lineWarehouseId : headerWarehouseId;
            if (location == null) {
                return null;
            }
            nodes.add(location);
        }
        return nodes.size() == 1 ? nodes.iterator().next() : null;
    }

    private static boolean isLotOrCompartment(Warehouse node) {
        return node != null && (WarehouseTreeHelper.LOT.equals(node.getWhLevel())
                || WarehouseTreeHelper.COMPARTMENT.equals(node.getWhLevel()));
    }

    /** Chính nút + chuỗi tổ tiên, đi trên {@code chain} đã nạp sẵn ({@link WarehouseTreeHelper#ancestorsOf}). */
    private static Set<Long> ancestorIds(Long nodeId, Map<Long, Warehouse> chain) {
        Set<Long> result = new LinkedHashSet<>();
        Warehouse current = chain.get(nodeId);
        while (current != null && result.add(current.getId())) {
            current = current.getParentId() == null ? null : chain.get(current.getParentId());
        }
        return result;
    }

    /** Lập một thẻ Dự thảo cho phiếu {@code header} tại Ngăn/Lô {@code warehouseId} (đã kiểm ở {@link #summaryContext}). */
    private void createBinCard(DocHeader header, Long warehouseId, String actor, SummaryContext context) {
        log.info("Bắt đầu tạo thẻ kho: warehouseId={}, voucherDirection={}, voucherNo={}",
                warehouseId, header.getDirection(), header.getDocNo());
        VoucherData voucher = resolveVoucher(header, warehouseId, context);

        StockCard card = new StockCard();
        card.setCardType(CARD_TYPE);
        card.setCardNo(docNoGenerator.next(CARD_NO_PREFIX, TABLE, CARD_NO_DIRECTION, null));
        card.setWarehouseId(warehouseId);
        // Một thẻ = một phiếu = một mặt hàng + một đơn giá (resolveVoucher đã chặn); phiếu có thể nhiều dòng cùng
        // hàng/giá — đủ các dòng ở STOCK_LEDGER.
        card.setGoodsId(voucher.lines().get(0).goodsId());
        card.setUnitPrice(voucher.lines().get(0).unitPrice());
        card.setCardDate(LocalDate.now(ZoneIdConstants.ASIA_HO_CHI_MINH));
        card.setKeeper(keeperOf(warehouseId, context.chain()));
        card.setApprovalStatus(STATUS_DRAFT);
        card.setStatus(ACTIVE);
        card.setVoucherDirection(header.getDirection());
        card.setVoucherNo(header.getDocNo());
        card.setCreatedAt(LocalDateTime.now(ZoneIdConstants.ASIA_HO_CHI_MINH));
        card.setCreatedBy(actor);
        StockCard saved = repo.save(card);

        replaceLedgerLines(saved, voucher, actor, context);

        log.info("Tạo thẻ kho thành công: id={}, cardNo={}", saved.getStockCardId(), saved.getCardNo());
    }

    @Override
    public BinCardDto updateBinCard(BinCardDto dto) {
        log.info("Bắt đầu cập nhật thẻ kho: id={}", dto.getStockCardId());
        if (dto.getStockCardId() == null) {
            throw new ValidationException(messageHelper.getMessage("binCard.validation.id.required"));
        }
        StockCard existing = loadOrThrow(dto.getStockCardId());
        workflow.requireStatus(MSG, existing.getApprovalStatus(), STATUS_DRAFT);

        // Thẻ do hệ thống tổng hợp từ phiếu: chế độ sửa CHỈ sửa Diễn giải (the-kho.md §Chỉnh sửa, BA chốt I-6.1).
        // Vị trí kho / Loại phiếu / Số phiếu trong request bị bỏ qua — giữ nguyên theo phiếu nguồn và các dòng sổ.
        if (dto.getDescription() != null && dto.getDescription().length() > DESCRIPTION_MAX_LENGTH) {
            throw new ValidationException(messageHelper.getMessage("binCard.validation.description.maxLength", DESCRIPTION_MAX_LENGTH));
        }
        existing.setDescription(dto.getDescription());
        existing.setUpdatedAt(LocalDateTime.now(ZoneIdConstants.ASIA_HO_CHI_MINH));
        existing.setUpdatedBy(CoreUtils.getUsername());
        StockCard saved = repo.save(existing);

        log.info("Cập nhật thẻ kho thành công: id={}", saved.getStockCardId());
        return enrich(List.of(saved)).get(0);
    }

    @Override
    @Transactional(readOnly = true)
    public BinCardDto getBinCardById(Long id) {
        return findBinCard(id);
    }

    /** Thân của {@link #getBinCardById}: gọi nội bộ (đã nằm trong transaction của caller) không qua proxy. */
    private BinCardDto findBinCard(Long id) {
        log.info("Lấy chi tiết thẻ kho: id={}", id);
        BinCardDto dto = enrich(List.of(loadOrThrow(id))).get(0);
        dto.setClosingCountQty(closingCountOf(dto));
        return dto;
    }

    @Override
    public BinCardDto submitBinCard(Long id, DocSubmitRequestDto request) {
        log.info("Bắt đầu gửi duyệt thẻ kho: id={}", id);
        StockCard entity = loadOrThrow(id);
        stockCardWorkflowSupport.submit(entity, MSG,
                request == null ? null : request.getSignSubmitMode(),
                request == null ? null : request.getExtApprovalNo(),
                request == null ? null : request.getExtApprovalDate(),
                request == null ? null : request.getDocumentIds());
        entity.setUpdatedAt(LocalDateTime.now(ZoneIdConstants.ASIA_HO_CHI_MINH));
        entity.setUpdatedBy(CoreUtils.getUsername());
        StockCard saved = repo.save(entity);
        log.info("Gửi duyệt thẻ kho thành công: id={}, trạng thái={}", id, saved.getApprovalStatus());
        return enrich(List.of(saved)).get(0);
    }

    @Override
    public BinCardDto approveBinCard(Long id, String pin) {
        log.info("Bắt đầu phê duyệt thẻ kho: id={}", id);
        StockCard entity = loadOrThrow(id);
        stockCardWorkflowSupport.approve(entity, MSG, pin);
        entity.setUpdatedAt(LocalDateTime.now(ZoneIdConstants.ASIA_HO_CHI_MINH));
        entity.setUpdatedBy(CoreUtils.getUsername());
        StockCard saved = repo.save(entity);
        log.info("Phê duyệt thẻ kho thành công: id={}", id);
        return enrich(List.of(saved)).get(0);
    }

    @Override
    public BinCardDto rejectBinCard(Long id, String reason) {
        log.info("Bắt đầu từ chối thẻ kho: id={}", id);
        StockCard entity = loadOrThrow(id);
        stockCardWorkflowSupport.reject(entity, MSG, reason);
        entity.setUpdatedAt(LocalDateTime.now(ZoneIdConstants.ASIA_HO_CHI_MINH));
        entity.setUpdatedBy(CoreUtils.getUsername());
        StockCard saved = repo.save(entity);
        log.info("Từ chối thẻ kho thành công: id={}", id);
        return enrich(List.of(saved)).get(0);
    }

    @Override
    public BinCardDto cancelBinCard(Long id, String reason) {
        log.info("Bắt đầu hủy thẻ kho: id={}", id);
        StockCard entity = loadOrThrow(id);
        stockCardWorkflowSupport.cancel(entity, MSG, reason);
        entity.setUpdatedAt(LocalDateTime.now(ZoneIdConstants.ASIA_HO_CHI_MINH));
        entity.setUpdatedBy(CoreUtils.getUsername());
        StockCard saved = repo.save(entity);
        log.info("Hủy thẻ kho thành công: id={}", id);
        return enrich(List.of(saved)).get(0);
    }

    @Override
    @Transactional(readOnly = true)
    public PageableResponse<BinCardDto> searchBinCards(SearchRequest<BinCardFilterRequest> request) {
        BinCardFilterRequest filter = filterOf(request);
        log.info("Tìm kiếm thẻ kho với filter: {}", filter);
        try {
            int page = 0;
            int size = 10;
            if (request != null && request.getPagination() != null) {
                // FE gửi 1-based (CLAUDE.md §13)
                page = Math.max(request.getPagination().getPage() - 1, 0);
                size = request.getPagination().getSize();
            }
            Pageable pageable = PageRequest.of(page, size, sortOf(request));

            Page<StockCard> cards = repo.findAll(buildSpec(filter), pageable);
            List<BinCardDto> content = enrich(cards.getContent());

            log.info("Tìm kiếm thẻ kho thành công - tổng: {}", cards.getTotalElements());
            return PageableResponse.<BinCardDto>builder()
                    .content(content)
                    .pageNumber(cards.getNumber())
                    .pageSize(cards.getSize())
                    .totalPages(cards.getTotalPages())
                    .totalElements(cards.getTotalElements())
                    .numberOfElements(cards.getNumberOfElements())
                    .build();
        } catch (Exception e) {
            log.error("Lỗi khi tìm kiếm thẻ kho: {}", e.getMessage(), e);
            throw e;
        }
    }

    @Override
    @Transactional(readOnly = true)
    public byte[] exportBinCards(SearchRequest<BinCardFilterRequest> request) {
        BinCardFilterRequest filter = filterOf(request);
        log.info("Xuất danh sách thẻ kho với filter: {}", filter);
        Specification<StockCard> specification = buildSpec(filter);

        // Có pagination → xuất đúng trang đó (FE gửi 1-based); không có → xuất toàn bộ theo filter, chặn ở EXPORT_LIMIT.
        if (request != null && request.getPagination() != null) {
            int page = Math.max(request.getPagination().getPage() - 1, 0);
            int size = request.getPagination().getSize();
            Page<StockCard> cards = repo.findAll(specification, PageRequest.of(page, size, sortOf(request)));
            return binCardExcelHelper.export(enrich(cards.getContent()), isEquipmentCategory(filter.getGoodsCategoryId()));
        }

        long total = repo.count(specification);
        if (total > EXPORT_LIMIT) {
            throw new ValidationException(messageHelper.getMessage("binCard.validation.export.tooManyRows", EXPORT_LIMIT));
        }

        Page<StockCard> cards = repo.findAll(specification, PageRequest.of(0, EXPORT_LIMIT, sortOf(request)));
        return binCardExcelHelper.export(enrich(cards.getContent()), isEquipmentCategory(filter.getGoodsCategoryId()));
    }

    /**
     * Loại hàng là vật tư — mã có trong AP_DOMAIN EQUIPMENT_GOODS_CATEGORY (cùng nguồn với FE: màn Lương thực · Muối / Vật
     * tư). Quyết định có cột Tích lượng kho sử dụng trong file Excel.
     */
    private boolean isEquipmentCategory(Long goodsCategoryId) {
        return goodsCategoryId != null && goodsCategoryRepository.findById(goodsCategoryId)
                .map(category -> equipmentGoodsCategories.isEquipment(category.getCategoryCode()))
                .orElse(false);
    }

    /**
     * Các dòng hàng của phiếu thuộc thẻ đang lập: dòng nhập/xuất vào Ngăn/Lô đã chọn (gồm nút con) và có mặt hàng.
     * Một thẻ = một phiếu nên giữ MỌI mặt hàng của phiếu theo thứ tự dòng. Mặt hàng giữ lại được thêm vào
     * {@code goodsIds}.
     */
    private static List<VoucherLine> inScopeLines(List<Map<String, String>> goodsLines, VoucherScope scope,
                                                  Long voucherWarehouseId, Set<Long> goodsIds) {
        List<VoucherLine> lines = new ArrayList<>(goodsLines.size());
        for (Map<String, String> line : goodsLines) {
            Long goodsId = parseLong(line.get(VOUCHER_GOODS_ID_KEY));
            if (goodsId == null || !scope.covers(parseLong(line.get(VOUCHER_WAREHOUSE_KEY)), voucherWarehouseId)) {
                continue;
            }
            lines.add(new VoucherLine(goodsId, parseDecimal(line.get(VOUCHER_UNIT_PRICE_KEY)),
                    parseDecimal(line.get(VOUCHER_QTY_KEY))));
            goodsIds.add(goodsId);
        }
        return lines;
    }

    @Override
    @Transactional(readOnly = true)
    public List<BigDecimal> getBookPrices(Long warehouseId, Long goodsCategoryId) {
        if (warehouseId == null) {
            return List.of();
        }
        return repo.findAll(bookSpec(warehouseId, goodsCategoryId)).stream()
                .map(StockCard::getUnitPrice)
                .filter(Objects::nonNull)
                // Dạng thường (12200 chứ không 1.22E+4) để FE so khớp và gửi lại nguyên giá trị
                .map(price -> new BigDecimal(priceKey(price).toPlainString()))
                .distinct()
                .sorted()
                .toList();
    }

    /**
     * <b>In sổ</b> (the-kho.md §Xem văn bản, BA chốt vòng 8-9): sổ S21-H của Ngăn/Lô {@code warehouseId} (gồm nút con)
     * × một đơn giá, phát sinh = các thẻ chưa Đã hủy có ngày nhập/xuất trong [{@code fromDate}, {@code toDate}], xếp
     * theo THỨ TỰ DUYỆT ({@link #BOOK_ORDER}). Tồn từng dòng là Tồn lũy kế tính lúc đọc (cùng cột Tồn của danh sách);
     * Tồn đầu kỳ suy từ dòng đầu (Tồn ∓ số lượng), kỳ không có dòng nào thì lấy Tồn của thẻ cuối cùng trước kỳ, không
     * có nữa thì tính từ sổ biến động tới trước ngày bắt đầu. Kiểm kê cuối kỳ = Thẻ kiểm kê Đã duyệt gần nhất trong kỳ.
     */
    @Override
    @Transactional(readOnly = true)
    public BinCardBookDto getBook(Long warehouseId, BigDecimal unitPrice, LocalDate fromDate, LocalDate toDate,
                                  Long goodsCategoryId) {
        if (warehouseId == null || unitPrice == null || fromDate == null || toDate == null) {
            throw new ValidationException(messageHelper.getMessage("binCard.book.validation.required"));
        }
        if (fromDate.isAfter(toDate)) {
            throw new ValidationException(messageHelper.getMessage("binCard.book.validation.dateRange"));
        }
        log.info("In sổ thẻ kho: warehouseId={}, unitPrice={}, từ {} đến {}", warehouseId, unitPrice, fromDate, toDate);
        BigDecimal price = priceKey(unitPrice);
        List<BinCardDto> cards = enrich(repo.findAll(bookSpec(warehouseId, goodsCategoryId)
                .and(BinCardSpecification.hasUnitPrice(unitPrice)))).stream()
                .filter(card -> card.getVoucherIoDate() != null && bookLine(card, price) != null)
                .sorted(BOOK_ORDER)
                .toList();
        List<BinCardDto> inRange = cards.stream()
                .filter(card -> !card.getVoucherIoDate().isBefore(fromDate) && !card.getVoucherIoDate().isAfter(toDate))
                .toList();
        BinCardDto lastBefore = cards.stream().filter(card -> card.getVoucherIoDate().isBefore(fromDate))
                .reduce((first, second) -> second).orElse(null);

        List<BinCardBookDto.Row> rows = inRange.stream().map(card -> bookRow(card, price)).toList();
        BinCardLineDto goodsLine = cards.isEmpty() ? null : bookLine(cards.get(0), price);

        BigDecimal opening = bookOpening(warehouseId, price, fromDate, lastBefore, rows, goodsLine);
        BigDecimal totalIn = rows.stream().map(BinCardBookDto.Row::getInQty).filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal totalOut = rows.stream().map(BinCardBookDto.Row::getOutQty).filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal closing = rows.isEmpty() ? opening : rows.get(rows.size() - 1).getStockQty();

        BinCardBookDto book = bookHeader(warehouseId);
        book.setUnitPrice(new BigDecimal(price.toPlainString()));
        book.setFromDate(fromDate);
        book.setToDate(toDate);
        if (goodsLine != null) {
            book.setGoodsName(goodsLine.getGoodsName());
            book.setGoodsCode(goodsLine.getGoodsCode());
            book.setUom(goodsLine.getUom());
            book.setUomName(UnitNameLookup.name(unitNameLookup.names(), goodsLine.getUom()));
        }
        book.setContractText(inRange.stream()
                .filter(card -> !blank(card.getContractNo()))
                .map(card -> card.getContractNo()
                        + (card.getContractDate() == null ? "" : " ngày " + date(card.getContractDate())))
                .distinct()
                .collect(Collectors.joining("; ")));
        book.setOpeningQty(opening);
        book.setTotalInQty(totalIn);
        book.setTotalOutQty(totalOut);
        book.setClosingQty(closing);
        book.setClosingCountQty(goodsLine == null ? null
                : latestCount(warehouseId, goodsLine.getGoodsId(), price, fromDate.atStartOfDay(),
                        toDate.plusDays(1).atStartOfDay()));
        book.setRows(rows);
        return book;
    }

    /** Thẻ của sổ: thẻ kho chưa Đã hủy thuộc Ngăn/Lô (gồm nút con), theo Loại hàng của màn. */
    private Specification<StockCard> bookSpec(Long warehouseId, Long goodsCategoryId) {
        return StockCardSpecification.hasCardType(CARD_TYPE)
                .and(StockCardSpecification.hasGoodsCategory(goodsCategoryId))
                .and(BinCardSpecification.hasWarehouseIn(tree.nodesUnder(warehouseId)))
                .and(BinCardSpecification.approvalStatusNot(AppConstants.ApprovalStatus.CANCELLED));
    }

    /** Dòng hàng của thẻ ứng với đơn giá của sổ (thẻ 1 đơn giá nên thường là dòng đầu). */
    private static BinCardLineDto bookLine(BinCardDto card, BigDecimal price) {
        List<BinCardLineDto> lines = card.getLines() == null ? List.of() : card.getLines();
        return lines.stream().filter(line -> line.getUnitPrice() != null && priceKey(line.getUnitPrice()).equals(price))
                .findFirst().orElse(null);
    }

    /**
     * Thứ tự dòng trên sổ = THỨ TỰ DUYỆT phiếu (the-kiem-ke.md §Nguồn dữ liệu: "phiếu nào duyệt trước thì vào sổ trước",
     * ngày nhập/xuất được ghi lùi) — cùng mốc cộng dồn cột Tồn nên Tồn trên sổ tăng giảm liền mạch. Phiếu đã vào sổ biến
     * động theo thời điểm duyệt; phiếu chưa vào sổ đứng sau mọi phiếu đã vào sổ cùng ngày duyệt (như
     * {@link #applyLiveStock}); hòa thì theo id phiếu.
     */
    private static final Comparator<BinCardDto> BOOK_ORDER = Comparator
            .comparing(BinCardServiceImpl::approvalTime)
            .thenComparing(card -> card.getVoucherApprovedAt() == null)
            .thenComparing(card -> card.getVoucherId() == null ? Long.MAX_VALUE : card.getVoucherId());

    private static LocalDateTime approvalTime(BinCardDto card) {
        if (card.getVoucherApprovedAt() != null) {
            return card.getVoucherApprovedAt();
        }
        LocalDate day = card.getVoucherApprovedDate() != null ? card.getVoucherApprovedDate() : card.getVoucherIoDate();
        return day.atTime(LocalTime.MAX);
    }

    private static BinCardBookDto.Row bookRow(BinCardDto card, BigDecimal price) {
        BinCardLineDto line = bookLine(card, price);
        boolean isImport = !AppConstants.Direction.EXPORT.equals(card.getVoucherDirection());
        return BinCardBookDto.Row.builder()
                .stockCardId(card.getStockCardId())
                .voucherDirection(card.getVoucherDirection())
                .voucherNo(card.getVoucherNo())
                .voucherDate(card.getVoucherDate())
                .voucherIoDate(card.getVoucherIoDate())
                .voucherIoDateTime(card.getVoucherIoDateTime())
                .inQty(isImport ? line.getQty() : null)
                .outQty(isImport ? null : line.getQty())
                .stockQty(line.getStockQty())
                .build();
    }

    /** Tồn đầu kỳ — xem {@link #getBook}. */
    private BigDecimal bookOpening(Long warehouseId, BigDecimal price, LocalDate fromDate, BinCardDto lastBefore,
                                   List<BinCardBookDto.Row> rows, BinCardLineDto goodsLine) {
        if (!rows.isEmpty()) {
            BinCardBookDto.Row first = rows.get(0);
            BigDecimal stock = orZero(first.getStockQty());
            return first.getInQty() != null ? stock.subtract(first.getInQty()) : stock.add(orZero(first.getOutQty()));
        }
        if (lastBefore != null) {
            return bookLine(lastBefore, price).getStockQty();
        }
        if (goodsLine == null || goodsLine.getGoodsId() == null) {
            return null;
        }
        Map<StockKey, BigDecimal> stock = stockUntil(tree.nodesUnder(warehouseId), List.of(goodsLine.getGoodsId()),
                fromDate.atStartOfDay(), BEFORE_MARK, fromDate.minusDays(1));
        return stock.getOrDefault(new StockKey(goodsLine.getGoodsId(), price), BigDecimal.ZERO);
    }

    /** Đầu sổ: tên các cấp kho, mã Điểm kho, Mã QHNS, Thủ kho của Ngăn/Lô. */
    private BinCardBookDto bookHeader(Long warehouseId) {
        BinCardBookDto book = BinCardBookDto.builder().warehouseId(warehouseId).build();
        Map<Long, Warehouse> chain = tree.ancestorsOf(List.of(warehouseId));
        Warehouse node = chain.get(warehouseId);
        if (node == null) {
            return book;
        }
        Warehouse site = nodeAt(node, chain, WarehouseTreeHelper.SITE);
        book.setBranchName(nameAt(node, chain, WarehouseTreeHelper.BRANCH));
        book.setSiteName(nameAt(node, chain, WarehouseTreeHelper.SITE));
        book.setSiteCode(site == null ? null : site.getCode());
        book.setBuildingName(nameAt(node, chain, WarehouseTreeHelper.BUILDING));
        book.setCompartmentName(nameAt(node, chain, WarehouseTreeHelper.COMPARTMENT));
        book.setLotName(nameAt(node, chain, WarehouseTreeHelper.LOT));
        book.setBudgetRelCode(tree.budgetRelCodeByBranch(List.of(warehouseId), chain)
                .get(idAt(node, chain, WarehouseTreeHelper.BRANCH)));
        book.setKeeper(keeperOf(warehouseId));
        return book;
    }

    /** Kiểm kê cuối kỳ của 1 thẻ: Thẻ kiểm kê Đã duyệt gần nhất tới hết ngày nhập/xuất (user chốt 30/10). */
    private BigDecimal closingCountOf(BinCardDto card) {
        if (card.getVoucherIoDate() == null || card.getLines() == null || card.getLines().isEmpty()) {
            return null;
        }
        BinCardLineDto line = card.getLines().get(0);
        return line.getUnitPrice() == null ? null
                : latestCount(card.getWarehouseId(), line.getGoodsId(), priceKey(line.getUnitPrice()), COUNT_FROM_ANY,
                        card.getVoucherIoDate().plusDays(1).atStartOfDay());
    }

    /** Số tồn thực tế của Thẻ kiểm kê Đã duyệt gần nhất trong [from, until) — null nếu không có. */
    private BigDecimal latestCount(Long warehouseId, Long goodsId, BigDecimal price, LocalDateTime from,
                                   LocalDateTime until) {
        if (warehouseId == null || goodsId == null || price == null) {
            return null;
        }
        // Số kiểm kê của Ngăn/Lô là số chung, không phụ thuộc phạm vi dữ liệu của người xem (CLAUDE.md §16b)
        List<BigDecimal> qty = DataScopeContext.runUnscoped(() -> stockLedgerRepository.latestApprovedCountQty(
                warehouseId, goodsId, price, from, until, AppConstants.ApprovalStatus.APPROVED));
        return qty.isEmpty() ? null : qty.get(0);
    }

    @Override
    @Transactional(readOnly = true)
    public BinCardDto getPrintInfo(Long warehouseId) {
        if (warehouseId == null) {
            return new BinCardDto();
        }
        Map<Long, Warehouse> chain = tree.ancestorsOf(List.of(warehouseId));
        Warehouse node = chain.get(warehouseId);
        if (node == null) {
            return new BinCardDto();
        }
        Long branchId = idAt(node, chain, WarehouseTreeHelper.BRANCH);
        return BinCardDto.builder()
                .budgetRelCode(tree.budgetRelCodeByBranch(List.of(warehouseId), chain).get(branchId))
                .keeper(keeperOf(warehouseId))
                .build();
    }

    /** Khóa tồn trong phạm vi một vị trí kho: mặt hàng × đơn giá (đơn giá đã {@code stripTrailingZeros}). */
    private record StockKey(Long goodsId, BigDecimal unitPrice) {
    }

    /**
     * Ngăn/Lô đang chọn của thẻ: {@code under} = chính nó + mọi nút con (phạm vi khớp), {@code ancestors} =
     * chính nó + chuỗi tổ tiên (nhận ra giá trị kho quá thô, vd Điểm kho).
     */
    private record VoucherScope(Long selectedId, Set<Long> under, Set<Long> ancestors) {

        /**
         * Nút kho của một dòng hàng: cột {@code WAREHOUSE_ID} của dòng (lưới GOODS là nơi chuẩn) nếu cụ thể tới
         * Ngăn/Lô; dòng không có, hoặc chỉ ghi cấp trên của Ngăn/Lô đang chọn (Điểm kho, Nhà kho…) thì lấy trường
         * {@code WAREHOUSE_ID} ở đầu form.
         */
        Long locationOf(Long lineWarehouseId, Long headerWarehouseId) {
            boolean tooCoarse = lineWarehouseId != null && !lineWarehouseId.equals(selectedId)
                    && ancestors.contains(lineWarehouseId);
            return lineWarehouseId == null || tooCoarse ? headerWarehouseId : lineWarehouseId;
        }

        boolean covers(Long lineWarehouseId, Long headerWarehouseId) {
            Long location = locationOf(lineWarehouseId, headerWarehouseId);
            return location != null && under.contains(location);
        }
    }

    /** Đơn giá chuẩn hoá {@code stripTrailingZeros} để 9200000 và 9200000.00 cùng một khóa. */
    private static BigDecimal priceKey(BigDecimal unitPrice) {
        return unitPrice == null ? null : unitPrice.stripTrailingZeros();
    }

    // ==== helpers ====

    private StockCard loadOrThrow(Long id) {
        return repo.findById(id)
                .filter(card -> CARD_TYPE.equals(card.getCardType()))
                .orElseThrow(() -> new ValidationException(messageHelper.getMessage("binCard.notFound")));
    }

    /** Ngày lập phiếu / Ngày nhập-xuất hiển thị trên thẻ. */
    private record VoucherDates(LocalDate voucherDate, LocalDate ioDate) {
    }

    /**
     * Hai ngày hiển thị trên thẻ, đọc từ trường động của phiếu nguồn (DOC_ATTR, đối chiếu DOC_FIELD_KEY 2026-10-07):
     * <ul>
     *   <li>Phiếu nhập: Ngày lập phiếu = {@code SIGN_DATE} (Ngày ký phiếu); Ngày nhập/xuất = {@code RECEIVE_DATE}
     *       (Ngày nhập kho);</li>
     *   <li>Phiếu xuất: cả hai = {@code ISSUE_DATE} (phiếu xuất chỉ có một trường ngày).</li>
     * </ul>
     * Phiếu cũ thiếu trường thì lùi về {@code START_DATE}. Ngày nhập/xuất là {@code TXN_DATE} của sổ nên quyết định
     * Tồn lũy kế; không dùng {@code APPROVED_DATE} (cột hệ thống, gán ngày bấm duyệt chứ không phải ngày ký phiếu).
     */
    private VoucherDates voucherDatesOf(DocHeader header, Map<String, String> attrs) {
        LocalDate fallback = header.getStartDate();
        if (!AppConstants.Direction.IMPORT.equals(header.getDirection())) {
            LocalDate issue = parseDate(attrs.get(EXPORT_ISSUE_DATE_KEY));
            LocalDate date = issue != null ? issue : fallback;
            return new VoucherDates(date, date);
        }
        LocalDate sign = parseDate(attrs.get(IMPORT_SIGN_DATE_KEY));
        LocalDate receive = parseDate(attrs.get(IMPORT_RECEIVE_DATE_KEY));
        return new VoucherDates(sign != null ? sign : fallback, receive != null ? receive : fallback);
    }

    /** Ngày ở DOC_ATTR là chuỗi ISO (yyyy-MM-dd, có thể kèm giờ); sai định dạng thì coi như thiếu. */
    private static LocalDate parseDate(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String text = value.trim();
        try {
            return LocalDate.parse(text.substring(0, Math.min(10, text.length())));
        } catch (java.time.format.DateTimeParseException e) {
            return null;
        }
    }

    /** Một dòng hàng hóa của lưới GOODS trên phiếu nguồn — đã kiểm tra đủ hàng, đơn giá, số lượng. */
    private record VoucherLine(Long goodsId, BigDecimal unitPrice, BigDecimal qty) {
    }

    /** Dữ liệu suy từ phiếu nguồn cần để lập/sửa Thẻ kho: phiếu + các dòng của MỘT mặt hàng (ít nhất 1). */
    private record VoucherData(DocHeader header, List<VoucherLine> lines, VoucherDates dates) {
    }

    /**
     * Validate phiếu nguồn (đọc từ dữ liệu nạp sẵn của lượt Tổng hợp thẻ): Đã duyệt, thuộc đúng ngăn/lô đã chọn (gồm
     * nút con), chưa có thẻ kho còn hiệu lực, chỉ một mặt hàng + một đơn giá. Thẻ lấy MỌI dòng hàng của phiếu thuộc
     * ngăn/lô đó.
     */
    private VoucherData resolveVoucher(DocHeader header, Long selectedWarehouseId, SummaryContext context) {
        String voucherNo = header.getDocNo();
        if (!AppConstants.ApprovalStatus.APPROVED.equals(header.getApprovalStatus())) {
            throw new ValidationException(
                    messageHelper.getMessage("binCard.validation.voucher.notApproved", voucherNo));
        }
        Map<String, String> headerAttrs = context.attrs().getOrDefault(header.getDocHeaderId(), Map.of());
        Long headerWarehouseId = parseLong(headerAttrs.get(VOUCHER_WAREHOUSE_KEY));
        List<Map<String, String>> goodsLines = goodsLinesOf(context.grids(), header.getDocHeaderId());
        if (goodsLines.isEmpty()) {
            throw new ValidationException(
                    messageHelper.getMessage("binCard.validation.voucher.noLines", voucherNo));
        }
        VoucherScope scope = new VoucherScope(selectedWarehouseId,
                context.scopes().getOrDefault(selectedWarehouseId, Set.of()),
                ancestorIds(selectedWarehouseId, context.chain()));
        // Chỉ các dòng nhập/xuất vào Ngăn/Lô đã chọn (gồm nút con) thuộc thẻ; không dòng nào thì phiếu không thuộc ngăn/lô này
        List<VoucherLine> lines = inScopeLines(goodsLines, scope, headerWarehouseId, new HashSet<>());
        if (lines.isEmpty()) {
            throw new ValidationException(
                    messageHelper.getMessage("binCard.validation.voucher.warehouseMismatch", voucherNo));
        }
        // Kiểm lại ngay trước khi ghi — người khác có thể vừa tổng hợp cùng phiếu (unique index chặn ở DB)
        if (linkedVoucherNos(header.getDirection(), List.of(voucherNo), null).contains(voucherNo)) {
            throw new ValidationException(
                    messageHelper.getMessage("binCard.validation.voucher.duplicate", voucherNo));
        }
        for (VoucherLine line : lines) {
            // parseDecimal trả null khi thiếu/sai định dạng — không lưu thẻ với đơn giá/số lượng rỗng
            if (line.unitPrice() == null || line.qty() == null) {
                throw new ValidationException(
                        messageHelper.getMessage("binCard.validation.voucher.lineInvalid", voucherNo));
            }
        }
        // the-kho.md §Mục đích: phiếu = 1 ngăn/lô · 1 mặt hàng · 1 đơn giá → thẻ cũng 1 đơn giá
        if (lines.stream().map(VoucherLine::goodsId).distinct().count() > 1) {
            throw new ValidationException(messageHelper.getMessage("binCard.validation.voucher.multiGoods"));
        }
        if (lines.stream().map(line -> priceKey(line.unitPrice())).distinct().count() > 1) {
            throw new ValidationException(messageHelper.getMessage("binCard.validation.voucher.multiPrice"));
        }
        return new VoucherData(header, lines, voucherDatesOf(header, headerAttrs));
    }

    /**
     * Số phiếu đã có Thẻ kho CÒN HIỆU LỰC (Dự thảo / Chờ duyệt / Đã duyệt — the-kho.md §Mục đích): thẻ Từ chối / Đã hủy
     * không tính, nên Tổng hợp thẻ sinh lại thẻ cho phiếu đó.
     *
     * @param excludeCardId thẻ bỏ qua khi kiểm tra ({@code null} = không bỏ thẻ nào)
     */
    private Set<String> linkedVoucherNos(String direction, List<String> voucherNos, Long excludeCardId) {
        if (voucherNos.isEmpty()) {
            return Set.of();
        }
        // Thẻ ngoài phạm vi dữ liệu của user vẫn giữ phiếu (CLAUDE.md §16b)
        return new HashSet<>(DataScopeContext.runUnscoped(() -> repo.findLinkedVoucherNos(
                CARD_TYPE, direction, voucherNos, LIVE_STATUSES, excludeCardId == null ? -1L : excludeCardId)));
    }

    /** Xóa dòng cũ (nếu có) rồi ghi lại các dòng của mặt hàng trên phiếu thành các dòng STOCK_LEDGER. */
    private void replaceLedgerLines(StockCard card, VoucherData voucher, String user, SummaryContext context) {
        stockLedgerRepository.deleteByStockCardId(card.getStockCardId());
        boolean isImport = AppConstants.Direction.IMPORT.equals(card.getVoucherDirection());
        String description = messageHelper.getMessage(
                isImport ? "binCard.ledger.description.import" : "binCard.ledger.description.export",
                card.getVoucherNo());

        Map<Long, Goods> goodsById = context.goods();
        List<BigDecimal> stock = stockAtCreation(card, voucher, context);

        LocalDateTime now = LocalDateTime.now(ZoneIdConstants.ASIA_HO_CHI_MINH);
        List<StockLedger> ledgers = new ArrayList<>(voucher.lines().size());
        for (int i = 0; i < voucher.lines().size(); i++) {
            VoucherLine line = voucher.lines().get(i);
            BigDecimal bookQty = stock.get(i);
            Goods goods = goodsById.get(line.goodsId());
            StockLedger ledger = new StockLedger();
            ledger.setStockCardId(card.getStockCardId());
            ledger.setTxnDate(voucher.dates().ioDate());
            ledger.setTxnDocNo(card.getVoucherNo());
            ledger.setGoodsId(line.goodsId());
            ledger.setGoodsName(goods == null ? null : goods.getGoodsName());
            ledger.setGoodsCode(goods == null ? null : goods.getGoodsCode());
            ledger.setUom(goods == null ? null : goods.getUom());
            ledger.setUnitPrice(line.unitPrice());
            ledger.setInQty(isImport ? line.qty() : null);
            ledger.setOutQty(isImport ? null : line.qty());
            ledger.setBookQty(bookQty);
            ledger.setDescription(description);
            ledger.setCreatedBy(user);
            ledger.setCreatedAt(now);
            ledgers.add(ledger);
        }
        stockLedgerRepository.saveAll(ledgers);
    }

    /** Thủ kho hiển thị (readonly) — WAREHOUSE.KEEPER của cấp Nhà kho chứa nút đang chọn. */
    private String keeperOf(Long warehouseId) {
        if (warehouseId == null) {
            return null;
        }
        Map<Long, Warehouse> chain = tree.ancestorsOf(List.of(warehouseId));
        Warehouse node = chain.get(warehouseId);
        Warehouse building = node == null ? null : nodeAt(node, chain, WarehouseTreeHelper.BUILDING);
        return building == null ? null : building.getKeeper();
    }

    /** Như {@link #keeperOf(Long)} nhưng đi trên chuỗi tổ tiên đã nạp sẵn — không truy vấn. */
    private static String keeperOf(Long warehouseId, Map<Long, Warehouse> chain) {
        Warehouse node = warehouseId == null ? null : chain.get(warehouseId);
        Warehouse building = node == null ? null : nodeAt(node, chain, WarehouseTreeHelper.BUILDING);
        return building == null ? null : building.getKeeper();
    }

    private static BigDecimal applyMovement(BigDecimal opening, String direction, BigDecimal qty) {
        BigDecimal movement = qty == null ? BigDecimal.ZERO : qty;
        return AppConstants.Direction.IMPORT.equals(direction) ? opening.add(movement) : opening.subtract(movement);
    }

    /** Mốc vào sổ của một phiếu: thời điểm duyệt + id dòng sổ lớn nhất (phá hòa khi hai phiếu duyệt cùng lúc). */
    private record MovementMark(LocalDateTime approvedAt, Long movementId) {
    }

    /** Mốc vào sổ theo id phiếu (DOC_HEADER_ID); phiếu không có dòng sổ APPROVED thì không có trong kết quả. */
    private Map<Long, MovementMark> movementMarks(Collection<Long> voucherIds) {
        Set<Long> ids = voucherIds.stream().filter(Objects::nonNull).collect(Collectors.toSet());
        if (ids.isEmpty()) {
            return Map.of();
        }
        Map<Long, MovementMark> result = new HashMap<>();
        // Tính tồn — sổ biến động ngoài phạm vi dữ liệu của user vẫn phải đọc (CLAUDE.md §16b)
        for (Object[] row : DataScopeContext.runUnscoped(() -> stockLedgerRepository.approvedMovementMarkRows(ids))) {
            LocalDateTime approvedAt = toLocalDateTime(row[1]);
            if (approvedAt != null && row[2] != null) {
                result.put(((Number) row[0]).longValue(),
                        new MovementMark(approvedAt, ((Number) row[2]).longValue()));
            }
        }
        return result;
    }

    /**
     * Cột TIMESTAMP/DATE của truy vấn native: Hibernate trả {@link java.sql.Timestamp}, {@link java.sql.Date},
     * {@link LocalDateTime} hoặc {@link LocalDate} tùy kiểu cột.
     */
    private static LocalDateTime toLocalDateTime(Object value) {
        if (value instanceof LocalDateTime dateTime) {
            return dateTime;
        }
        if (value instanceof java.sql.Timestamp timestamp) {
            return timestamp.toLocalDateTime();
        }
        if (value instanceof java.sql.Date date) {
            return date.toLocalDate().atStartOfDay();
        }
        if (value instanceof LocalDate date) {
            return date.atStartOfDay();
        }
        return null;
    }

    /**
     * Tồn lũy kế theo (mặt hàng, đơn giá) trong {@code scopeNodes} (Ngăn/Lô của thẻ + nút con) — cùng công thức Thẻ
     * kiểm kê (the-kiem-ke.md §Nguồn dữ liệu): Số dư khởi tạo (Ngày khởi tạo ≤ {@code openingCutoff}) + Σ nhập − Σ xuất
     * các dòng sổ biến động APPROVED tới mốc ({@code asOf}, {@code lastMovementId}) — xem
     * {@link StockLedgerRepository#sumMovementUntilRows}. Khóa đơn giá đã chuẩn hoá {@link #priceKey}.
     */
    private Map<StockKey, BigDecimal> stockUntil(Set<Long> scopeNodes, Collection<Long> goodsIds, LocalDateTime asOf,
                                                 long lastMovementId, LocalDate openingCutoff) {
        Map<StockKey, BigDecimal> result = new HashMap<>();
        Set<Long> goods = goodsIds.stream().filter(Objects::nonNull).collect(Collectors.toSet());
        if (scopeNodes.isEmpty() || goods.isEmpty()) {
            return result;
        }
        // Tính tồn — phiếu ngoài phạm vi dữ liệu của user vẫn phải tính (CLAUDE.md §16b)
        List<StockQtySum> sums = new ArrayList<>(DataScopeContext.runUnscoped(() ->
                stockLedgerRepository.sumMovementUntil(scopeNodes, goods, asOf, lastMovementId)));
        sums.addAll(DataScopeContext.runUnscoped(() ->
                stockLedgerRepository.sumOpeningQtyForGoods(scopeNodes, goods, openingCutoff)));
        for (StockQtySum sum : sums) {
            if (sum.unitPrice() != null && sum.qty() != null) {
                result.merge(new StockKey(sum.goodsId(), priceKey(sum.unitPrice())), sum.qty(), BigDecimal::add);
            }
        }
        return result;
    }

    /**
     * Tồn lưu sẵn ở {@code STOCK_LEDGER.BOOK_QTY} lúc lập thẻ — số dự phòng khi về sau không tính được Tồn từ sổ biến
     * động (phiếu đã hủy), xem {@link #applyLiveStock}. Phiếu đã vào sổ: Tồn tới mốc của chính phiếu. Phiếu duyệt
     * trước khi có sổ biến động: Tồn cuối ngày duyệt ({@code DOC_HEADER.APPROVED_DATE}) rồi cộng/trừ các dòng của thẻ.
     * Đọc từ lịch sử tồn nạp sẵn của lượt Tổng hợp thẻ — không truy vấn theo từng phiếu.
     */
    private List<BigDecimal> stockAtCreation(StockCard card, VoucherData voucher, SummaryContext context) {
        Set<Long> scopeNodes = context.scopes().getOrDefault(card.getWarehouseId(), Set.of());
        List<Long> goodsIds = voucher.lines().stream().map(VoucherLine::goodsId).toList();
        MovementMark mark = context.marks().get(voucher.header().getDocHeaderId());
        List<BigDecimal> result = new ArrayList<>(voucher.lines().size());
        if (mark != null) {
            Map<StockKey, BigDecimal> stock = context.history().until(scopeNodes, goodsIds, mark.approvedAt(),
                    mark.movementId(), mark.approvedAt().toLocalDate());
            for (VoucherLine line : voucher.lines()) {
                result.add(stock.get(new StockKey(line.goodsId(), priceKey(line.unitPrice()))));
            }
            return result;
        }
        LocalDate approvedDate = voucher.header().getApprovedDate() != null ? voucher.header().getApprovedDate()
                : LocalDate.now(ZoneIdConstants.ASIA_HO_CHI_MINH);
        Map<StockKey, BigDecimal> running = context.history().until(scopeNodes, goodsIds,
                approvedDate.plusDays(1).atStartOfDay(), BEFORE_MARK, approvedDate);
        for (VoucherLine line : voucher.lines()) {
            StockKey key = new StockKey(line.goodsId(), priceKey(line.unitPrice()));
            BigDecimal after = applyMovement(running.getOrDefault(key, BigDecimal.ZERO), card.getVoucherDirection(),
                    line.qty());
            running.put(key, after);
            result.add(after);
        }
        return result;
    }

    /**
     * Tích lượng (m²) giải phóng theo id phiếu xuất — xem {@link StockLedgerRepository#releasedUsedAreaRows}. Phiếu
     * không trừ dòng tồn nào mang tích lượng (vd lương thực, muối) thì không có trong kết quả.
     */
    private Map<Long, BigDecimal> releasedUsedAreas(Collection<Long> exportVoucherIds) {
        Map<Long, BigDecimal> result = new HashMap<>();
        for (List<Long> chunk : chunks(new HashSet<>(exportVoucherIds))) {
            // Dòng tồn ngoài phạm vi dữ liệu của user vẫn phải đọc (CLAUDE.md §16b)
            for (Object[] row : DataScopeContext.runUnscoped(() -> stockLedgerRepository.releasedUsedAreaRows(chunk))) {
                if (row[1] != null) {
                    result.put(((Number) row[0]).longValue(), (BigDecimal) row[1]);
                }
            }
        }
        return result;
    }

    /** Oracle giới hạn 1000 phần tử mỗi danh sách IN (ORA-01795). */
    private static final int IN_LIST_CHUNK = 900;

    private static List<List<Long>> chunks(Collection<Long> ids) {
        List<Long> all = new ArrayList<>(ids);
        List<List<Long>> result = new ArrayList<>();
        for (int i = 0; i < all.size(); i += IN_LIST_CHUNK) {
            result.add(all.subList(i, Math.min(all.size(), i + IN_LIST_CHUNK)));
        }
        return result;
    }

    /**
     * Nạp lịch sử tồn của mọi nút kho trong {@code scopes} × {@code goodsIds} — 2-3 truy vấn cho cả trang / cả lượt Tổng
     * hợp thẻ thay vì 2-3 truy vấn MỖI THẺ (N+1). {@code withUnmarkedCards}: thêm phần phiếu chưa vào sổ biến động
     * (đọc từ dòng thẻ còn hiệu lực) — cần khi tính Tồn lúc đọc, không cần khi lập thẻ.
     */
    private StockHistory stockHistory(Map<Long, Set<Long>> scopes, Collection<Long> goodsIds, boolean withUnmarkedCards) {
        StockHistory history = new StockHistory();
        Set<Long> nodes = scopes.values().stream().flatMap(Set::stream).collect(Collectors.toSet());
        Set<Long> goods = goodsIds.stream().filter(Objects::nonNull).collect(Collectors.toSet());
        if (nodes.isEmpty() || goods.isEmpty()) {
            return history;
        }
        // Tính tồn — sổ biến động / thẻ ngoài phạm vi dữ liệu của user vẫn phải tính (CLAUDE.md §16b)
        for (List<Long> nodeChunk : chunks(nodes)) {
            for (List<Long> goodsChunk : chunks(goods)) {
                DataScopeContext.runUnscoped(() -> stockLedgerRepository.movementHistoryRows(nodeChunk, goodsChunk))
                        .forEach(history::addMovement);
                DataScopeContext.runUnscoped(() -> stockLedgerRepository.openingHistoryRows(nodeChunk, goodsChunk))
                        .forEach(history::addOpening);
                if (withUnmarkedCards) {
                    DataScopeContext.runUnscoped(() -> stockLedgerRepository.unmarkedCardHistoryRows(nodeChunk,
                                    goodsChunk, AppConstants.ApprovalStatus.APPROVED,
                                    AppConstants.ApprovalStatus.CANCELLED))
                            .forEach(history::addUnmarked);
                }
            }
        }
        return history;
    }

    /**
     * Lịch sử tồn đã nạp ({@link #stockHistory}), cộng dồn trong bộ nhớ theo mốc của từng thẻ — cùng điều kiện với
     * {@link #stockUntil} (dòng sổ biến động APPROVED duyệt trước mốc, hoặc cùng mốc mà id ≤ id mốc; số dư khởi tạo có
     * Ngày khởi tạo ≤ ngày mốc) và với phần phiếu chưa vào sổ ({@link StockLedgerRepository#unmarkedCardHistoryRows}).
     */
    private static final class StockHistory {

        private record Movement(Long goodsId, BigDecimal price, LocalDateTime approvedAt, long movementId,
                                BigDecimal qty) {
        }

        private record Dated(Long goodsId, BigDecimal price, LocalDateTime at, long voucherId, BigDecimal qty) {
        }

        private final Map<Long, List<Movement>> movements = new HashMap<>();
        private final Map<Long, List<Dated>> openings = new HashMap<>();
        private final Map<Long, List<Dated>> unmarked = new HashMap<>();

        /** {@code [WAREHOUSE_ID, GOODS_ID, đơn giá, APPROVED_AT, MOVEMENT_ID, Σ QTY]} */
        void addMovement(Object[] row) {
            LocalDateTime at = toLocalDateTime(row[3]);
            if (row[0] == null || row[1] == null || row[2] == null || at == null || row[4] == null || row[5] == null) {
                return;
            }
            movements.computeIfAbsent(longOf(row[0]), id -> new ArrayList<>()).add(new Movement(longOf(row[1]),
                    priceKey(decimalOf(row[2])), at, longOf(row[4]), decimalOf(row[5])));
        }

        /** {@code [WAREHOUSE_ID, GOODS_ID, UNIT_PRICE, OPENING_DATE, Σ OPENING_QTY]} */
        void addOpening(Object[] row) {
            add(openings, row[0], row[1], row[2], row[3], null, row[4]);
        }

        /** {@code [WAREHOUSE_ID, GOODS_ID, UNIT_PRICE, ngày duyệt, DOC_HEADER_ID, Σ QTY]} */
        void addUnmarked(Object[] row) {
            add(unmarked, row[0], row[1], row[2], row[3], row[4], row[5]);
        }

        private static void add(Map<Long, List<Dated>> target, Object warehouseId, Object goodsId, Object price,
                                Object at, Object voucherId, Object qty) {
            LocalDateTime time = toLocalDateTime(at);
            if (warehouseId == null || goodsId == null || price == null || time == null || qty == null) {
                return;
            }
            target.computeIfAbsent(longOf(warehouseId), id -> new ArrayList<>()).add(new Dated(longOf(goodsId),
                    priceKey(decimalOf(price)), time, voucherId == null ? 0L : longOf(voucherId), decimalOf(qty)));
        }

        /** Tồn theo (mặt hàng, đơn giá) trong {@code scopeNodes} tới mốc — xem {@link #stockUntil}. */
        Map<StockKey, BigDecimal> until(Set<Long> scopeNodes, Collection<Long> goodsIds, LocalDateTime asOf,
                                        long lastMovementId, LocalDate openingCutoff) {
            Map<StockKey, BigDecimal> result = new HashMap<>();
            Set<Long> goods = goodsIds.stream().filter(Objects::nonNull).collect(Collectors.toSet());
            LocalDateTime openingLimit = openingCutoff.atStartOfDay();
            for (Long node : scopeNodes) {
                for (Movement m : movements.getOrDefault(node, List.of())) {
                    boolean before = m.approvedAt().isBefore(asOf)
                            || (m.approvedAt().isEqual(asOf) && m.movementId() <= lastMovementId);
                    if (before && goods.contains(m.goodsId())) {
                        result.merge(new StockKey(m.goodsId(), m.price()), m.qty(), BigDecimal::add);
                    }
                }
                for (Dated o : openings.getOrDefault(node, List.of())) {
                    if (!o.at().isAfter(openingLimit) && goods.contains(o.goodsId())) {
                        result.merge(new StockKey(o.goodsId(), o.price()), o.qty(), BigDecimal::add);
                    }
                }
            }
            return result;
        }

        /**
         * Cộng vào {@code stock} số lượng các phiếu chưa vào sổ biến động duyệt trước ngày {@code approvedDate} (cùng
         * ngày thì id phiếu ≤ {@code voucherId}) — gồm chính phiếu đó.
         */
        void addUnmarkedUntil(Map<StockKey, BigDecimal> stock, Set<Long> scopeNodes, Collection<Long> goodsIds,
                              LocalDate approvedDate, long voucherId) {
            Set<Long> goods = goodsIds.stream().filter(Objects::nonNull).collect(Collectors.toSet());
            LocalDateTime day = approvedDate.atStartOfDay();
            for (Long node : scopeNodes) {
                for (Dated u : unmarked.getOrDefault(node, List.of())) {
                    boolean before = u.at().isBefore(day) || (u.at().isEqual(day) && u.voucherId() <= voucherId);
                    if (before && goods.contains(u.goodsId())) {
                        stock.merge(new StockKey(u.goodsId(), u.price()), u.qty(), BigDecimal::add);
                    }
                }
            }
        }

        private static long longOf(Object value) {
            return ((Number) value).longValue();
        }

        private static BigDecimal decimalOf(Object value) {
            return value instanceof BigDecimal decimal ? decimal : new BigDecimal(value.toString());
        }
    }

    private Map<Long, Goods> goodsByIds(Collection<Long> goodsIds) {
        Set<Long> ids = goodsIds.stream().filter(Objects::nonNull).collect(Collectors.toSet());
        return ids.isEmpty() ? Map.of()
                : goodsRepository.findAllById(ids).stream()
                        .collect(Collectors.toMap(Goods::getGoodsId, Function.identity(), (a, b) -> a));
    }

    private static Long parseLong(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return Long.valueOf(value.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static BigDecimal parseDecimal(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return new BigDecimal(value.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static BinCardFilterRequest filterOf(SearchRequest<BinCardFilterRequest> request) {
        return request != null && request.getFilter() != null ? request.getFilter() : new BinCardFilterRequest();
    }

    private static Sort sortOf(SearchRequest<BinCardFilterRequest> request) {
        if (request != null && !CollectionUtils.isEmpty(request.getSorts())) {
            return JpaOrderUtils.buildSort(request.getSorts());
        }
        return Sort.by(Sort.Direction.DESC, "stockCardId");
    }

    private Specification<StockCard> buildSpec(BinCardFilterRequest filter) {
        return StockCardSpecification.hasCardType(CARD_TYPE)
                // Theo dòng chi tiết: thẻ nhiều mặt hàng hiện đủ ở mọi loại hàng của nó
                .and(StockCardSpecification.hasGoodsCategory(filter.getGoodsCategoryId()))
                .and(StockCardSpecification.hasApprovalStatus(filter.getApprovalStatus()))
                .and(BinCardSpecification.hasVoucherDirection(filter.getVoucherDirection()))
                .and(BinCardSpecification.voucherNoLike(filter.getVoucherNo()))
                .and(BinCardSpecification.cardDateFrom(filter.getCardDateFrom()))
                .and(BinCardSpecification.cardDateTo(filter.getCardDateTo()))
                .and(StockCardSpecification.hasLineGoodsName(filter.getGoodsName()))
                .and(BinCardSpecification.keywordLike(filter.getKeyword()))
                // Đơn vị/vị trí lưu kho (the-kho.md §Tìm kiếm, BA chốt vòng 8): nút đã chọn + mọi nút con
                .and(filter.getWarehouseId() == null ? null
                        : BinCardSpecification.hasWarehouseIn(tree.nodesUnder(filter.getWarehouseId())));
    }

    /** Map + gắn lưới chi tiết + thông tin phiếu (phần còn tra được) + tên các cấp kho (batch, không N+1). */
    private List<BinCardDto> enrich(List<StockCard> cards) {
        if (cards.isEmpty()) {
            return List.of();
        }
        List<Long> ids = cards.stream().map(StockCard::getStockCardId).toList();
        Map<Long, List<StockLedger>> linesByCard = stockLedgerRepository.findByStockCardIdInOrderByLedgerIdAsc(ids)
                .stream()
                .collect(Collectors.groupingBy(StockLedger::getStockCardId));
        Map<String, DocHeader> vouchers = vouchersOf(cards);
        Map<Long, Map<String, String>> voucherAttrs = workflow.getAttrsByDocHeaderIds(
                vouchers.values().stream().map(DocHeader::getDocHeaderId).distinct().toList());
        // Số / Ngày hợp đồng lấy từ dữ liệu tích hợp theo số hợp đồng của các phiếu trên trang này.
        Map<String, SyncContractDto> contractByNo = syncService.findContractsByNo(
                vouchers.values().stream().map(DocHeader::getContractNo).toList());
        // Chỉ nạp chuỗi tổ tiên của các nút kho trên trang này, không tải cả bảng WAREHOUSE
        List<Long> cardWarehouseIds = cards.stream().map(StockCard::getWarehouseId).filter(Objects::nonNull).toList();
        Map<Long, Warehouse> warehouses = tree.ancestorsOf(cardWarehouseIds);
        Map<Long, String> budgetRelCodeByBranchWarehouseId = tree.budgetRelCodeByBranch(cardWarehouseIds, warehouses);
        // Tồn tính lúc đọc (the-kho.md §Vai trò của thẻ) — mốc vào sổ của phiếu từng thẻ, một truy vấn cho cả trang
        Map<Long, MovementMark> marks = movementMarks(vouchers.values().stream().map(DocHeader::getDocHeaderId).toList());
        Map<Long, BigDecimal> releasedAreas = releasedUsedAreas(vouchers.values().stream()
                .filter(voucher -> AppConstants.Direction.EXPORT.equals(voucher.getDirection()))
                .map(DocHeader::getDocHeaderId).toList());
        // Lịch sử tồn của mọi Ngăn/Lô trên trang nạp MỘT lần (cây + 3 truy vấn), cộng dồn trong bộ nhớ theo mốc từng
        // thẻ — trước đây mỗi thẻ 4-5 truy vấn (N+1)
        Map<Long, Set<Long>> scopes = tree.nodesUnderEach(cardWarehouseIds);
        StockHistory history = stockHistory(scopes, linesByCard.values().stream().flatMap(List::stream)
                .map(StockLedger::getGoodsId).toList(), true);

        Map<String, String> unitNames = unitNameLookup.names();
        List<BinCardDto> result = new ArrayList<>(cards.size());
        for (StockCard card : cards) {
            BinCardDto dto = binCardMapper.toDto(card);
            dto.setCancellable(StockCardWorkflowSupport.cancellable(card));
            applyLines(dto, card, linesByCard.getOrDefault(card.getStockCardId(), Collections.emptyList()), unitNames);

            DocHeader voucher = vouchers.get(voucherKey(card.getVoucherDirection(), card.getVoucherNo()));
            if (voucher != null) {
                applyVoucher(dto, voucher, voucherAttrs, contractByNo, releasedAreas);
                MovementMark mark = marks.get(voucher.getDocHeaderId());
                dto.setVoucherApprovedAt(mark == null ? null : mark.approvedAt());
                dto.setVoucherApprovedDate(voucher.getApprovedDate());
                // Ngày = ngày nhập/xuất của phiếu, giờ = giờ duyệt (the-kho.md STT 7; prototype formatNgayGio)
                dto.setVoucherIoDateTime(mark == null || dto.getVoucherIoDate() == null ? null
                        : dto.getVoucherIoDate().atTime(mark.approvedAt().toLocalTime()));
                applyLiveStock(dto, card, voucher, mark, scopes.getOrDefault(card.getWarehouseId(), Set.of()),
                        history);
            }

            Warehouse node = card.getWarehouseId() == null ? null : warehouses.get(card.getWarehouseId());
            if (node != null) {
                applyWarehouse(dto, node, warehouses, budgetRelCodeByBranchWarehouseId);
            }
            result.add(dto);
        }
        return result;
    }

    private void applyLines(BinCardDto dto, StockCard card, List<StockLedger> ledgers, Map<String, String> unitNames) {
        List<BinCardLineDto> lines = new ArrayList<>(ledgers.size());
        for (StockLedger ledger : ledgers) {
            BinCardLineDto line = binCardMapper.toLineDto(ledger);
            line.setUomName(UnitNameLookup.name(unitNames, line.getUom()));
            line.setQty(ledger.getInQty() != null ? ledger.getInQty() : ledger.getOutQty());
            line.setUnitPrice(ledger.getUnitPrice() != null ? ledger.getUnitPrice() : card.getUnitPrice());
            lines.add(line);
        }
        dto.setLines(lines);
        if (!lines.isEmpty()) {
            // Thẻ nhiều dòng hàng: Tên hàng/ĐVT gộp các giá trị khác nhau; Đơn giá/SL/Tồn FE tự nối theo từng dòng
            dto.setGoodsName(distinctJoined(lines, BinCardLineDto::getGoodsName));
            dto.setUom(distinctJoined(lines, BinCardLineDto::getUom));
            dto.setUomName(distinctJoined(lines, BinCardLineDto::getUomName));
            dto.setQty(lines.get(0).getQty());
            dto.setStockQty(lines.get(0).getStockQty());
        }
    }

    /**
     * Ghi đè Tồn của từng dòng bằng Tồn tính lúc đọc — phiếu trước bị hủy thì Tồn tự tính lại:
     * <ul>
     *   <li>Phiếu đã vào sổ biến động: tồn tới mốc vào sổ của phiếu.</li>
     *   <li>Phiếu Đã duyệt nhưng chưa có dòng sổ (duyệt trước khi có sổ biến động), thẻ chưa Đã hủy: sổ + số dư khởi
     *       tạo tới cuối ngày duyệt, cộng dồn số lượng các phiếu cùng loại cũng chưa vào sổ duyệt trước (cùng ngày thì
     *       theo DOC_HEADER_ID) và chính phiếu này — không để mỗi thẻ chỉ có số của riêng nó.</li>
     * </ul>
     * Còn lại (thẻ Đã hủy, phiếu đã hủy) hoặc dòng không khớp khóa (mặt hàng, đơn giá) nào thì giữ
     * {@code BOOK_QTY} đã lưu lúc lập thẻ. Số liệu đọc từ {@code history} nạp sẵn cho cả trang.
     */
    private static void applyLiveStock(BinCardDto dto, StockCard card, DocHeader voucher, MovementMark mark,
                                       Set<Long> scopeNodes, StockHistory history) {
        if (dto.getLines() == null || dto.getLines().isEmpty()) {
            return;
        }
        List<Long> goodsIds = dto.getLines().stream().map(BinCardLineDto::getGoodsId).toList();
        Map<StockKey, BigDecimal> stock;
        if (mark != null) {
            stock = history.until(scopeNodes, goodsIds, mark.approvedAt(), mark.movementId(),
                    mark.approvedAt().toLocalDate());
        } else if (!AppConstants.ApprovalStatus.CANCELLED.equals(card.getApprovalStatus())
                && AppConstants.ApprovalStatus.APPROVED.equals(voucher.getApprovalStatus())) {
            LocalDate approvedDate = voucher.getApprovedDate() != null ? voucher.getApprovedDate()
                    : LocalDate.now(ZoneIdConstants.ASIA_HO_CHI_MINH);
            stock = history.until(scopeNodes, goodsIds, approvedDate.plusDays(1).atStartOfDay(), BEFORE_MARK,
                    approvedDate);
            history.addUnmarkedUntil(stock, scopeNodes, goodsIds, approvedDate, voucher.getDocHeaderId());
        } else {
            return;
        }
        for (BinCardLineDto line : dto.getLines()) {
            BigDecimal live = stock.get(new StockKey(line.getGoodsId(), priceKey(line.getUnitPrice())));
            if (live != null) {
                line.setStockQty(live);
            }
        }
        dto.setStockQty(dto.getLines().get(0).getStockQty());
    }

    private void applyVoucher(BinCardDto dto, DocHeader voucher, Map<Long, Map<String, String>> voucherAttrs,
                              Map<String, SyncContractDto> contractByNo, Map<Long, BigDecimal> releasedAreas) {
        dto.setVoucherId(voucher.getDocHeaderId());
        // Hai ngày KHÔNG lưu ở thẻ: đọc thẳng từ phiếu nhập hàng (xem voucherDatesOf).
        VoucherDates dates = voucherDatesOf(voucher, voucherAttrs.getOrDefault(voucher.getDocHeaderId(), Map.of()));
        dto.setVoucherDate(dates.voucherDate());
        dto.setVoucherIoDate(dates.ioDate());
        // Không khớp hợp đồng tích hợp thì để trống cả số lẫn ngày — không dùng bản sao trên phiếu.
        SyncContractDto contract = contractOf(contractByNo, voucher.getContractNo());
        dto.setContractNo(contract == null ? null : contract.getContractNo());
        dto.setContractDate(contract == null ? null : contract.getContractSignDate());
        // Tích lượng kho sử dụng (m²), chỉ hàng vật tư (the-kho.md, BA chốt vòng 9): thẻ nhập = tích lượng phiếu nhập
        // ghi; thẻ xuất = phần GIẢI PHÓNG theo tỷ lệ số lượng xuất (releasedUsedAreas)
        if (AppConstants.Direction.IMPORT.equals(voucher.getDirection())) {
            dto.setUsedArea(parseDecimal(voucherAttrs.getOrDefault(voucher.getDocHeaderId(), Map.of())
                    .get(IMPORT_USED_AREA_KEY)));
        } else {
            dto.setUsedArea(releasedAreas.get(voucher.getDocHeaderId()));
        }
        // GOODS_CATEGORY_ID không còn trên DOC_HEADER (đẩy xuống DOC_ATTR) — lọc Loại hàng đi qua
        // dòng chi tiết, xem StockCardSpecification.hasGoodsCategory.
    }

    private void applyWarehouse(BinCardDto dto, Warehouse node, Map<Long, Warehouse> warehouses,
                                       Map<Long, String> budgetRelCodeByBranchWarehouseId) {
        dto.setBranchName(nameAt(node, warehouses, WarehouseTreeHelper.BRANCH));
        dto.setSiteName(nameAt(node, warehouses, WarehouseTreeHelper.SITE));
        Warehouse site = nodeAt(node, warehouses, WarehouseTreeHelper.SITE);
        dto.setSiteCode(site == null ? null : site.getCode());
        dto.setBuildingName(nameAt(node, warehouses, WarehouseTreeHelper.BUILDING));
        dto.setCompartmentName(nameAt(node, warehouses, WarehouseTreeHelper.COMPARTMENT));
        dto.setLotName(nameAt(node, warehouses, WarehouseTreeHelper.LOT));
        dto.setSiteId(idAt(node, warehouses, WarehouseTreeHelper.SITE));
        dto.setBuildingId(idAt(node, warehouses, WarehouseTreeHelper.BUILDING));
        dto.setCompartmentId(idAt(node, warehouses, WarehouseTreeHelper.COMPARTMENT));
        dto.setLotId(idAt(node, warehouses, WarehouseTreeHelper.LOT));
        Long branchWarehouseId = idAt(node, warehouses, WarehouseTreeHelper.BRANCH);
        dto.setBudgetRelCode(budgetRelCodeByBranchWarehouseId.get(branchWarehouseId));
    }

    /**
     * Phiếu gắn với các thẻ, key = chiều|số phiếu (UNIQUE (DIRECTION, DOC_NO) bên DOC_HEADER). Chỉ dùng để ĐỌC cho
     * enrich: ngày/hợp đồng theo phiếu và mốc vào sổ để tính Tồn ({@link #applyLiveStock}).
     */
    private Map<String, DocHeader> vouchersOf(List<StockCard> cards) {
        Set<String> docNos = cards.stream()
                .map(StockCard::getVoucherNo)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        if (docNos.isEmpty()) {
            return Map.of();
        }
        List<DocHeader> vouchers = docHeaderRepository.findAll(BinCardSpecification.voucherDocNoIn(docNos));
        return vouchers.stream().collect(Collectors.toMap(
                v -> voucherKey(v.getDirection(), v.getDocNo()), Function.identity(), (a, b) -> a));
    }

    private static String distinctJoined(List<BinCardLineDto> lines, Function<BinCardLineDto, String> field) {
        return lines.stream().map(field).filter(Objects::nonNull).distinct().collect(Collectors.joining("; "));
    }

    private static String voucherKey(String direction, String docNo) {
        return direction + "|" + docNo;
    }

    /** Hợp đồng tích hợp theo số hợp đồng của phiếu; số trống thì không tra ({@code Map.of()} bất biến ném NPE với key null). */
    private static SyncContractDto contractOf(Map<String, SyncContractDto> contractByNo, String contractNo) {
        return contractNo == null ? null : contractByNo.get(contractNo);
    }

    /** Văn bản để xem/in: bản đã lưu lúc Gửi duyệt nếu có, không thì sinh từ dữ liệu hiện tại. */
    @Override
    @Transactional(readOnly = true)
    public RenderedFile viewDocument(Long cardId) {
        Optional<FileDownloadDto> stored = findStored(cardId);
        if (stored.isPresent()) {
            return new RenderedFile(stored.get().getContent(), stored.get().getFileName());
        }
        return renderDocument(cardId);
    }

    /** Sinh PDF từ dữ liệu hiện tại, không lưu. */
    private RenderedFile renderDocument(Long cardId) {
        BinCardDto card = findBinCard(cardId);
        try {
            byte[] pdf = documentGenerator.fillToPdf(loadTemplate(), buildFillData(card), fileName(card));
            return new RenderedFile(pdf, fileName(card));
        } catch (ValidationException e) {
            throw e;
        } catch (Exception e) {
            log.error("Không sinh được văn bản thẻ kho: id={}", cardId, e);
            throw new IllegalStateException(messageHelper.getMessage("binCard.render.failed"), e);
        }
    }

    /** Sinh rồi lưu vào quản lý văn bản, nối với thẻ qua DOCUMENT_LINK. */
    @Override
    public void renderAndStoreDocument(Long cardId) {
        RenderedFile file = renderDocument(cardId);
        documentService.uploadAndLinkDocument(
                List.of(new BytesMultipartFile(file.fileName(), file.content())),
                file.fileName(), DOCUMENT_TYPE,
                AppConstants.DocOwnerTable.STOCK_CARD, cardId, AppConstants.DocLinkRole.GENERATED_DOCUMENT);
        log.info("Đã lưu văn bản thẻ kho: id={}, file={}", cardId, file.fileName());
    }

    private Optional<FileDownloadDto> findStored(Long cardId) {
        return documentService.getFilesByObjectAndRole(AppConstants.DocOwnerTable.STOCK_CARD, cardId,
                        AppConstants.DocLinkRole.GENERATED_DOCUMENT).stream()
                .map(DocumentFileRes::getFileId)
                .filter(Objects::nonNull)
                .max(Comparator.naturalOrder())
                .flatMap(documentService::getFileContentForDownload);
    }

    /**
     * Mẫu .docx lấy từ kho lưu trữ file theo {@code DOC_TYPE.TEMPLATE_PATH} của loại chứng từ Thẻ kho — cùng cách
     * config-engine-service nạp mẫu cho biên bản. Chưa gắn đường dẫn hoặc không có tệp thì báo rõ, không
     * dùng bản dự phòng.
     */
    private byte[] loadTemplate() {
        String path = docTypeRepository.findFirstByDocTypeCode(DOC_TYPE_CODE)
                .map(DocType::getTemplatePath)
                .filter(p -> !p.isBlank())
                .map(String::trim)
                .orElseThrow(() -> new ValidationException(messageHelper.getMessage("binCard.render.templateMissing")));
        byte[] bytes = fileStorageManager.getDefault().get(null, path);
        if (bytes == null) {
            log.error("Mẫu in thẻ kho không tồn tại trên kho lưu trữ: {}", path);
            throw new ValidationException(messageHelper.getMessage("binCard.render.templateMissing"));
        }
        return bytes;
    }

    private static String fileName(BinCardDto card) {
        return "the-kho-" + (card.getCardNo() == null ? card.getStockCardId() : card.getCardNo()) + ".pdf";
    }

    // ==== Xem văn bản S21-H: dữ liệu điền mẫu ====

    /**
     * Điền mẫu cùng cách {@code bin-card-print-dialog} ở FE dựng bản in (prototype S21-H) để bản PDF lưu và bản
     * xem trên màn là một: ô thiếu dữ liệu in dòng chấm, Tồn cộng thẳng các dòng không quy đổi ĐVT.
     */
    private DocxFillData buildFillData(BinCardDto card) {
        List<BinCardLineDto> lines = printedLines(card.getLines());
        // FE coi chưa có Loại phiếu là Nhập
        boolean isImport = !AppConstants.Direction.EXPORT.equals(card.getVoucherDirection());

        BigDecimal openingTotal = BigDecimal.ZERO;
        BigDecimal qtyTotal = BigDecimal.ZERO;
        BigDecimal stockTotal = BigDecimal.ZERO;
        for (BinCardLineDto line : lines) {
            openingTotal = openingTotal.add(opening(line, isImport));
            qtyTotal = qtyTotal.add(orZero(line.getQty()));
            stockTotal = stockTotal.add(orZero(line.getStockQty()));
        }

        DocxFillData data = headerFillData(card, lines);

        data.addRow(row(new LedgerRow("", "", "", "", messageHelper.getMessage("binCard.render.opening"), "", "", "",
                num(openingTotal))));

        addMovementRows(data, card, lines, isImport);

        data.addRow(row(new LedgerRow("", "", "", "", messageHelper.getMessage("binCard.render.totalMovement"), "",
                isImport ? num(qtyTotal) : "", isImport ? "" : num(qtyTotal), num(stockTotal))));
        // Kiểm kê cuối kỳ = Thẻ kiểm kê Đã duyệt gần nhất (the-kho.md, BA chốt vòng 8-9), không có thì để trống
        data.addRow(row(new LedgerRow("", "", "", "", messageHelper.getMessage("binCard.render.closingCount"), "", "", "",
                num(card.getClosingCountQty()))));
        return data;
    }

    /**
     * Dòng in trên S21-H: mẫu chỉ có MỘT dòng "Tên vật liệu" nên in mặt hàng ĐẦU của thẻ (prototype lấy
     * {@code hangHoa[0]}); mặt hàng đó nhiều đơn giá thì giữ đủ các dòng của nó. Mặt hàng khác trên thẻ không in.
     * Phải trùng {@code printedLines} của {@code bin-card-print-dialog} ở FE.
     */
    private static List<BinCardLineDto> printedLines(List<BinCardLineDto> lines) {
        if (lines == null || lines.isEmpty()) {
            return List.of();
        }
        Long firstGoodsId = lines.get(0).getGoodsId();
        return lines.stream().filter(line -> Objects.equals(line.getGoodsId(), firstGoodsId)).toList();
    }

    private static DocxFillData headerFillData(BinCardDto card, List<BinCardLineDto> lines) {
        String codes = distinct(lines, BinCardLineDto::getGoodsCode);
        String lot = card.getLotName();
        return DocxFillData.create()
                .put("DON_VI", dots(card.getBranchName(), DOTS_LONG))
                .put("MA_QHNS", dots(card.getBudgetRelCode(), DOTS_LONG))
                .put("DIEM_KHO", dots(card.getSiteName(), DOTS_LONG))
                // Mã Điểm kho cho dòng "Điểm kho: mã — tên" (prototype); mẫu .docx dùng {DIEM_KHO_MA} khi được cập nhật
                .put("DIEM_KHO_MA", dots(card.getSiteCode(), DOTS))
                .put("KHO_NGAN_LO", "(Kho " + dots(card.getBuildingName(), "...") + " ngăn "
                        + dots(card.getCompartmentName(), "...") + (blank(lot) ? "" : " — " + lot) + ")")
                .put("NGAY_LAP_THE", dots(date(card.getCardDate()), DOTS_LONG))
                // Một thẻ in một tờ (prototype "Số tờ: 01")
                .put("SO_TO", "01")
                .put("TEN_HANG", dots(distinct(lines, BinCardLineDto::getGoodsName), DOTS_LONG)
                        + (codes.isEmpty() ? "" : " — Ký hiệu: " + codes))
                .put("QUY_CACH", "Đúng quy định tại HĐ số " + dots(card.getContractNo(), DOTS) + " ngày "
                        + dots(date(card.getContractDate()), DOTS) + ", phụ lục hợp đồng kèm theo.")
                .put("DVT", dots(distinct(lines, BinCardLineDto::getUomName), DOTS))
                .put("GHI_CHU_DIEN_GIAI", blank(card.getDescription()) ? "" : "- Diễn giải: " + card.getDescription())
                .put("KEEPER", card.getKeeper() == null ? "" : card.getKeeper())
                .put("YEAR", String.valueOf(LocalDate.now(ZoneIdConstants.ASIA_HO_CHI_MINH).getYear()));
    }

    private void addMovementRows(DocxFillData data, BinCardDto card, List<BinCardLineDto> lines, boolean isImport) {
        String movement = messageHelper.getMessage(
                isImport ? "binCard.ledger.description.import" : "binCard.ledger.description.export",
                card.getVoucherNo() == null ? "" : card.getVoucherNo()).trim();
        for (BinCardLineDto line : lines) {
            String qty = num(line.getQty());
            // Cột Chứng từ – Ngày tháng (B) = ngày nhập/xuất như cột F (prototype `ngayCt`)
            data.addRow(row(new LedgerRow("", date(card.getVoucherIoDate()),
                    isImport ? nullToEmpty(card.getVoucherNo()) : "", isImport ? "" : nullToEmpty(card.getVoucherNo()),
                    movement,
                    date(card.getVoucherIoDate()),
                    isImport ? qty : "", isImport ? "" : qty, num(line.getStockQty()))));
        }
    }

    /** Tồn trước phát sinh = Tồn sau ∓ số lượng của dòng. */
    private static BigDecimal opening(BinCardLineDto line, boolean isImport) {
        BigDecimal after = orZero(line.getStockQty());
        BigDecimal qty = orZero(line.getQty());
        return isImport ? after.subtract(qty) : after.add(qty);
    }

    private static BigDecimal orZero(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    private static boolean blank(String value) {
        return value == null || value.isBlank();
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }

    /** Giá trị trống in dòng chấm như bản in trên FE. */
    private static String dots(String value, String placeholder) {
        return blank(value) ? placeholder : value;
    }

    /** Giá trị một dòng sổ trên bản in. */
    private record LedgerRow(String bookDate, String voucherDate, String importNo, String exportNo,
                             String description, String ioDate, String inQty, String outQty, String stock) {
    }

    private static Map<String, String> row(LedgerRow v) {
        Map<String, String> row = new LinkedHashMap<>();
        row.put("R_NGAY_GHI_SO", v.bookDate());
        row.put("R_CT_NGAY", v.voucherDate());
        row.put("R_SO_NHAP", v.importNo());
        row.put("R_SO_XUAT", v.exportNo());
        row.put("R_DIEN_GIAI", v.description());
        row.put("R_NGAY_NX", v.ioDate());
        row.put("R_SL_NHAP", v.inQty());
        row.put("R_SL_XUAT", v.outQty());
        row.put("R_TON", v.stock());
        // Cột ký tay thủ công trên bản in giấy S21-H — không có dữ liệu điện tử để điền.
        row.put("R_KY", "");
        return row;
    }

    private static String distinct(List<BinCardLineDto> lines,
                                   java.util.function.Function<BinCardLineDto, String> field) {
        Set<String> values = new LinkedHashSet<>();
        for (BinCardLineDto line : lines) {
            String value = field.apply(line);
            if (value != null && !value.isBlank()) {
                values.add(value);
            }
        }
        return String.join("; ", new ArrayList<>(values));
    }

    private static String date(LocalDate value) {
        return value == null ? "" : DATE.format(value);
    }

    /** Số theo định dạng vi-VN, tối đa 3 chữ số thập phân — cùng {@code formatQty} ở FE. */
    private static String num(BigDecimal value) {
        if (value == null) {
            return "";
        }
        NumberFormat format = NumberFormat.getNumberInstance(Locale.forLanguageTag("vi-VN"));
        format.setMaximumFractionDigits(3);
        return format.format(value);
    }


    /** MultipartFile trên bộ nhớ để dùng lại đường upload của quản lý văn bản. */
    private record BytesMultipartFile(String name, byte[] bytes) implements MultipartFile {

        @Override
        public boolean equals(Object o) {
            return o instanceof BytesMultipartFile(String otherName, byte[] otherBytes)
                    && Objects.equals(name, otherName)
                    && Arrays.equals(bytes, otherBytes);
        }

        @Override
        public int hashCode() {
            return 31 * Objects.hashCode(name) + Arrays.hashCode(bytes);
        }

        @Override
        public String toString() {
            return "BytesMultipartFile[name=" + name + ", bytes=" + Arrays.toString(bytes) + "]";
        }

        @Override
        public String getName() {
            return "file";
        }

        @Override
        public String getOriginalFilename() {
            return name;
        }

        @Override
        public String getContentType() {
            return "application/pdf";
        }

        @Override
        public boolean isEmpty() {
            return bytes.length == 0;
        }

        @Override
        public long getSize() {
            return bytes.length;
        }

        @Override
        public byte[] getBytes() {
            return bytes;
        }

        @Override
        public InputStream getInputStream() {
            return new ByteArrayInputStream(bytes);
        }

        @Override
        public void transferTo(java.io.File dest) throws IOException {
            java.nio.file.Files.write(dest.toPath(), bytes);
        }
    }
}
