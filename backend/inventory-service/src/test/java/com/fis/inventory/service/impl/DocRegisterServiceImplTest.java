package com.fis.inventory.service.impl;

import com.fis.common.enums.SortDirection;
import com.fis.common.model.Pagination;
import com.fis.common.model.SortField;
import com.fis.common.model.request.SearchRequest;
import com.fis.core.helper.MessageHelper;
import com.fis.core.util.CoreUtils;
import com.fis.inventory.dto.DocRegisterAttachmentDto;
import com.fis.inventory.dto.DocRegisterDto;
import com.fis.inventory.dto.DocRegisterImportResultDto;
import com.fis.inventory.dto.DocRegisterOptionsDto;
import com.fis.inventory.dto.DocRegisterTreeDto;
import com.fis.inventory.entity.DocRegister;
import com.fis.inventory.entity.Document;
import com.fis.inventory.entity.DocumentFile;
import com.fis.inventory.entity.DocumentLink;
import com.fis.inventory.entity.Goods;
import com.fis.inventory.entity.GoodsCategory;
import com.fis.inventory.entity.Warehouse;
import com.fis.inventory.model.mapper.DocRegisterMapperImpl;
import com.fis.inventory.model.request.DocRegisterFilterRequest;
import com.fis.inventory.model.response.DocumentRes;
import com.fis.inventory.repository.DocRegisterRepository;
import com.fis.inventory.repository.DocumentFileRepository;
import com.fis.inventory.repository.DocumentLinkRepository;
import com.fis.inventory.repository.DocumentRepository;
import com.fis.inventory.repository.GoodsCategoryRepository;
import com.fis.inventory.repository.GoodsRepository;
import com.fis.inventory.repository.WarehouseRepository;
import com.fis.inventory.service.DocumentService;
import com.fis.inventory.service.impl.DocRegisterExcelHelper.ImportColumn;
import jakarta.validation.ValidationException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.TransactionStatus;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit test nghiệp vụ màn "Quản lý chứng thư": validate, trùng số, Chi cục + Điểm kho theo tài khoản, xóa mềm, chặn sửa
 * bản ghi Hết hiệu lực, đồng bộ tệp đính kèm, cây số lượng, phân trang 1-based, nhập từ file (từng dòng một giao dịch).
 *
 * <p>Không dựng Spring, không cần DB: mock repository, dùng mapper MapStruct thật. Câu thông báo trả về dạng
 * {@code <khóa>[<tham số>]} để test khẳng định đúng KHÓA message mà không phụ thuộc chữ tiếng Việt.</p>
 */
class DocRegisterServiceImplTest {

    private static final String USER = "admin_dtnn";
    private static final long CHI_CUC_ID = 2L;
    private static final String ORG = "Công ty TNHH Giám định Vinacontrol";

    private DocRegisterRepository repository;
    private WarehouseRepository warehouseRepository;
    private GoodsCategoryRepository goodsCategoryRepository;
    private GoodsRepository goodsRepository;
    private DocumentRepository documentRepository;
    private DocumentFileRepository documentFileRepository;
    private DocumentLinkRepository documentLinkRepository;
    private DocumentService documentService;
    private MessageHelper messageHelper;
    private PlatformTransactionManager transactionManager;
    private DocRegisterServiceImpl service;
    private MockedStatic<CoreUtils> coreUtils;

    @BeforeEach
    void setUp() {
        repository = mock(DocRegisterRepository.class);
        warehouseRepository = mock(WarehouseRepository.class);
        goodsCategoryRepository = mock(GoodsCategoryRepository.class);
        goodsRepository = mock(GoodsRepository.class);
        documentRepository = mock(DocumentRepository.class);
        documentFileRepository = mock(DocumentFileRepository.class);
        documentLinkRepository = mock(DocumentLinkRepository.class);
        documentService = mock(DocumentService.class);
        // Trả "<khóa>[<tham số>]" để test thấy cả khóa lẫn tham số.
        messageHelper = mock(MessageHelper.class, invocation -> {
            if (invocation.getMethod().getReturnType() != String.class) {
                return null;
            }
            Object[] args = invocation.getArguments();
            String key = (String) args[0];
            return args.length > 1 ? key + Arrays.toString(Arrays.copyOfRange(args, 1, args.length)) : key;
        });
        transactionManager = mock(PlatformTransactionManager.class);
        TransactionStatus transactionStatus = mock(TransactionStatus.class);
        when(transactionManager.getTransaction(any())).thenReturn(transactionStatus);
        service = new DocRegisterServiceImpl(repository, warehouseRepository,
                goodsCategoryRepository, goodsRepository, documentRepository, documentFileRepository,
                documentLinkRepository, documentService, new DocRegisterExcelHelper(), new DocRegisterMapperImpl(),
                messageHelper, transactionManager, TestCatalogs.apDomain());

        coreUtils = mockStatic(CoreUtils.class);
        coreUtils.when(CoreUtils::getUsername).thenReturn(USER);

        // --- Dữ liệu danh mục "đường đi đúng": tài khoản thuộc Chi cục (org 2); Chi cục gắn nút kho BRANCH 6 ⇒ Điểm kho là
        // các SITE con của nút 6 (anh Tú A5: không còn dự phòng "mọi điểm kho")
        when(repository.findUserOrgInfo(USER)).thenReturn(rows(new Object[] {CHI_CUC_ID, null}));
        when(repository.findOrgUnitById(CHI_CUC_ID)).thenReturn(rows(
                new Object[] {CHI_CUC_ID, "Khu vực I (Hà Nội)", 1L, "CHI_CUC", 6L}));
        when(warehouseRepository.findById(6L)).thenReturn(Optional.of(warehouse(6L, "CC-HN", "Chi cục HN", "BRANCH", null)));
        when(warehouseRepository.findByParentIdAndWhLevelAndStatusOrderByCodeAsc(6L, "SITE", 1))
                .thenReturn(List.of(site(10L, "DK-1", "Điểm kho 1", 6L), site(11L, "DK-2", "Điểm kho 2", 6L)));
        when(repository.findContractByNo("HD-1")).thenReturn(rows(
                new Object[] {"HD-1", java.sql.Date.valueOf("2026-09-20"), 1}));
        // Loại chứng từ: Danh mục dùng chung QUALITY_DOC_TYPE (anh Tú A6), không phải DOC_TYPE
        when(repository.findApDomainAll("QUALITY_DOC_TYPE")).thenReturn(rows(
                new Object[] {"CTGD", "Chứng thư giám định", 1}, new Object[] {"OLD", "Loại cũ", 0}));
        when(repository.findApDomainOptions("QUALITY_DOC_TYPE")).thenReturn(rows(
                new Object[] {"CTGD", "Chứng thư giám định"}));
        when(goodsCategoryRepository.findById(5L)).thenReturn(Optional.of(foodCategory(5L, 1)));
        when(goodsRepository.findById(7L)).thenReturn(Optional.of(goods(7L, "Gạo tẻ", 5L, 1)));
        when(repository.findApDomainOptions("INSPECTIONORG")).thenReturn(rows(
                new Object[] {"1", ORG},
                new Object[] {"2", "Công ty Cổ phần Tập đoàn Vinacontrol"}));
        stubAttachmentDocument(900L, USER);
        when(repository.saveAndFlush(any(DocRegister.class))).thenAnswer(call -> {
            DocRegister entity = call.getArgument(0);
            if (entity.getDocRegisterId() == null) {
                entity.setDocRegisterId(100L);
            }
            when(repository.findById(entity.getDocRegisterId())).thenReturn(Optional.of(entity));
            return entity;
        });
    }

    @AfterEach
    void tearDown() {
        coreUtils.close();
    }

    /** Chứng thư 100 đang gắn tệp 900 — các test Sửa gửi lại đúng tệp đó nên không gắn thêm, không gỡ. */
    private void stubSavedAttachment() {
        when(documentLinkRepository.findByObjectTypeAndObjectIdAndLinkRoleOrderByLinkIdAsc("DOC_REGISTER", 100L, "ATTACHMENT"))
                .thenReturn(List.of(link(900L)));
        when(documentLinkRepository.findByDocumentIdIn(anyCollection())).thenReturn(List.of(link(900L)));
    }

    /** Tệp {@code documentId} đã upload xong (có file), chưa gắn đâu cả, do {@code uploadedBy} upload. */
    private void stubAttachmentDocument(long documentId, String uploadedBy) {
        when(documentRepository.findAllById(any())).thenReturn(List.of(Document.builder().documentId(documentId)
                .documentName("Chứng thư.pdf").createdBy(uploadedBy).build()));
        when(documentFileRepository.findByDocumentIdIn(anyCollection())).thenReturn(List.of(DocumentFile.builder()
                .fileId(1L).documentId(documentId).fileName("a.pdf").filePath("documents/a.pdf").build()));
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Thêm mới
    // ---------------------------------------------------------------------------------------------------------------

    @Test
    @DisplayName("Thêm mới: Chi cục / Ngày ký hợp đồng / Trạng thái / audit do BE tự điền, không tin giá trị FE gửi")
    void create_fillsServerSideFields() {
        DocRegisterDto dto = validDto();
        dto.setOrgUnitId(99L);                                     // FE cố gửi Chi cục khác
        dto.setContractSignDate(LocalDate.of(2000, 1, 1));         // FE cố gửi ngày ký khác
        dto.setStatus(0);                                          // FE cố gửi Hết hiệu lực
        dto.setDocNo("  26C01GND04453-01  ");
        dto.setInspectionOrg("cong ty tnhh giam dinh vinacontrol"); // gõ không dấu/thường → tên chuẩn của danh mục

        service.create(dto);

        ArgumentCaptor<DocRegister> saved = ArgumentCaptor.forClass(DocRegister.class);
        verify(repository).saveAndFlush(saved.capture());
        DocRegister entity = saved.getValue();
        assertThat(entity.getOrgUnitId()).isEqualTo(CHI_CUC_ID);
        assertThat(entity.getContractSignDate()).isEqualTo(LocalDate.of(2026, 9, 20));
        assertThat(entity.getStatus()).isEqualTo(1);
        assertThat(entity.getCreatedBy()).isEqualTo(USER);
        assertThat(entity.getCreatedAt()).isNotNull();
        assertThat(entity.getDocNo()).isEqualTo("26C01GND04453-01");
        assertThat(entity.getInspectionOrg()).isEqualTo(ORG);
        assertThat(entity.getInspectionOrgId()).isNull();
        verify(documentService).linkDocumentToObject(900L, "DOC_REGISTER", 100L, "ATTACHMENT");
    }

    @Test
    @DisplayName("Thêm mới: thiếu trường bắt buộc bị chặn theo đúng thứ tự trường trên form")
    void create_requiredFieldsBlocked() {
        assertBlocked(d -> d.setContractNo("  "), "docRegister.validation.contractNo.required");
        assertBlocked(d -> d.setDocTypeCode(null), "docRegister.validation.docType.required");
        assertBlocked(d -> d.setDocNo(""), "docRegister.validation.docNo.required");
        assertBlocked(d -> d.setDocDate(null), "docRegister.validation.docDate.required");
        assertBlocked(d -> d.setGoodsCategoryId(null), "docRegister.validation.goodsCategory.required");
        assertBlocked(d -> d.setGoodsId(null), "docRegister.validation.goods.required");
        assertBlocked(d -> d.setInspectionOrg(null), "docRegister.validation.inspectionOrg.required");
        assertBlocked(d -> d.setAttachments(List.of()), "docRegister.validation.attachments.required");
        assertBlocked(d -> d.setAttachments(null), "docRegister.validation.attachments.required");
        verify(repository, never()).saveAndFlush(any(DocRegister.class));
    }

    @Test
    @DisplayName("Thêm mới: Số chứng thư trùng (kể cả khác hoa/thường, thừa khoảng trắng) bị chặn — tra bằng dạng chuẩn hóa")
    void create_duplicateDocNoBlocked() {
        when(repository.existsByDocNoNormalized("26C01GND04453-01")).thenReturn(true);
        DocRegisterDto dto = validDto();
        dto.setDocNo(" 26c01gnd04453-01 ");

        assertThatThrownBy(() -> service.create(dto))
                .isInstanceOf(ValidationException.class)
                .hasMessageStartingWith("docRegister.validation.docNo.duplicate");
        verify(repository, never()).saveAndFlush(any(DocRegister.class));
    }

    @Test
    @DisplayName("Thêm mới: DB có UNIQUE và hai yêu cầu đồng thời cùng số → vi phạm UNIQUE đổi thành thông báo trùng số, lỗi khác giữ nguyên")
    void create_uniqueViolationBecomesDuplicateMessage() {
        when(repository.saveAndFlush(any(DocRegister.class))).thenThrow(new DataIntegrityViolationException("x",
                new SQLException("ORA-00001: unique constraint (UK_DOC_REGISTER_DOC_NO) violated")));

        DocRegisterDto duplicated = validDto();
        assertThatThrownBy(() -> service.create(duplicated)).isInstanceOf(ValidationException.class)
                .hasMessageStartingWith("docRegister.validation.docNo.duplicate");

        DataIntegrityViolationException other = new DataIntegrityViolationException("x",
                new SQLException("ORA-12899: value too large for column"));
        when(repository.saveAndFlush(any(DocRegister.class))).thenThrow(other);
        DocRegisterDto tooLarge = validDto();
        assertThatThrownBy(() -> service.create(tooLarge)).isSameAs(other);
    }

    @Test
    @DisplayName("Thêm mới: độ dài vượt md (Số chứng thư 50, Địa điểm 200, Gói thầu 60 ký tự) bị chặn")
    void create_lengthLimits() {
        assertBlocked(d -> d.setDocNo("A".repeat(51)), "docRegister.validation.docNo.tooLong");
        assertBlocked(d -> d.setInspectionPlace("B".repeat(201)), "docRegister.validation.inspectionPlace.tooLong");
        assertBlocked(d -> d.setBidPackage("C".repeat(61)), "docRegister.validation.bidPackage.tooLong");
        // vừa đủ giới hạn thì qua
        DocRegisterDto ok = validDto();
        ok.setDocNo("A".repeat(50));
        ok.setInspectionPlace("B".repeat(200));
        ok.setBidPackage("C".repeat(60));
        service.create(ok);
        verify(repository).saveAndFlush(any(DocRegister.class));
    }

    @Test
    @DisplayName("Thêm mới: Tên hàng phải thuộc Loại hàng; loại/hàng không tồn tại hoặc đã Hết hiệu lực bị chặn")
    void create_goodsMustBelongToCategory() {
        assertBlocked(d -> d.setGoodsCategoryId(6L), "docRegister.validation.goodsCategory.invalid");
        when(goodsCategoryRepository.findById(6L)).thenReturn(Optional.of(saltCategory(6L, 1)));
        assertBlocked(d -> d.setGoodsCategoryId(6L), "docRegister.validation.goods.notInCategory");
        when(goodsCategoryRepository.findById(8L)).thenReturn(Optional.of(category(8L, "Đã hết", 0)));
        assertBlocked(d -> d.setGoodsCategoryId(8L), "docRegister.validation.goodsCategory.invalid");
        assertBlocked(d -> d.setGoodsId(77L), "docRegister.validation.goods.invalid");
    }

    @Test
    @DisplayName("Thêm mới: Loại hàng ngoài Lương thực + Muối trắng bị chặn — nhận theo MÃ loại hàng, trùng TÊN mà khác mã vẫn bị chặn")
    void create_categoryOutsideFoodAndSaltBlocked() {
        when(goodsCategoryRepository.findById(9L)).thenReturn(Optional.of(category(9L, "Vật tư", 1)));
        when(goodsRepository.findById(30L)).thenReturn(Optional.of(goods(30L, "Máy bơm", 9L, 1)));
        assertBlocked(d -> {
            d.setGoodsCategoryId(9L);
            d.setGoodsId(30L);
        }, "docRegister.validation.goodsCategory.notAllowed");

        // Tên "Lương thực" nhưng mã khác ⇒ vẫn là loại khác
        when(goodsCategoryRepository.findById(10L)).thenReturn(Optional.of(
                GoodsCategory.builder().id(10L).categoryCode("KHAC").categoryName("Lương thực").status(1).build()));
        when(goodsRepository.findById(31L)).thenReturn(Optional.of(goods(31L, "Gạo", 10L, 1)));
        assertBlocked(d -> {
            d.setGoodsCategoryId(10L);
            d.setGoodsId(31L);
        }, "docRegister.validation.goodsCategory.notAllowed");
        verify(repository, never()).saveAndFlush(any(DocRegister.class));
    }

    @Test
    @DisplayName("Thêm mới: cả Lương thực lẫn Muối trắng đều lưu được; tên loại đổi ở Danh mục không ảnh hưởng (nhận theo mã)")
    void create_foodAndSaltCategoriesAllowedRegardlessOfName() {
        GoodsCategory renamedFood = foodCategory(5L, 1);
        renamedFood.setCategoryName("Gạo, thóc (tên mới)");
        when(goodsCategoryRepository.findById(5L)).thenReturn(Optional.of(renamedFood));
        service.create(validDto());

        when(goodsCategoryRepository.findById(6L)).thenReturn(Optional.of(saltCategory(6L, 1)));
        when(goodsRepository.findById(20L)).thenReturn(Optional.of(goods(20L, "Muối ăn", 6L, 1)));
        DocRegisterDto salt = validDto();
        salt.setDocNo("26C01GND-MUOI");
        salt.setGoodsCategoryId(6L);
        salt.setGoodsId(20L);
        service.create(salt);

        verify(repository, times(2)).saveAndFlush(any(DocRegister.class));
    }

    @Test
    @DisplayName("Thêm mới: hợp đồng, loại chứng từ không có thật hoặc đã Hết hiệu lực bị chặn")
    void create_contractAndDocTypeMustExist() {
        assertBlocked(d -> d.setContractNo("HD-KHONG-CO"), "docRegister.validation.contractNo.invalid");
        when(repository.findContractByNo("HD-OLD")).thenReturn(rows(new Object[] {"HD-OLD", java.sql.Date.valueOf("2020-01-01"), 0}));
        assertBlocked(d -> d.setContractNo("HD-OLD"), "docRegister.validation.contractNo.invalid");
        assertBlocked(d -> d.setDocTypeCode("KHONG-CO"), "docRegister.validation.docType.invalid");
        assertBlocked(d -> d.setDocTypeCode("OLD"), "docRegister.validation.docType.invalid");   // Hết hiệu lực
    }

    @Test
    @DisplayName("Thêm mới: tổ chức giám định / thử nghiệm phải có trong danh mục INSPECTIONORG (không dấu/hoa thường vẫn nhận)")
    void create_inspectionOrgMustBeInCatalog() {
        assertBlocked(d -> d.setInspectionOrg("Tổ chức lạ"), "docRegister.validation.inspectionOrg.invalid");
        assertBlocked(d -> d.setTestOrg("Phòng thử nghiệm lạ"), "docRegister.validation.testOrg.invalid");

        DocRegisterDto dto = validDto();
        dto.setTestOrg("CONG TY CO PHAN TAP DOAN VINACONTROL");
        service.create(dto);
        ArgumentCaptor<DocRegister> saved = ArgumentCaptor.forClass(DocRegister.class);
        verify(repository).saveAndFlush(saved.capture());
        assertThat(saved.getValue().getTestOrg()).isEqualTo("Công ty Cổ phần Tập đoàn Vinacontrol");
    }

    @Test
    @DisplayName("Thêm mới: tên chuẩn của danh mục dài quá cột (255 byte) bị chặn thay vì nổ ORA-12899 lúc lưu")
    void create_catalogNameLongerThanColumnBlocked() {
        String longName = "Công ty " + "A".repeat(260);
        when(repository.findApDomainOptions("INSPECTIONORG")).thenReturn(rows(new Object[] {"9", longName}));

        assertBlocked(d -> d.setInspectionOrg(longName.substring(0, 20)), "docRegister.validation.inspectionOrg.invalid");
        assertBlocked(d -> d.setInspectionOrg(longName), "docRegister.validation.inspectionOrg.invalid");
    }

    @Test
    @DisplayName("Thêm mới: Điểm kho phải là SITE thuộc chi cục của người đăng nhập")
    void create_warehouseMustBeAllowedSite() {
        when(warehouseRepository.findById(10L)).thenReturn(Optional.of(site(10L, "DK-1", "Điểm kho 1", 6L)));
        when(warehouseRepository.findById(99L)).thenReturn(Optional.of(site(99L, "DK-X", "Điểm kho ngoài chi cục", 8L)));
        DocRegisterDto dto = validDto();
        dto.setWarehouseId(10L);
        service.create(dto);                                          // 10 nằm trong danh sách được phép
        verify(repository).saveAndFlush(any(DocRegister.class));

        assertBlocked(d -> d.setWarehouseId(99L), "docRegister.validation.warehouse.invalid");
    }

    @Test
    @DisplayName("Thêm mới: Nhà cung cấp phải còn hiệu lực")
    void create_supplierMustBeActive() {
        assertBlocked(d -> d.setSupplierId(3L), "docRegister.validation.supplier.invalid");
        when(repository.findActiveSupplierId(3L)).thenReturn(List.<Number>of(3L));
        DocRegisterDto dto = validDto();
        dto.setSupplierId(3L);
        service.create(dto);
        verify(repository).saveAndFlush(any(DocRegister.class));
    }

    @Test
    @DisplayName("Thêm mới: Số lượng không âm, tối đa 3 số lẻ; Ngày trả không trước Ngày nhận")
    void create_quantityAndPeriods() {
        assertBlocked(d -> d.setInspectedQty(new BigDecimal("-1")), "docRegister.validation.inspectedQty.invalid");
        assertBlocked(d -> d.setInspectedQty(new BigDecimal("1.2345")), "docRegister.validation.inspectedQty.invalid");
        assertBlocked(d -> {
            d.setPhysSampleDate(LocalDate.of(2026, 6, 10));
            d.setPhysResultDate(LocalDate.of(2026, 6, 3));
        }, "docRegister.validation.physPeriod.invalid");
        assertBlocked(d -> {
            d.setFoodSafetySampleDate(LocalDate.of(2026, 6, 10));
            d.setFoodSafetyResultDate(LocalDate.of(2026, 6, 3));
        }, "docRegister.validation.foodSafetyPeriod.invalid");

        DocRegisterDto dto = validDto();
        dto.setInspectedQty(new BigDecimal("1250.500"));
        dto.setPhysSampleDate(LocalDate.of(2026, 6, 3));
        dto.setPhysResultDate(LocalDate.of(2026, 6, 3));
        service.create(dto);
        verify(repository).saveAndFlush(any(DocRegister.class));
    }

    @Test
    @DisplayName("Tệp đính kèm: document không có thật, chưa có file, hoặc đang gắn vào đối tượng khác bị chặn")
    void create_attachmentsMustBeValid() {
        // dòng chưa upload (không có documentId) = chưa có dòng hợp lệ ⇒ lỗi inline "Vui lòng nhập: File tài liệu đính kèm"
        assertBlocked(d -> d.setAttachments(List.of(new DocRegisterAttachmentDto())), "docRegister.validation.attachments.required");
        // có dòng hợp lệ nhưng lẫn một dòng hỏng ⇒ không lưu
        assertBlocked(d -> d.setAttachments(List.of(attachment(900L, "ok"), new DocRegisterAttachmentDto())),
                "docRegister.validation.attachments.invalid");

        when(documentRepository.findAllById(any())).thenReturn(List.of());        // document không tồn tại
        assertBlocked(d -> { }, "docRegister.validation.attachments.invalid");

        when(documentRepository.findAllById(any())).thenReturn(List.of(Document.builder().documentId(900L).createdBy(USER).build()));
        when(documentFileRepository.findByDocumentIdIn(anyCollection())).thenReturn(List.of(DocumentFile.builder()
                .documentId(900L).fileName("a.pdf").filePath("").build()));       // upload chưa xong
        assertBlocked(d -> { }, "docRegister.validation.attachments.invalid");

        when(documentFileRepository.findByDocumentIdIn(anyCollection())).thenReturn(List.of(DocumentFile.builder()
                .documentId(900L).fileName("a.pdf").filePath("documents/a.pdf").build()));
        when(documentLinkRepository.findByDocumentIdIn(anyCollection())).thenReturn(List.of(DocumentLink.builder()
                .documentId(900L).objectType("STOCK_ORDER").objectId(5L).linkRole("ATTACHMENT").build()));
        assertBlocked(d -> { }, "docRegister.validation.attachments.invalid");     // gắn vào đối tượng khác
        verify(repository, never()).saveAndFlush(any(DocRegister.class));
    }

    @Test
    @DisplayName("Tệp đính kèm: tệp mới upload của NGƯỜI KHÁC (đoán id) không gắn được; của chính mình thì được")
    void create_attachmentOfAnotherUserBlocked() {
        stubAttachmentDocument(900L, "nguoi.khac");

        assertBlocked(d -> { }, "docRegister.validation.attachments.invalid");

        stubAttachmentDocument(900L, "ADMIN_DTNN");                                // không phân biệt hoa/thường
        service.create(validDto());
        verify(documentService).linkDocumentToObject(900L, "DOC_REGISTER", 100L, "ATTACHMENT");
    }

    @Test
    @DisplayName("Tệp đính kèm: Tên tài liệu quá 500 ký tự bị chặn trước khi lưu (không nổ ORA-12899)")
    void create_attachmentNameTooLong() {
        assertBlocked(d -> d.setAttachments(List.of(attachment(900L, "T".repeat(501)))),
                "docRegister.validation.attachmentName.tooLong");
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Sửa / xóa mềm
    // ---------------------------------------------------------------------------------------------------------------

    @Test
    @DisplayName("Sửa bản ghi nhập từ file có ô chỉ là CHỮ (không khớp danh mục): giữ nguyên chữ thì lưu được và Xem hiện đúng chữ (md dòng 135); chữ khác bị chặn")
    void update_keepsSavedTextOfImportedRecord() {
        DocRegister existing = existing(100L, 1);
        existing.setDocTypeCode(null);
        existing.setDocTypeName("Phiếu lạ");
        existing.setGoodsCategoryId(null);
        existing.setGoodsCategoryName("Thiết bị");
        existing.setGoodsId(null);
        existing.setGoodsName("Máy bơm lạ");
        existing.setWarehouseName("ĐK8.KV1 - Kho Phúc Yên");
        when(repository.findById(100L)).thenReturn(Optional.of(existing));
        stubSavedAttachment();
        DocRegisterDto dto = validDto();
        dto.setId(100L);
        dto.setDocTypeCode(null);
        dto.setDocTypeName("Phiếu lạ");
        dto.setGoodsCategoryId(null);
        dto.setGoodsCategoryName("Thiết bị");
        dto.setGoodsId(null);
        dto.setGoodsName(" Máy bơm lạ ");
        dto.setWarehouseName("ĐK8.KV1 - Kho Phúc Yên");

        DocRegisterDto result = service.update(dto);

        assertThat(existing.getDocTypeCode()).isNull();
        assertThat(existing.getDocTypeName()).isEqualTo("Phiếu lạ");
        assertThat(existing.getGoodsName()).isEqualTo("Máy bơm lạ");
        assertThat(existing.getWarehouseName()).isEqualTo("ĐK8.KV1 - Kho Phúc Yên");
        assertThat(result.getDocTypeName()).isEqualTo("Phiếu lạ");
        assertThat(result.getGoodsCategoryName()).isEqualTo("Thiết bị");
        assertThat(result.getWarehouseLabel()).isEqualTo("ĐK8.KV1 - Kho Phúc Yên");

        // Form không được gõ chữ mới cho ô danh mục: chữ khác chữ đã lưu coi như để trống
        DocRegisterDto typed = validDto();
        typed.setId(100L);
        typed.setDocTypeCode(null);
        typed.setDocTypeName("Chữ gõ tay");
        assertThatThrownBy(() -> service.update(typed)).hasMessageStartingWith("docRegister.validation.docType.required");
    }

    @Test
    @DisplayName("Sửa: chọn lại giá trị danh mục cho ô đang chỉ có chữ thì lưu khóa và bỏ chữ")
    void update_choosingCatalogValueDropsSavedText() {
        DocRegister existing = existing(100L, 1);
        existing.setDocTypeCode(null);
        existing.setDocTypeName("Phiếu lạ");
        when(repository.findById(100L)).thenReturn(Optional.of(existing));
        stubSavedAttachment();
        DocRegisterDto dto = validDto();
        dto.setId(100L);
        dto.setDocTypeName("Phiếu lạ");

        service.update(dto);

        assertThat(existing.getDocTypeCode()).isEqualTo("CTGD");
        assertThat(existing.getDocTypeName()).isNull();
    }

    @Test
    @DisplayName("Thêm mới từ form không nhận chữ cho ô danh mục (chỉ nhập file mới lưu chữ)")
    void create_ignoresCatalogTexts() {
        DocRegisterDto dto = validDto();
        dto.setWarehouseName("gõ tay");
        dto.setSupplierName("gõ tay");

        service.create(dto);

        ArgumentCaptor<DocRegister> saved = ArgumentCaptor.forClass(DocRegister.class);
        verify(repository).saveAndFlush(saved.capture());
        assertThat(saved.getValue().getWarehouseName()).isNull();
        assertThat(saved.getValue().getSupplierName()).isNull();
    }

    @Test
    @DisplayName("Sửa: bản ghi Hết hiệu lực bị BE chặn, không lưu")
    void update_expiredBlocked() {
        DocRegister existing = existing(100L, 0);
        when(repository.findById(100L)).thenReturn(Optional.of(existing));
        DocRegisterDto dto = validDto();
        dto.setId(100L);

        assertThatThrownBy(() -> service.update(dto)).isInstanceOf(ValidationException.class)
                .hasMessageStartingWith("docRegister.validation.update.expired");
        verify(repository, never()).saveAndFlush(any(DocRegister.class));
    }

    @Test
    @DisplayName("Sửa: thiếu id bị chặn; không tìm thấy bản ghi báo notFound")
    void update_requiresIdAndExistingRecord() {
        DocRegisterDto withoutId = validDto();
        assertThatThrownBy(() -> service.update(withoutId)).isInstanceOf(ValidationException.class)
                .hasMessageStartingWith("docRegister.validation.id.required");
        DocRegisterDto dto = validDto();
        dto.setId(404L);
        assertThatThrownBy(() -> service.update(dto)).isInstanceOf(ValidationException.class)
                .hasMessageStartingWith("docRegister.notFound");
    }

    @Test
    @DisplayName("Sửa: giữ nguyên Chi cục + Trạng thái + người tạo; gắn tệp mới, gỡ (xóa document) tệp không còn trong danh sách")
    void update_keepsOwnershipAndSyncsAttachments() {
        DocRegister existing = existing(100L, 1);
        existing.setCreatedBy("nguoi.tao");
        when(repository.findById(100L)).thenReturn(Optional.of(existing));
        // đang có tệp 900 + 901; danh sách mới: 901 (đã gắn chứng thư này) + 902 (mới upload bởi người sửa)
        when(documentLinkRepository.findByObjectTypeAndObjectIdAndLinkRoleOrderByLinkIdAsc("DOC_REGISTER", 100L, "ATTACHMENT"))
                .thenReturn(List.of(link(900L), link(901L)));
        when(documentRepository.findAllById(any())).thenReturn(List.of(
                Document.builder().documentId(901L).documentName("cu").createdBy("nguoi.tao").build(),
                Document.builder().documentId(902L).documentName("moi").createdBy(USER).build()));
        when(documentFileRepository.findByDocumentIdIn(anyCollection())).thenReturn(List.of(
                DocumentFile.builder().documentId(901L).filePath("documents/b.pdf").build(),
                DocumentFile.builder().documentId(902L).filePath("documents/c.pdf").build()));
        when(documentLinkRepository.findByDocumentIdIn(anyCollection())).thenReturn(List.of(link(901L)));
        DocRegisterDto dto = validDto();
        dto.setId(100L);
        dto.setDocNo("26C01GND-SUA");
        dto.setOrgUnitId(99L);
        dto.setStatus(0);
        dto.setAttachments(List.of(attachment(901L, "Tên đã đổi"), attachment(902L, "moi")));

        service.update(dto);

        ArgumentCaptor<DocRegister> saved = ArgumentCaptor.forClass(DocRegister.class);
        verify(repository).saveAndFlush(saved.capture());
        assertThat(saved.getValue().getDocNo()).isEqualTo("26C01GND-SUA");
        assertThat(saved.getValue().getOrgUnitId()).isEqualTo(CHI_CUC_ID);
        assertThat(saved.getValue().getStatus()).isEqualTo(1);
        assertThat(saved.getValue().getCreatedBy()).isEqualTo("nguoi.tao");
        assertThat(saved.getValue().getUpdatedBy()).isEqualTo(USER);
        verify(documentService).linkDocumentToObject(902L, "DOC_REGISTER", 100L, "ATTACHMENT");
        verify(documentService, never()).linkDocumentToObject(eq(901L), anyString(), anyLong(), anyString());
        verify(documentService).deleteDocument(900L);
        verify(documentService, never()).deleteDocument(901L);
        ArgumentCaptor<List<Document>> renamed = ArgumentCaptor.forClass(List.class);
        verify(documentRepository).saveAll(renamed.capture());
        assertThat(renamed.getValue()).extracting(Document::getDocumentName).containsExactly("Tên đã đổi");
        // Đẩy DB xuống TRƯỚC khi xóa tệp ở MinIO: lỗi DB nổ sớm khi tệp còn nguyên.
        org.mockito.InOrder order = org.mockito.Mockito.inOrder(documentLinkRepository, documentRepository, documentService);
        order.verify(documentLinkRepository).flush();
        order.verify(documentRepository).flush();
        order.verify(documentService).deleteDocument(900L);
    }

    @Test
    @DisplayName("Chi tiết: tệp đính kèm trả theo thứ tự gắn (LinkId tăng dần), không theo thứ tự lộn xộn của getDocumentsByObject")
    void getById_attachmentsInLinkOrder() {
        when(repository.findById(100L)).thenReturn(Optional.of(existing(100L, 1)));
        when(documentLinkRepository.findByObjectTypeAndObjectIdAndLinkRoleOrderByLinkIdAsc("DOC_REGISTER", 100L, "ATTACHMENT"))
                .thenReturn(List.of(link(903L), link(901L), link(902L)));
        when(documentService.getDocumentsByObject("DOC_REGISTER", 100L, "ATTACHMENT")).thenReturn(List.of(
                DocumentRes.builder().documentId(901L).documentName("b").build(),
                DocumentRes.builder().documentId(902L).documentName("c").build(),
                DocumentRes.builder().documentId(903L).documentName("a").build()));

        DocRegisterDto dto = service.getById(100L);

        assertThat(dto.getAttachments()).extracting(DocRegisterAttachmentDto::getDocumentId).containsExactly(903L, 901L, 902L);
        assertThat(dto.getAttachmentCount()).isEqualTo(3);
    }

    @Test
    @DisplayName("Sửa: danh mục đã Hết hiệu lực nhưng giá trị KHÔNG đổi thì vẫn lưu được (chỉ đòi còn hiệu lực với giá trị mới)")
    void update_unchangedInactiveCatalogValuesStillSave() {
        DocRegister existing = existing(100L, 1);
        when(repository.findById(100L)).thenReturn(Optional.of(existing));
        when(repository.findApDomainAll("QUALITY_DOC_TYPE")).thenReturn(rows(new Object[] {"CTGD", "Chứng thư giám định", 0}));
        when(goodsCategoryRepository.findById(5L)).thenReturn(Optional.of(foodCategory(5L, 0)));
        when(goodsRepository.findById(7L)).thenReturn(Optional.of(goods(7L, "Gạo tẻ", 5L, 0)));
        when(repository.findContractByNo("HD-1")).thenReturn(rows(new Object[] {"HD-1", java.sql.Date.valueOf("2026-09-20"), 0}));
        when(documentLinkRepository.findByObjectTypeAndObjectIdAndLinkRoleOrderByLinkIdAsc("DOC_REGISTER", 100L, "ATTACHMENT"))
                .thenReturn(List.of(link(900L)));
        when(documentLinkRepository.findByDocumentIdIn(anyCollection())).thenReturn(List.of(link(900L)));
        DocRegisterDto dto = validDto();
        dto.setId(100L);

        service.update(dto);

        verify(repository).saveAndFlush(any(DocRegister.class));
    }

    @Test
    @DisplayName("Sửa: đổi sang Loại hàng ngoài Lương thực + Muối trắng bị chặn, không lưu")
    void update_changeToOtherCategoryBlocked() {
        when(repository.findById(100L)).thenReturn(Optional.of(existing(100L, 1)));   // đang thuộc Lương thực (5)
        when(goodsCategoryRepository.findById(9L)).thenReturn(Optional.of(category(9L, "Vật tư", 1)));
        when(goodsRepository.findById(30L)).thenReturn(Optional.of(goods(30L, "Máy bơm", 9L, 1)));
        DocRegisterDto dto = validDto();
        dto.setId(100L);
        dto.setGoodsCategoryId(9L);
        dto.setGoodsId(30L);

        assertThatThrownBy(() -> service.update(dto)).isInstanceOf(ValidationException.class)
                .hasMessageStartingWith("docRegister.validation.goodsCategory.notAllowed");
        verify(repository, never()).saveAndFlush(any(DocRegister.class));
    }

    @Test
    @DisplayName("Sửa: chứng thư đã thuộc loại ngoài 2 loại (lập trước khi giới hạn / nhập từ file) giữ nguyên loại đó thì vẫn sửa được")
    void update_keepingOtherCategoryStillSaves() {
        DocRegister legacy = existing(100L, 1);
        legacy.setGoodsCategoryId(9L);
        legacy.setGoodsId(30L);
        when(repository.findById(100L)).thenReturn(Optional.of(legacy));
        when(goodsCategoryRepository.findById(9L)).thenReturn(Optional.of(category(9L, "Vật tư", 1)));
        when(goodsRepository.findById(30L)).thenReturn(Optional.of(goods(30L, "Máy bơm", 9L, 1)));
        when(documentLinkRepository.findByObjectTypeAndObjectIdAndLinkRoleOrderByLinkIdAsc("DOC_REGISTER", 100L, "ATTACHMENT"))
                .thenReturn(List.of(link(900L)));
        when(documentLinkRepository.findByDocumentIdIn(anyCollection())).thenReturn(List.of(link(900L)));
        DocRegisterDto dto = validDto();
        dto.setId(100L);
        dto.setGoodsCategoryId(9L);
        dto.setGoodsId(30L);
        dto.setNote("Sửa ghi chú");

        service.update(dto);

        verify(repository).saveAndFlush(any(DocRegister.class));
    }

    @Test
    @DisplayName("Sửa: Số hợp đồng đã lưu không còn trong Quản lý hợp đồng, không đổi ô đó thì vẫn lưu được và GIỮ ngày ký đã lưu (không tin ngày FE gửi)")
    void update_contractNoMissingFromSourceKeepsSavedSignDate() {
        DocRegister legacy = existing(100L, 1);
        legacy.setContractNo("HD-CU");
        legacy.setContractSignDate(LocalDate.of(2025, 1, 2));
        when(repository.findById(100L)).thenReturn(Optional.of(legacy));
        stubSavedAttachment();
        DocRegisterDto dto = validDto();
        dto.setId(100L);
        dto.setContractNo("HD-CU");                            // nguồn không có "HD-CU" (findContractByNo mặc định trả rỗng)
        dto.setContractSignDate(LocalDate.of(2000, 1, 1));     // FE cố gửi ngày khác

        service.update(dto);

        ArgumentCaptor<DocRegister> saved = ArgumentCaptor.forClass(DocRegister.class);
        verify(repository).saveAndFlush(saved.capture());
        assertThat(saved.getValue().getContractNo()).isEqualTo("HD-CU");
        assertThat(saved.getValue().getContractSignDate()).isEqualTo(LocalDate.of(2025, 1, 2));
    }

    @Test
    @DisplayName("Sửa: đổi sang Số hợp đồng không có trong Quản lý hợp đồng vẫn bị chặn (chỉ giá trị KHÔNG đổi mới bỏ kiểm nguồn)")
    void update_changeToContractNotInSourceBlocked() {
        when(repository.findById(100L)).thenReturn(Optional.of(existing(100L, 1)));   // đang là HD-1
        DocRegisterDto dto = validDto();
        dto.setId(100L);
        dto.setContractNo("HD-KHONG-CO");

        assertThatThrownBy(() -> service.update(dto)).isInstanceOf(ValidationException.class)
                .hasMessageStartingWith("docRegister.validation.contractNo.invalid");
        verify(repository, never()).saveAndFlush(any(DocRegister.class));
    }

    @Test
    @DisplayName("Sửa: Số hợp đồng không đổi mà hợp đồng vẫn còn trong nguồn thì Ngày ký theo hợp đồng (không giữ ngày cũ)")
    void update_contractNoStillInSourceFollowsSourceSignDate() {
        DocRegister legacy = existing(100L, 1);                  // đang là HD-1, ngày ký lưu cũ
        legacy.setContractSignDate(LocalDate.of(2020, 1, 1));
        when(repository.findById(100L)).thenReturn(Optional.of(legacy));
        stubSavedAttachment();
        DocRegisterDto dto = validDto();
        dto.setId(100L);

        service.update(dto);

        ArgumentCaptor<DocRegister> saved = ArgumentCaptor.forClass(DocRegister.class);
        verify(repository).saveAndFlush(saved.capture());
        assertThat(saved.getValue().getContractSignDate()).isEqualTo(LocalDate.of(2026, 9, 20));   // ngày của HD-1 ở setUp
    }

    @Test
    @DisplayName("Sửa: Loại chứng từ đã lưu không còn trong danh mục, không đổi ô đó thì vẫn lưu được")
    void update_docTypeMissingFromCatalogStillSaves() {
        DocRegister legacy = existing(100L, 1);
        legacy.setDocTypeCode("CU");
        when(repository.findById(100L)).thenReturn(Optional.of(legacy));
        stubSavedAttachment();
        DocRegisterDto dto = validDto();
        dto.setId(100L);
        dto.setDocTypeCode("CU");                              // danh mục QUALITY_DOC_TYPE ở setUp không có "CU"

        service.update(dto);

        ArgumentCaptor<DocRegister> saved = ArgumentCaptor.forClass(DocRegister.class);
        verify(repository).saveAndFlush(saved.capture());
        assertThat(saved.getValue().getDocTypeCode()).isEqualTo("CU");
    }

    @Test
    @DisplayName("Sửa: đổi sang Loại chứng từ không có trong danh mục hoặc đã Hết hiệu lực vẫn bị chặn")
    void update_changeToDocTypeNotInCatalogBlocked() {
        when(repository.findById(100L)).thenReturn(Optional.of(existing(100L, 1)));   // đang là CTGD
        for (String code : List.of("KHONG-CO", "OLD")) {                                // OLD: có trong danh mục nhưng Hết hiệu lực
            DocRegisterDto dto = validDto();
            dto.setId(100L);
            dto.setDocTypeCode(code);

            assertThatThrownBy(() -> service.update(dto)).isInstanceOf(ValidationException.class)
                    .hasMessageStartingWith("docRegister.validation.docType.invalid");
        }
        verify(repository, never()).saveAndFlush(any(DocRegister.class));
    }

    @Test
    @DisplayName("Sửa: kiểm trùng số bỏ qua CHÍNH bản ghi đang sửa (so khớp theo id)")
    void update_duplicateCheckExcludesItself() {
        DocRegister existing = existing(100L, 1);
        when(repository.findById(100L)).thenReturn(Optional.of(existing));
        when(documentLinkRepository.findByObjectTypeAndObjectIdAndLinkRoleOrderByLinkIdAsc("DOC_REGISTER", 100L, "ATTACHMENT"))
                .thenReturn(List.of(link(900L)));
        when(documentLinkRepository.findByDocumentIdIn(anyCollection())).thenReturn(List.of(link(900L)));
        when(repository.existsByDocNoNormalizedAndIdNot("N-KHAC", 100L)).thenReturn(true);
        DocRegisterDto dto = validDto();
        dto.setId(100L);
        dto.setDocNo("n-khac");

        assertThatThrownBy(() -> service.update(dto)).isInstanceOf(ValidationException.class)
                .hasMessageStartingWith("docRegister.validation.docNo.duplicate");
        verify(repository, never()).existsByDocNoNormalized(anyString());
    }

    @Test
    @DisplayName("Xóa mềm: đổi Hiệu lực → Hết hiệu lực, giữ bản ghi; xóa lại bản ghi đã Hết hiệu lực bị chặn")
    void delete_isSoftAndBlockedWhenExpired() {
        DocRegister active = existing(100L, 1);
        when(repository.findById(100L)).thenReturn(Optional.of(active));

        service.delete(100L);

        ArgumentCaptor<DocRegister> saved = ArgumentCaptor.forClass(DocRegister.class);
        verify(repository).save(saved.capture());
        assertThat(saved.getValue().getStatus()).isZero();
        assertThat(saved.getValue().getUpdatedBy()).isEqualTo(USER);
        verify(repository, never()).deleteById(anyLong());
        verify(documentService, never()).deleteDocument(anyLong());

        DocRegister expired = existing(101L, 0);
        when(repository.findById(101L)).thenReturn(Optional.of(expired));
        assertThatThrownBy(() -> service.delete(101L)).isInstanceOf(ValidationException.class)
                .hasMessageStartingWith("docRegister.validation.delete.expired");
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Chi cục + Điểm kho của người đăng nhập
    // ---------------------------------------------------------------------------------------------------------------

    @Test
    @DisplayName("Chi cục gắn nút kho → Điểm kho = các SITE thuộc Chi cục; Loại chứng từ lấy từ danh mục dùng chung QUALITY_DOC_TYPE")
    void options_chiCucSitesAndQualityDocTypes() {
        DocRegisterOptionsDto options = service.getOptions();

        assertThat(options.getCurrentOrgUnitId()).isEqualTo(CHI_CUC_ID);
        assertThat(options.getCurrentOrgUnitName()).isEqualTo("Khu vực I (Hà Nội)");
        assertThat(options.getWarehouses()).extracting("label").containsExactly("DK-1 - Điểm kho 1", "DK-2 - Điểm kho 2");
        assertThat(options.getDocTypes()).extracting("code").containsExactly("CTGD");
        verify(warehouseRepository, never()).findByWhLevelAndStatusOrderByCodeAsc(anyString(), any());
    }

    @Test
    @DisplayName("Anh Tú A5: Chi cục CHƯA gắn kho → không có điểm kho nào (bỏ dự phòng 'mọi điểm kho'), vẫn lập được chứng thư không điểm kho")
    void options_chiCucWithoutWarehouse_noSites() {
        when(repository.findOrgUnitById(CHI_CUC_ID)).thenReturn(rows(
                new Object[] {CHI_CUC_ID, "Khu vực I (Hà Nội)", 1L, "CHI_CUC", null}));

        assertThat(service.getOptions().getWarehouses()).isEmpty();
        assertBlocked(d -> d.setWarehouseId(10L), "docRegister.validation.warehouse.invalid");
        verify(warehouseRepository, never()).findByWhLevelAndStatusOrderByCodeAsc(anyString(), any());
    }

    @Test
    @DisplayName("Chi cục: đơn vị cấp Kho/Phòng đi lên tìm CHI_CUC gần nhất")
    void options_walksUpToNearestChiCuc() {
        when(repository.findUserOrgInfo(USER)).thenReturn(rows(new Object[] {29L, null}));
        when(repository.findOrgUnitById(29L)).thenReturn(rows(new Object[] {29L, "Điểm kho ĐK1", 10L, "KHO", null}));
        when(repository.findOrgUnitById(10L)).thenReturn(rows(new Object[] {10L, "Chi cục KV I", 1L, "CHI_CUC", null}));

        DocRegisterOptionsDto options = service.getOptions();

        assertThat(options.getCurrentOrgUnitId()).isEqualTo(10L);
        assertThat(options.getCurrentOrgUnitName()).isEqualTo("Chi cục KV I");
    }

    @Test
    @DisplayName("Chi cục: cây đơn vị trỏ vòng không treo vòng lặp")
    void options_cyclicOrgTreeTerminates() {
        when(repository.findUserOrgInfo(USER)).thenReturn(rows(new Object[] {50L, null}));
        when(repository.findOrgUnitById(50L)).thenReturn(rows(new Object[] {50L, "A", 51L, "PHONG", null}));
        when(repository.findOrgUnitById(51L)).thenReturn(rows(new Object[] {51L, "B", 50L, "PHONG", null}));

        assertThatThrownBy(() -> service.getOptions()).hasMessageStartingWith("docRegister.validation.orgUnit.required");
    }

    @Test
    @DisplayName("Điểm kho: tài khoản gắn kho SITE → chỉ các điểm kho cùng Chi cục (BRANCH) cha của kho đó")
    void options_sitesLimitedToBranchOfUserWarehouse() {
        when(repository.findUserOrgInfo(USER)).thenReturn(rows(new Object[] {CHI_CUC_ID, 9L}));
        when(warehouseRepository.findById(9L)).thenReturn(Optional.of(site(9L, "DK-HN-01", "Phúc Lý", 6L)));
        when(warehouseRepository.findById(6L)).thenReturn(Optional.of(warehouse(6L, "CC-HN", "Chi cục HN", "BRANCH", null)));
        when(warehouseRepository.findByParentIdAndWhLevelAndStatusOrderByCodeAsc(6L, "SITE", 1))
                .thenReturn(List.of(site(9L, "DK-HN-01", "Phúc Lý", 6L), site(10L, "DK-HN-02", "Đông Anh", 6L)));

        DocRegisterOptionsDto options = service.getOptions();

        assertThat(options.getWarehouses()).extracting("code").containsExactly("DK-HN-01", "DK-HN-02");
        verify(warehouseRepository, never()).findByWhLevelAndStatusOrderByCodeAsc(anyString(), any());
    }

    @Test
    @DisplayName("Chi cục: tài khoản chỉ có kho (không có đơn vị) → tìm Chi cục gắn với nhánh kho; không có thì để trống")
    void options_userWithOnlyWarehouse() {
        when(repository.findUserOrgInfo(USER)).thenReturn(rows(new Object[] {null, 9L}));
        when(warehouseRepository.findById(9L)).thenReturn(Optional.of(site(9L, "DK-HN-01", "Phúc Lý", 6L)));
        when(warehouseRepository.findById(6L)).thenReturn(Optional.of(warehouse(6L, "CC-HN", "Chi cục HN", "BRANCH", null)));
        // Oracle trả NUMBER là BigDecimal — phần tử KHÔNG được giả định là Long
        when(repository.findChiCucByWarehouse(6L)).thenReturn(List.<Number>of(new BigDecimal("31")));
        when(repository.findOrgUnitById(31L)).thenReturn(rows(new Object[] {31L, "Chi cục Sơn Tây", 1L, "CHI_CUC", 6L}));

        assertThat(service.getOptions().getCurrentOrgUnitId()).isEqualTo(31L);

        when(repository.findChiCucByWarehouse(6L)).thenReturn(List.of());
        assertThatThrownBy(() -> service.getOptions()).hasMessageStartingWith("docRegister.validation.orgUnit.required");
    }

    @Test
    @DisplayName("Anh Tú A5: tài khoản chưa gán Chi cục → MỌI thao tác của màn bị chặn (xem, cây, combobox, thêm, sửa, xóa, xuất, nhập)")
    @SuppressWarnings("unchecked")
    void withoutChiCuc_everyOperationBlocked() {
        when(repository.findUserOrgInfo(USER)).thenReturn(List.of());
        when(repository.findById(100L)).thenReturn(Optional.of(existing(100L, 1)));
        DocRegisterDto update = validDto();
        update.setId(100L);
        String key = "docRegister.validation.orgUnit.required";

        assertThatThrownBy(() -> service.search(pagedRequest(1, 10))).hasMessageStartingWith(key);
        assertThatThrownBy(() -> service.getTree()).hasMessageStartingWith(key);
        assertThatThrownBy(() -> service.getOptions()).hasMessageStartingWith(key);
        assertThatThrownBy(() -> service.getById(100L)).hasMessageStartingWith(key);
        assertThatThrownBy(() -> service.create(validDto())).hasMessageStartingWith(key);
        assertThatThrownBy(() -> service.update(update)).hasMessageStartingWith(key);
        assertThatThrownBy(() -> service.delete(100L)).hasMessageStartingWith(key);
        assertThatThrownBy(() -> service.exportList(pagedRequest(1, 10))).hasMessageStartingWith(key);
        MockMultipartFile importFile = xlsxFile(line("N-1"));
        assertThatThrownBy(() -> service.importFile(importFile, List.of())).hasMessageStartingWith(key);
        verify(repository, never()).findAll(any(Specification.class), any(Pageable.class));
        verify(repository, never()).saveAndFlush(any(DocRegister.class));
        verify(repository, never()).save(any(DocRegister.class));
    }

    @Test
    @DisplayName("Anh Tú A7: chứng thư của Chi cục KHÁC — xem/sửa/xóa đều báo 'không tìm thấy', không lưu gì")
    void otherChiCucRecord_isNotFound() {
        DocRegister other = existing(100L, 1);
        other.setOrgUnitId(99L);
        when(repository.findById(100L)).thenReturn(Optional.of(other));
        DocRegisterDto update = validDto();
        update.setId(100L);

        assertThatThrownBy(() -> service.getById(100L)).hasMessageStartingWith("docRegister.notFound");
        assertThatThrownBy(() -> service.update(update)).hasMessageStartingWith("docRegister.notFound");
        assertThatThrownBy(() -> service.delete(100L)).hasMessageStartingWith("docRegister.notFound");
        verify(repository, never()).saveAndFlush(any(DocRegister.class));
        verify(repository, never()).save(any(DocRegister.class));
    }

    @Test
    @DisplayName("Nguồn combobox: Gói thầu bỏ ô trống và trùng, các nguồn danh mục được nạp")
    void options_bidPackagesAreCleaned() {
        when(repository.findDistinctBidPackages(CHI_CUC_ID)).thenReturn(List.of("Gói thầu 11", " Gói thầu 10 ", "Gói thầu 11", " "));

        DocRegisterOptionsDto options = service.getOptions();

        assertThat(options.getBidPackages()).containsExactly("Gói thầu 10", "Gói thầu 11");
        assertThat(options.getInspectionOrgs()).extracting("name").contains(ORG);
    }

    @Test
    @DisplayName("Nguồn combobox: Loại hàng chỉ Lương thực + Muối trắng (theo mã), Tên hàng chỉ gồm hàng con của 2 loại đó")
    void options_onlyFoodAndSaltCategoriesAndTheirGoods() {
        when(goodsCategoryRepository.findByStatusOrderByCategoryNameAsc(1)).thenReturn(List.of(
                foodCategory(5L, 1), saltCategory(6L, 1), category(9L, "Vật tư", 1)));
        when(goodsRepository.findByStatusOrderByGoodsNameAsc(1)).thenReturn(List.of(
                goods(7L, "Gạo tẻ", 5L, 1), goods(20L, "Muối ăn", 6L, 1), goods(30L, "Máy bơm", 9L, 1),
                goods(31L, "Hàng chưa gắn loại", null, 1)));

        DocRegisterOptionsDto options = service.getOptions();

        assertThat(options.getGoodsCategories()).extracting("id").containsExactly(5L, 6L);
        assertThat(options.getGoods()).extracting("id").containsExactly(7L, 20L);
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Cây Loại hàng / Tên hàng, tìm kiếm, xuất
    // ---------------------------------------------------------------------------------------------------------------

    @Test
    @DisplayName("Cây: loại + hàng Hiệu lực, số đếm theo từng nút, tổng gồm cả chứng thư thuộc nút không hiện")
    void tree_countsPerNode() {
        when(goodsCategoryRepository.findByStatusOrderByCategoryNameAsc(1)).thenReturn(List.of(
                foodCategory(5L, 1), saltCategory(6L, 1)));
        when(goodsRepository.findByStatusOrderByGoodsNameAsc(1)).thenReturn(List.of(
                goods(7L, "Gạo tẻ", 5L, 1), goods(8L, "Thóc", 5L, 1), goods(20L, "Muối ăn", 6L, 1)));
        when(repository.countGroupByCategoryAndGoods(CHI_CUC_ID)).thenReturn(rows(
                new Object[] {5L, 7L, 3L}, new Object[] {5L, 8L, 1L}, new Object[] {6L, 20L, 2L},
                new Object[] {5L, 999L, 4L}));   // hàng đã Hết hiệu lực: tính vào loại + tổng, không có nút riêng

        DocRegisterTreeDto tree = service.getTree();

        assertThat(tree.getTotal()).isEqualTo(10L);
        assertThat(tree.getCategories()).extracting("name").containsExactly("Lương thực", "Muối trắng");
        DocRegisterTreeDto.CategoryNode food = tree.getCategories().get(0);
        assertThat(food.getCount()).isEqualTo(8L);
        assertThat(food.getGoods()).extracting("name").containsExactly("Gạo tẻ", "Thóc");
        assertThat(food.getGoods()).extracting("count").containsExactly(3L, 1L);
        assertThat(tree.getCategories().get(1).getCount()).isEqualTo(2L);
        assertThat(tree.getCategories().get(1).getGoods()).extracting("name").containsExactly("Muối ăn");
    }

    @Test
    @DisplayName("Cây: chỉ Lương thực + Muối trắng, nhận theo MÃ (không so tên); loại khác + hàng của chúng không hiện nhưng tổng vẫn đếm; loại được phép chưa có hàng giữ rỗng")
    void tree_onlyFoodAndSaltCategoriesByCode() {
        GoodsCategory renamedFood = foodCategory(5L, 1);
        renamedFood.setCategoryName("Gạo, thóc");                      // đổi tên ở Danh mục vẫn là loại Lương thực
        GoodsCategory sameNameOtherCode = GoodsCategory.builder().id(9L).categoryCode("KHAC")
                .categoryName("Lương thực").status(1).build();         // trùng TÊN nhưng khác mã ⇒ không phải loại Lương thực
        GoodsCategory saltOddCode = saltCategory(6L, 1);
        saltOddCode.setCategoryCode(" " + "MUOI".toLowerCase(Locale.ROOT) + " ");   // mã lệch hoa/thường, thừa khoảng trắng vẫn nhận
        when(goodsCategoryRepository.findByStatusOrderByCategoryNameAsc(1)).thenReturn(List.of(
                renamedFood, saltOddCode, sameNameOtherCode, category(10L, "Vật tư", 1)));
        when(goodsRepository.findByStatusOrderByGoodsNameAsc(1)).thenReturn(List.of(
                goods(7L, "Gạo tẻ", 5L, 1), goods(31L, "Gạo giả", 9L, 1), goods(30L, "Máy bơm", 10L, 1)));
        when(repository.countGroupByCategoryAndGoods(CHI_CUC_ID)).thenReturn(rows(
                new Object[] {5L, 7L, 3L}, new Object[] {9L, 31L, 1L}, new Object[] {10L, 30L, 4L}));

        DocRegisterTreeDto tree = service.getTree();

        assertThat(tree.getCategories()).extracting("id").containsExactly(5L, 6L);
        assertThat(tree.getCategories().get(0).getGoods()).extracting("id").containsExactly(7L);
        assertThat(tree.getCategories().get(1).getGoods()).isEmpty();      // Muối trắng chưa có hàng Hiệu lực vẫn là một nút
        assertThat(tree.getCategories().get(1).getCount()).isZero();
        assertThat(tree.getTotal()).isEqualTo(8L);                         // 3 + 1 + 4: nút ẩn vẫn nằm trong tổng "Tất cả chứng thư"
    }

    @Test
    @DisplayName("Tìm kiếm: page FE 1-based → Pageable 0-based; mặc định mới nhất lên đầu; khóa sắp xếp lạ bị bỏ")
    @SuppressWarnings("unchecked")
    void search_pagingIsOneBasedAndSortWhitelisted() {
        when(repository.findAll(any(Specification.class), any(Pageable.class))).thenReturn(Page.empty());
        SearchRequest<DocRegisterFilterRequest> request = pagedRequest(3, 20);

        service.search(request);

        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(repository).findAll(any(Specification.class), pageable.capture());
        assertThat(pageable.getValue().getPageNumber()).isEqualTo(2);
        assertThat(pageable.getValue().getPageSize()).isEqualTo(20);
        assertThat(pageable.getValue().getSort()).hasToString("docRegisterId: DESC");

        request.setSorts(List.of(sort("goodsName", SortDirection.ASC), sort("docDate", SortDirection.ASC)));

        service.search(request);

        ArgumentCaptor<Pageable> second = ArgumentCaptor.forClass(Pageable.class);
        verify(repository, times(2)).findAll(any(Specification.class), second.capture());
        Sort sort = second.getValue().getSort();
        assertThat(sort.getOrderFor("docDate")).isNotNull();
        assertThat(sort.getOrderFor("goodsName")).isNull();          // cột lấy từ bảng khác — không sắp xếp được
        assertThat(sort.getOrderFor("docRegisterId")).isNotNull();   // khóa chính phá hòa để thứ tự giữa các trang ổn định
    }

    @Test
    @DisplayName("Tìm kiếm: cỡ trang bị chặn ở 200 và tối thiểu 1 — client không kéo cả bảng bằng size lớn")
    @SuppressWarnings("unchecked")
    void search_pageSizeIsCapped() {
        when(repository.findAll(any(Specification.class), any(Pageable.class))).thenReturn(Page.empty());

        service.search(pagedRequest(1, 1_000_000));
        service.search(pagedRequest(1, 0));

        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(repository, times(2)).findAll(any(Specification.class), pageable.capture());
        assertThat(pageable.getAllValues()).extracting(Pageable::getPageSize).containsExactly(200, 1);
    }

    @Test
    @DisplayName("Xuất danh sách: theo thứ tự sắp xếp của lưới; quá 20.000 dòng thì từ chối, báo thu hẹp điều kiện lọc")
    @SuppressWarnings("unchecked")
    void export_followsGridSortAndIsCapped() {
        when(repository.count(any(Specification.class))).thenReturn(3L);
        when(repository.findAll(any(Specification.class), any(Sort.class))).thenReturn(List.of());
        SearchRequest<DocRegisterFilterRequest> request = pagedRequest(1, 10);
        request.setSorts(List.of(sort("docNo", SortDirection.DESC)));

        assertThat(service.exportList(request)).isNotEmpty();

        ArgumentCaptor<Sort> sort = ArgumentCaptor.forClass(Sort.class);
        verify(repository).findAll(any(Specification.class), sort.capture());
        assertThat(sort.getValue().getOrderFor("docNo").getDirection()).isEqualTo(Sort.Direction.DESC);

        when(repository.count(any(Specification.class))).thenReturn(20_001L);
        assertThatThrownBy(() -> service.exportList(request)).isInstanceOf(ValidationException.class)
                .hasMessageStartingWith("docRegister.export.tooManyRows");
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Nhập từ file
    // ---------------------------------------------------------------------------------------------------------------

    @Test
    @DisplayName("Nhập file: KHÔNG kiểm danh mục — chữ không khớp vẫn nhập (lưu nguyên chữ); dòng không có Số chứng thư bị bỏ qua; dòng DB không nhận báo kèm số dòng")
    void importFile_rowByRow() {
        stubImportLookups();
        MockMultipartFile file = xlsxFile(
                line("N-1"),
                line("N-2", ImportColumn.DOC_TYPE, "Không có loại này"),
                line("", ImportColumn.NOTE, "dòng chỉ có ghi chú"),
                line("N-4", ImportColumn.DOC_DATE, "31/02/2026"),
                line("N-5", ImportColumn.GOODS, "Thóc lạ"));

        DocRegisterImportResultDto result = service.importFile(file, List.of());

        assertThat(result.getImported()).isEqualTo(3);              // N-1, N-2, N-5; dòng 4 bỏ qua (không lỗi)
        assertThat(result.getSkipped()).isEqualTo(1);
        // Số dòng dạng CHUỖI ("5"), không phải số (MessageFormat sẽ chèn dấu ngăn nghìn từ dòng 1000)
        assertThat(result.getErrors()).singleElement().asString().startsWith("docRegister.import.row.error[5,")
                .contains("docRegister.import.date.invalid[Ngày cấp]");
        ArgumentCaptor<DocRegister> saved = ArgumentCaptor.forClass(DocRegister.class);
        verify(repository, times(3)).saveAndFlush(saved.capture());
        assertThat(saved.getAllValues()).extracting(DocRegister::getDocNo).containsExactly("N-1", "N-2", "N-5");
        assertThat(saved.getAllValues().get(0).getDocTypeCode()).isEqualTo("CTGD");
        assertThat(saved.getAllValues().get(0).getDocTypeName()).isNull();          // khớp danh mục: chỉ lưu khóa
        assertThat(saved.getAllValues().get(0).getGoodsId()).isEqualTo(7L);
        assertThat(saved.getAllValues().get(0).getGoodsName()).isNull();
        assertThat(saved.getAllValues().get(1).getDocTypeCode()).isNull();
        assertThat(saved.getAllValues().get(1).getDocTypeName()).isEqualTo("Không có loại này");  // lưu nguyên chữ
        assertThat(saved.getAllValues().get(2).getGoodsCategoryId()).isEqualTo(5L);
        assertThat(saved.getAllValues().get(2).getGoodsCategoryName()).isNull();
        assertThat(saved.getAllValues().get(2).getGoodsId()).isNull();
        assertThat(saved.getAllValues().get(2).getGoodsName()).isEqualTo("Thóc lạ");
        assertThat(saved.getAllValues()).allSatisfy(entity -> {
            assertThat(entity.getOrgUnitId()).isEqualTo(CHI_CUC_ID);
            assertThat(entity.getStatus()).isEqualTo(1);
            assertThat(entity.getCreatedBy()).isEqualTo(USER);
        });
        verify(documentService, never()).createDocument(any(), any());
    }

    @Test
    @DisplayName("Nhập file: trùng Số chứng thư (không phân biệt hoa/thường) → GHI ĐÈ bản ghi cũ cùng Chi cục, giữ người tạo; trùng của Chi cục khác thì báo trùng")
    void importFile_duplicateDocNoOverwrites() {
        stubImportLookups();
        DocRegister old = existing(100L, 0);
        old.setDocNo("DA-CO");
        old.setNote("ghi chú cũ");
        when(repository.findByDocNoNormalized("DA-CO")).thenReturn(List.of(old));
        DocRegister otherBranch = existing(200L, 1);
        otherBranch.setOrgUnitId(99L);
        when(repository.findByDocNoNormalized("CC-KHAC")).thenReturn(List.of(otherBranch));

        DocRegisterImportResultDto result = service.importFile(xlsxFile(
                line("da-co", ImportColumn.BID_PACKAGE, "Gói thầu 14"),
                line("CC-KHAC")), List.of());

        assertThat(result.getImported()).isEqualTo(1);
        assertThat(result.getErrors()).singleElement().asString().startsWith("docRegister.import.row.error[3,")
                .contains("docRegister.validation.docNo.duplicate[CC-KHAC]");
        ArgumentCaptor<DocRegister> saved = ArgumentCaptor.forClass(DocRegister.class);
        verify(repository).saveAndFlush(saved.capture());
        DocRegister overwritten = saved.getValue();
        assertThat(overwritten).isSameAs(old);
        assertThat(overwritten.getDocNo()).isEqualTo("da-co");
        assertThat(overwritten.getBidPackage()).isEqualTo("Gói thầu 14");
        assertThat(overwritten.getNote()).isNull();                      // ghi đè cả bản ghi theo dòng file
        assertThat(overwritten.getStatus()).isEqualTo(1);                // file không ghi "Hết" → Hiệu lực
        assertThat(overwritten.getCreatedBy()).isEqualTo("nguoi.tao");
        assertThat(overwritten.getUpdatedBy()).isEqualTo(USER);
        assertThat(otherBranch.getUpdatedBy()).isNull();
    }

    @Test
    @DisplayName("Nhập file: Trạng thái mặc định Hiệu lực, ô có chữ 'Hết' → Hết hiệu lực; Người tạo / Ngày tạo trong file bị bỏ qua")
    void importFile_statusAndAuditColumns() {
        stubImportLookups();

        service.importFile(xlsxFile(
                line("S-1", ImportColumn.STATUS, "Hết hiệu lực", ImportColumn.CREATED_BY, "nguoi.khac",
                        ImportColumn.CREATED_AT, "01/01/2020 08:00"),
                line("S-2", ImportColumn.STATUS, "Hiệu lực"),
                line("S-3", ImportColumn.STATUS, "het hieu luc")), List.of());

        ArgumentCaptor<DocRegister> saved = ArgumentCaptor.forClass(DocRegister.class);
        verify(repository, times(3)).saveAndFlush(saved.capture());
        assertThat(saved.getAllValues()).extracting(DocRegister::getStatus).containsExactly(0, 1, 0);
        assertThat(saved.getAllValues().get(0).getCreatedBy()).isEqualTo(USER);
        assertThat(saved.getAllValues().get(0).getCreatedAt()).isAfter(java.time.LocalDateTime.of(2026, 1, 1, 0, 0));
    }

    @Test
    @DisplayName("Nhập file: ngày yyyy-mm-dd (file BA) và dd/mm/yyyy; Số HĐ có trong Quản lý hợp đồng → Ngày ký theo HĐ, không có → theo cột file")
    void importFile_datesAndContractSignDate() {
        stubImportLookups();

        service.importFile(xlsxFile(
                line("D-1", ImportColumn.DOC_DATE, "2026-06-04", ImportColumn.CONTRACT_SIGN_DATE, "2000-01-01"),
                line("D-2", ImportColumn.CONTRACT_NO, "HD-NGOAI", ImportColumn.CONTRACT_SIGN_DATE, "2026-05-22",
                        ImportColumn.PHYS_SAMPLE_DATE, "26/05/2026", ImportColumn.PHYS_RESULT_DATE, "2026-06-03")), List.of());

        ArgumentCaptor<DocRegister> saved = ArgumentCaptor.forClass(DocRegister.class);
        verify(repository, times(2)).saveAndFlush(saved.capture());
        DocRegister first = saved.getAllValues().get(0);
        assertThat(first.getDocDate()).isEqualTo(LocalDate.of(2026, 6, 4));
        assertThat(first.getContractSignDate()).isEqualTo(LocalDate.of(2026, 9, 20));   // theo hợp đồng HD-1
        DocRegister second = saved.getAllValues().get(1);
        assertThat(second.getContractNo()).isEqualTo("HD-NGOAI");
        assertThat(second.getContractSignDate()).isEqualTo(LocalDate.of(2026, 5, 22));
        assertThat(second.getPhysSampleDate()).isEqualTo(LocalDate.of(2026, 5, 26));
        assertThat(second.getPhysResultDate()).isEqualTo(LocalDate.of(2026, 6, 3));
    }

    @Test
    @DisplayName("Nhập file: Tổ chức giám định/thử nghiệm khớp danh mục → tên chuẩn; không khớp → lưu nguyên chữ trong file")
    void importFile_organizationsKeepFileText() {
        stubImportLookups();

        service.importFile(xlsxFile(line("O-1", ImportColumn.INSPECTION_ORG, "cong ty tnhh giam dinh vinacontrol",
                ImportColumn.TEST_ORG, "Trung tâm phân tích và thử nghiệm 2 - Vinacontrol")), List.of());

        ArgumentCaptor<DocRegister> saved = ArgumentCaptor.forClass(DocRegister.class);
        verify(repository).saveAndFlush(saved.capture());
        assertThat(saved.getValue().getInspectionOrg()).isEqualTo(ORG);
        assertThat(saved.getValue().getTestOrg()).isEqualTo("Trung tâm phân tích và thử nghiệm 2 - Vinacontrol");
    }

    @Test
    @DisplayName("Nhập file: chỉ chặn điều DB không nhận — thiếu Ngày cấp, Số HĐ quá 50 byte, Số chứng thư quá dài")
    void importFile_rejectsOnlyWhatDatabaseCannotStore() {
        stubImportLookups();

        DocRegisterImportResultDto result = service.importFile(xlsxFile(
                line("V-1", ImportColumn.DOC_DATE, ""),
                line("V-2", ImportColumn.CONTRACT_NO, "H".repeat(51)),
                line("V".repeat(51)),
                line("V-4", ImportColumn.CONTRACT_NO, "", ImportColumn.DOC_TYPE, "", ImportColumn.GOODS_CATEGORY, "",
                        ImportColumn.GOODS, "", ImportColumn.INSPECTION_ORG, "")), List.of());

        assertThat(result.getImported()).isEqualTo(1);                   // V-4: ô bắt buộc của form trống vẫn nhập
        assertThat(result.getErrors()).hasSize(3);
        assertThat(result.getErrors().get(0)).contains("docRegister.validation.docDate.required");
        assertThat(result.getErrors().get(1)).contains("docRegister.import.cell.tooLong[Số hợp đồng, 50]");
        assertThat(result.getErrors().get(2)).contains("docRegister.validation.docNo.tooLong");
    }

    @Test
    @DisplayName("Nhập file: MỖI dòng một giao dịch riêng (REQUIRES_NEW); một dòng nổ lỗi hệ thống không làm mất các dòng đúng")
    void importFile_eachRowInOwnTransactionAndSystemErrorIsolated() {
        stubImportLookups();
        when(repository.saveAndFlush(any(DocRegister.class))).thenAnswer(call -> {
            DocRegister entity = call.getArgument(0);
            if ("BAD".equals(entity.getDocNo())) {
                throw new IllegalStateException("kết nối đứt");
            }
            entity.setDocRegisterId(100L);
            return entity;
        });

        DocRegisterImportResultDto result = service.importFile(xlsxFile(line("OK-1"), line("BAD"), line("OK-2")), List.of());

        assertThat(result.getImported()).isEqualTo(2);
        assertThat(result.getErrors()).singleElement().asString()
                .startsWith("docRegister.import.row.error[3,").contains("docRegister.import.row.saveFailed");
        verify(transactionManager, times(3)).getTransaction(argThat((TransactionDefinition definition) ->
                definition != null && definition.getPropagationBehavior() == TransactionDefinition.PROPAGATION_REQUIRES_NEW));
        verify(transactionManager, times(2)).commit(any(TransactionStatus.class));
        verify(transactionManager, times(1)).rollback(any(TransactionStatus.class));
    }

    @Test
    @DisplayName("Nhập file: cùng hợp đồng / tổ chức lặp ở nhiều dòng chỉ tra danh mục MỘT lần (bộ nhớ đệm của lượt nhập)")
    void importFile_referencesLookedUpOncePerFile() {
        stubImportLookups();
        @SuppressWarnings("unchecked")
        Map<ImportColumn, String>[] lines = new Map[50];
        for (int i = 0; i < lines.length; i++) {
            lines[i] = line("N-" + i);
        }

        DocRegisterImportResultDto result = service.importFile(xlsxFile(lines), List.of());

        assertThat(result.getImported()).isEqualTo(50);
        verify(repository, times(1)).findContractByNo("HD-1");
        verify(repository, times(1)).findApDomainOptions("INSPECTIONORG");
        verify(repository, times(1)).findApDomainOptions("QUALITY_DOC_TYPE");
    }

    @Test
    @DisplayName("Nhập file: loại hàng trùng tên mà CẢ HAI đều có tên hàng đó → không chọn bừa (để trống), vẫn nhập; nhập mã thì rõ")
    void importFile_ambiguousNamesLeftEmptyAndCodesResolve() {
        stubImportLookups();
        when(goodsCategoryRepository.findByStatusOrderByCategoryNameAsc(1)).thenReturn(List.of(
                category(4L, "Lương thực", 1), category(5L, "Lương thực", 1)));
        when(goodsRepository.findByStatusOrderByGoodsNameAsc(1)).thenReturn(List.of(
                goods(6L, "Gạo tẻ", 4L, 1), goods(7L, "Gạo tẻ", 5L, 1)));

        DocRegisterImportResultDto result = service.importFile(xlsxFile(
                line("N-1"),
                line("N-2", ImportColumn.GOODS_CATEGORY, "C5", ImportColumn.GOODS, "G7")), List.of());

        assertThat(result.getImported()).isEqualTo(2);
        ArgumentCaptor<DocRegister> saved = ArgumentCaptor.forClass(DocRegister.class);
        verify(repository, times(2)).saveAndFlush(saved.capture());
        assertThat(saved.getAllValues().get(0).getGoodsCategoryId()).isNull();
        assertThat(saved.getAllValues().get(0).getGoodsId()).isNull();
        assertThat(saved.getAllValues().get(1).getGoodsCategoryId()).isEqualTo(5L);
        assertThat(saved.getAllValues().get(1).getGoodsId()).isEqualTo(7L);
    }

    @Test
    @DisplayName("Nhập file: loại hàng trùng tên nhưng chỉ MỘT loại có tên hàng đó thì chọn đúng loại đó")
    void importFile_duplicateCategoryNamePicksCategoryContainingGoods() {
        stubImportLookups();
        when(goodsCategoryRepository.findByStatusOrderByCategoryNameAsc(1)).thenReturn(List.of(
                category(4L, "Lương thực", 1), category(5L, "Lương thực", 1)));

        DocRegisterImportResultDto result = service.importFile(xlsxFile(line("N-1")), List.of());

        assertThat(result.getImported()).isEqualTo(1);
        ArgumentCaptor<DocRegister> saved = ArgumentCaptor.forClass(DocRegister.class);
        verify(repository).saveAndFlush(saved.capture());
        assertThat(saved.getValue().getGoodsCategoryId()).isEqualTo(5L);
        assertThat(saved.getValue().getGoodsId()).isEqualTo(7L);
    }

    @Test
    @DisplayName("Nhập file: KHÔNG áp quy tắc 'chỉ Lương thực + Muối trắng' (md) — dòng thuộc loại khác vẫn nhập, lưu đúng khóa")
    void importFile_notRestrictedToFoodAndSaltCategories() {
        stubImportLookups();
        when(goodsCategoryRepository.findByStatusOrderByCategoryNameAsc(1)).thenReturn(List.of(
                foodCategory(5L, 1), category(9L, "Vật tư", 1)));
        when(goodsRepository.findByStatusOrderByGoodsNameAsc(1)).thenReturn(List.of(
                goods(7L, "Gạo tẻ", 5L, 1), goods(30L, "Máy bơm", 9L, 1)));

        DocRegisterImportResultDto result = service.importFile(xlsxFile(
                line("VT-1", ImportColumn.GOODS_CATEGORY, "Vật tư", ImportColumn.GOODS, "Máy bơm")), List.of());

        assertThat(result.getErrors()).isEmpty();
        assertThat(result.getImported()).isEqualTo(1);
        ArgumentCaptor<DocRegister> saved = ArgumentCaptor.forClass(DocRegister.class);
        verify(repository).saveAndFlush(saved.capture());
        assertThat(saved.getValue().getGoodsCategoryId()).isEqualTo(9L);
        assertThat(saved.getValue().getGoodsId()).isEqualTo(30L);
    }

    @Test
    @DisplayName("Nhập file: Điểm kho khớp (tên / mã) thì lưu khóa; trùng tên nhiều kho hoặc không có trong Chi cục → lưu nguyên chữ, vẫn nhập")
    void importFile_warehouseMatchedOrLeftEmpty() {
        stubImportLookups();
        when(warehouseRepository.findByParentIdAndWhLevelAndStatusOrderByCodeAsc(6L, "SITE", 1)).thenReturn(List.of(
                site(10L, "DK-1", "Kho Phúc Lý", 6L), site(11L, "DK-2", "Kho Phúc Lý", 6L)));

        DocRegisterImportResultDto result = service.importFile(xlsxFile(
                line("W-1", ImportColumn.WAREHOUSE, "DK-2"),
                line("W-2", ImportColumn.WAREHOUSE, "Kho Phúc Lý"),
                line("W-3", ImportColumn.WAREHOUSE, "ĐK8.KV1 - Kho Phúc Yên")), List.of());

        assertThat(result.getImported()).isEqualTo(3);
        ArgumentCaptor<DocRegister> saved = ArgumentCaptor.forClass(DocRegister.class);
        verify(repository, times(3)).saveAndFlush(saved.capture());
        assertThat(saved.getAllValues()).extracting(DocRegister::getWarehouseId).containsExactly(11L, null, null);
        assertThat(saved.getAllValues()).extracting(DocRegister::getWarehouseName)
                .containsExactly(null, "Kho Phúc Lý", "ĐK8.KV1 - Kho Phúc Yên");
    }

    @Test
    @DisplayName("Nhập file: số lượng dạng chữ — '12,5', '1.234,5', '1.234.567' đọc đúng; '1.234' mơ hồ bị từ chối; chuỗi quá dài bị từ chối")
    void importFile_quantityText() {
        stubImportLookups();
        MockMultipartFile file = xlsxFile(
                line("Q-1", ImportColumn.QUANTITY, "12,5"),
                line("Q-2", ImportColumn.QUANTITY, "1.234,5"),
                line("Q-3", ImportColumn.QUANTITY, "1.234.567"),
                line("Q-4", ImportColumn.QUANTITY, "1.234"),
                line("Q-5", ImportColumn.QUANTITY, "9".repeat(40)),
                line("Q-6", ImportColumn.QUANTITY, "abc"));

        DocRegisterImportResultDto result = service.importFile(file, List.of());

        assertThat(result.getImported()).isEqualTo(3);
        ArgumentCaptor<DocRegister> saved = ArgumentCaptor.forClass(DocRegister.class);
        verify(repository, times(3)).saveAndFlush(saved.capture());
        assertThat(saved.getAllValues()).extracting(DocRegister::getInspectedQty).usingComparatorForType(
                BigDecimal::compareTo, BigDecimal.class).containsExactly(
                new BigDecimal("12.5"), new BigDecimal("1234.5"), new BigDecimal("1234567"));
        assertThat(result.getErrors().get(0)).contains("docRegister.import.quantity.ambiguous[1.234]");
        assertThat(result.getErrors().get(1)).contains("docRegister.import.quantity.invalid");
        assertThat(result.getErrors().get(2)).contains("docRegister.import.quantity.invalid");
    }

    @Test
    @DisplayName("Nhập file: file lớn hơn 5 MB bị từ chối ngay (số MB truyền dạng chuỗi), không đọc nội dung")
    void importFile_tooLargeRejectedBeforeReading() {
        MockMultipartFile big = new MockMultipartFile("file", "lon.xlsx", "application/octet-stream", new byte[5 * 1024 * 1024 + 1]);
        List<org.springframework.web.multipart.MultipartFile> attachments = List.of();

        assertThatThrownBy(() -> service.importFile(big, attachments)).isInstanceOf(ValidationException.class)
                .hasMessageStartingWith("docRegister.import.file.tooLarge");
        verify(messageHelper).getMessage("docRegister.import.file.tooLarge", "5");
        verify(repository, never()).saveAndFlush(any(DocRegister.class));
    }

    @Test
    @DisplayName("Nhập file: thiếu cột bắt buộc / cột lạ → 'File chưa đúng định dạng' + 2 dòng chi tiết; quá 5000 dòng bị từ chối; không lưu dòng nào")
    void importFile_wrongFormatAndTooManyRowsRejected() {
        stubImportLookups();
        List<org.springframework.web.multipart.MultipartFile> attachments = List.of();
        MockMultipartFile wrongHeader = xlsx(List.of("Số hợp đồng", "Số chứng thư / Số phiếu", "Cột lạ"),
                List.of(List.of("HD-1", "N-1", "x")));
        assertThatThrownBy(() -> service.importFile(wrongHeader, attachments))
                .isInstanceOf(ValidationException.class)
                .hasMessage("""
                        docRegister.import.file.wrongFormat
                        docRegister.import.header.missing[Loại chứng từ (*), Ngày cấp (*), Loại hàng (*), Tên hàng hóa (*), \
                        Tổ chức giám định (*), File tài liệu đính kèm (*)]
                        docRegister.import.header.invalid[Cột lạ]""");

        @SuppressWarnings("unchecked")
        Map<ImportColumn, String>[] lines = new Map[5001];
        for (int i = 0; i < lines.length; i++) {
            lines[i] = line("N-" + i);
        }
        MockMultipartFile tooManyRows = xlsxFile(lines);
        assertThatThrownBy(() -> service.importFile(tooManyRows, attachments))
                .isInstanceOf(ValidationException.class)
                .hasMessageStartingWith("docRegister.import.file.tooManyRows[5000]");
        verify(repository, never()).saveAndFlush(any(DocRegister.class));
    }

    @Test
    @DisplayName("Nhập file: không chọn file, sai đuôi (cả .csv), file hỏng, không có dòng dữ liệu đều bị từ chối bằng thông báo rõ")
    void importFile_rejectsBadFiles() {
        List<org.springframework.web.multipart.MultipartFile> none = List.of();
        assertThatThrownBy(() -> service.importFile(null, none)).hasMessageStartingWith("docRegister.import.file.required");
        assertThatThrownBy(() -> service.importFile(new MockMultipartFile("file", "a.xlsx", "application/octet-stream", new byte[0]), none))
                .hasMessageStartingWith("docRegister.import.file.required");
        assertThatThrownBy(() -> service.importFile(new MockMultipartFile("file", "a.csv", "text/csv", new byte[] {1}), none))
                .hasMessageStartingWith("docRegister.import.file.unsupported");
        assertThatThrownBy(() -> service.importFile(new MockMultipartFile("file", "a.xlsx", "application/octet-stream",
                "hỏng".getBytes(StandardCharsets.UTF_8)), none))
                .hasMessageStartingWith("docRegister.import.file.unreadable");
        MockMultipartFile headerOnly = xlsxFile();
        assertThatThrownBy(() -> service.importFile(headerOnly, none)).hasMessageStartingWith("docRegister.import.file.empty");
    }

    @Test
    @DisplayName("Nhập file: tệp đính kèm KHÔNG bắt buộc; có chọn kèm thì khớp theo tên ở cột File tài liệu đính kèm (sai tên báo lỗi), tệp gắn vào chứng thư")
    void importFile_optionalAttachments() {
        stubImportLookups();

        DocRegisterImportResultDto withoutFiles = service.importFile(xlsxFile(
                line("A-0", ImportColumn.ATTACHMENTS, "a.pdf")), List.of());
        assertThat(withoutFiles.getImported()).isEqualTo(1);
        verify(documentService, never()).createDocument(any(), any());

        assertThatThrownBy(() -> service.importFile(xlsxFile(line("A-0")), List.of(
                new MockMultipartFile("attachments", "rong.pdf", "application/pdf", new byte[0]))))
                .hasMessageStartingWith("docRegister.import.attachment.empty[rong.pdf]");

        DocRegisterImportResultDto result = service.importFile(xlsxFile(
                line("A-1", ImportColumn.ATTACHMENTS, "A.PDF , b.pdf"),                 // khớp không phân biệt hoa/thường
                line("A-2"),                                                           // không ghi tên tệp: vẫn nhập
                line("A-3", ImportColumn.ATTACHMENTS, "khong-co.pdf"),
                line("A-4", ImportColumn.DOC_DATE, "31/02/2026", ImportColumn.ATTACHMENTS, "a.pdf")), files("a.pdf", "b.pdf"));

        assertThat(result.getImported()).isEqualTo(2);
        assertThat(result.getErrors()).hasSize(2);
        assertThat(result.getErrors().get(0)).contains("docRegister.import.attachment.notFound[khong-co.pdf]");
        assertThat(result.getErrors().get(1)).contains("docRegister.import.date.invalid");
        // Chỉ dòng đúng mới tải tệp: 2 tệp của dòng A-1, mỗi tệp một tài liệu mang đúng tên tệp, gắn vào chứng thư
        ArgumentCaptor<com.fis.inventory.model.request.DocumentReq> req =
                ArgumentCaptor.forClass(com.fis.inventory.model.request.DocumentReq.class);
        verify(documentService, times(2)).createDocument(req.capture(), any());
        assertThat(req.getAllValues()).extracting("documentName").containsExactly("a.pdf", "b.pdf");
        assertThat(req.getAllValues()).extracting("documentType").containsOnly("DOC_REGISTER");
        verify(documentService, times(2)).linkDocumentToObject(900L, "DOC_REGISTER", 100L, "ATTACHMENT");
    }

    @Test
    @DisplayName("Nhập file: file tham chiếu BA Import-chung-thu-CTGD-Gao-2026.xlsx (458 dòng, cột tệp để trống) nhập đủ 458 dòng")
    void importFile_baReferenceFile() throws Exception {
        stubImportLookups();
        byte[] bytes;
        try (var in = getClass().getResourceAsStream("/doc-register/Import-chung-thu-CTGD-Gao-2026.xlsx")) {
            assertThat(in).isNotNull();
            bytes = in.readAllBytes();
        }

        DocRegisterImportResultDto result = service.importFile(
                new MockMultipartFile("file", "Import-chung-thu-CTGD-Gao-2026.xlsx", "application/octet-stream", bytes),
                List.of());

        assertThat(result.getErrors()).isEmpty();
        assertThat(result.getImported()).isEqualTo(458);
        verify(repository, times(458)).saveAndFlush(any(DocRegister.class));
    }

    private void stubImportLookups() {
        // Tệp tải lên khi nhập trở thành tài liệu 900 (đã có file, do chính người nhập tải) — xem stubAttachmentDocument.
        when(documentService.createDocument(any(), any())).thenReturn(DocumentRes.builder().documentId(900L).build());
        when(goodsCategoryRepository.findByStatusOrderByCategoryNameAsc(1)).thenReturn(List.of(category(5L, "Lương thực", 1)));
        when(goodsRepository.findByStatusOrderByGoodsNameAsc(1)).thenReturn(List.of(goods(7L, "Gạo tẻ", 5L, 1)));
        when(repository.findSupplierOptions()).thenReturn(List.of());
    }

    /**
     * Một dòng file nhập — mặc định là dòng đủ các ô form (HD-1, Chứng thư giám định, Ngày cấp 10/06/2026, Lương thực / Gạo
     * tẻ, {@link #ORG}); {@code overrides} là các cặp (cột, giá trị) ghi đè.
     */
    private static Map<ImportColumn, String> line(String docNo, Object... overrides) {
        Map<ImportColumn, String> cells = new java.util.EnumMap<>(ImportColumn.class);
        cells.put(ImportColumn.CONTRACT_NO, "HD-1");
        cells.put(ImportColumn.DOC_TYPE, "Chứng thư giám định");
        cells.put(ImportColumn.DOC_NO, docNo);
        cells.put(ImportColumn.DOC_DATE, "10/06/2026");
        cells.put(ImportColumn.GOODS_CATEGORY, "Lương thực");
        cells.put(ImportColumn.GOODS, "Gạo tẻ");
        cells.put(ImportColumn.INSPECTION_ORG, ORG);
        for (int i = 0; i < overrides.length; i += 2) {
            cells.put((ImportColumn) overrides[i], (String) overrides[i + 1]);
        }
        return cells;
    }

    /** File nhập đủ 28 cột theo file mẫu (tiêu đề có " (*)") + các dòng {@code lines}. */
    @SafeVarargs
    private static MockMultipartFile xlsxFile(Map<ImportColumn, String>... lines) {
        List<String> headers = Arrays.stream(ImportColumn.values()).map(ImportColumn::templateLabel).toList();
        List<List<String>> rows = Arrays.stream(lines)
                .map(cells -> Arrays.stream(ImportColumn.values()).map(c -> cells.getOrDefault(c, "")).toList())
                .toList();
        return xlsx(headers, rows);
    }

    /** Workbook 1 sheet: dòng 1 = {@code headers}, các dòng sau = {@code rows} (ô chữ; ô rỗng không tạo). */
    private static MockMultipartFile xlsx(List<String> headers, List<List<String>> rows) {
        try (org.apache.poi.ss.usermodel.Workbook workbook = new org.apache.poi.xssf.usermodel.XSSFWorkbook();
             java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream()) {
            org.apache.poi.ss.usermodel.Sheet sheet = workbook.createSheet("Sheet1");
            org.apache.poi.ss.usermodel.Row header = sheet.createRow(0);
            for (int c = 0; c < headers.size(); c++) {
                header.createCell(c).setCellValue(headers.get(c));
            }
            for (int r = 0; r < rows.size(); r++) {
                org.apache.poi.ss.usermodel.Row row = sheet.createRow(r + 1);
                for (int c = 0; c < rows.get(r).size(); c++) {
                    if (!rows.get(r).get(c).isEmpty()) {
                        row.createCell(c).setCellValue(rows.get(r).get(c));
                    }
                }
            }
            workbook.write(out);
            return new MockMultipartFile("file", "nhap.xlsx", "application/octet-stream", out.toByteArray());
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Các tệp đính kèm chọn cùng file nhập (part {@code attachments}). */
    private static List<org.springframework.web.multipart.MultipartFile> files(String... names) {
        List<org.springframework.web.multipart.MultipartFile> list = new java.util.ArrayList<>();
        for (String name : names) {
            list.add(new MockMultipartFile("attachments", name, "application/pdf", new byte[] {1, 2, 3}));
        }
        return list;
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Hỗ trợ
    // ---------------------------------------------------------------------------------------------------------------

    private static SearchRequest<DocRegisterFilterRequest> pagedRequest(int page, int size) {
        SearchRequest<DocRegisterFilterRequest> request = new SearchRequest<>();
        request.setFilter(new DocRegisterFilterRequest());
        Pagination pagination = new Pagination();
        pagination.setPage(page);
        pagination.setSize(size);
        request.setPagination(pagination);
        return request;
    }

    private static SortField sort(String field, SortDirection direction) {
        SortField sort = new SortField();
        sort.setField(field);
        sort.setDirection(direction);
        return sort;
    }

    /** Khẳng định thêm mới BỊ CHẶN với khóa message mong đợi sau khi áp {@code mutation} lên DTO hợp lệ. */
    private void assertBlocked(Consumer<DocRegisterDto> mutation, String expectedKey) {
        DocRegisterDto dto = validDto();
        mutation.accept(dto);
        assertThatThrownBy(() -> service.create(dto))
                .isInstanceOf(ValidationException.class)
                .hasMessageStartingWith(expectedKey);
    }

    private DocRegisterDto validDto() {
        return DocRegisterDto.builder()
                .contractNo("HD-1").docTypeCode("CTGD").docNo("26C01GND04453-01").docDate(LocalDate.of(2026, 6, 10))
                .goodsCategoryId(5L).goodsId(7L).inspectionOrg(ORG)
                .attachments(List.of(attachment(900L, "Chứng thư.pdf")))
                .build();
    }

    private static DocRegisterAttachmentDto attachment(Long documentId, String name) {
        return DocRegisterAttachmentDto.builder().documentId(documentId).documentName(name).build();
    }

    private static DocumentLink link(Long documentId) {
        return DocumentLink.builder().linkId(documentId * 10).documentId(documentId).objectType("DOC_REGISTER")
                .objectId(100L).linkRole("ATTACHMENT").build();
    }

    private static DocRegister existing(Long id, int status) {
        DocRegister entity = new DocRegister();
        entity.setDocRegisterId(id);
        entity.setContractNo("HD-1");
        entity.setDocTypeCode("CTGD");
        entity.setDocNo("N-OLD");
        entity.setDocDate(LocalDate.of(2026, 5, 1));
        entity.setGoodsCategoryId(5L);
        entity.setGoodsId(7L);
        entity.setInspectionOrg(ORG);
        entity.setStatus(status);
        entity.setCreatedBy("nguoi.tao");
        entity.setOrgUnitId(CHI_CUC_ID);
        return entity;
    }

    private static GoodsCategory category(Long id, String name, int status) {
        return GoodsCategory.builder().id(id).categoryCode("C" + id).categoryName(name).status(status).build();
    }

    /** Loại Lương thực — mã lấy từ hằng số của service nên test không phụ thuộc giá trị mã thật trên DEV. */
    private static GoodsCategory foodCategory(Long id, int status) {
        return GoodsCategory.builder().id(id).categoryCode("LT").categoryName("Lương thực").status(status).build();
    }

    /** Loại Muối trắng — xem {@link #foodCategory}. */
    private static GoodsCategory saltCategory(Long id, int status) {
        return GoodsCategory.builder().id(id).categoryCode("MUOI").categoryName("Muối trắng").status(status).build();
    }

    private static Goods goods(Long id, String name, Long categoryId, int status) {
        return Goods.builder().goodsId(id).goodsCode("G" + id).goodsName(name).goodsCategoryId(categoryId).status(status).build();
    }

    private static Warehouse site(Long id, String code, String name, Long parentId) {
        return warehouse(id, code, name, "SITE", parentId);
    }

    private static Warehouse warehouse(Long id, String code, String name, String level, Long parentId) {
        return Warehouse.builder().id(id).code(code).name(name).whLevel(level).parentId(parentId).status(1).build();
    }

    private static List<Object[]> rows(Object[]... rows) {
        return Arrays.asList(rows);
    }
}
