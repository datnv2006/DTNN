package com.fis.inventory.service.impl;

import com.fis.common.constants.ZoneIdConstants;
import com.fis.common.model.Pagination;
import com.fis.common.model.request.SearchRequest;
import com.fis.core.helper.MessageHelper;
import com.fis.inventory.dto.MinistryQualityCheckDto;
import com.fis.inventory.dto.MinistryQualityCheckAttachmentDto;
import com.fis.inventory.entity.Goods;
import com.fis.inventory.entity.GoodsCategory;
import com.fis.inventory.entity.GoodsCategoryMinistry;
import com.fis.inventory.entity.MinistryQualityCheck;
import com.fis.inventory.entity.Warehouse;
import com.fis.inventory.model.mapper.MinistryQualityCheckMapper;
import com.fis.inventory.model.repo.MinistryNameProjection;
import com.fis.inventory.model.repo.UomNameProjection;
import com.fis.inventory.model.request.MinistryQualityCheckFilterRequest;
import com.fis.inventory.model.request.DocumentReq;
import com.fis.inventory.model.response.DocumentFileRes;
import com.fis.inventory.repository.GoodsCategoryMinistryRepository;
import com.fis.inventory.repository.GoodsCategoryRepository;
import com.fis.inventory.repository.GoodsRepository;
import com.fis.inventory.repository.MinistryQualityCheckRepository;
import com.fis.inventory.repository.WarehouseRepository;
import com.fis.inventory.service.DocumentService;
import com.fis.inventory.model.response.DocumentRes;
import jakarta.validation.ValidationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.transaction.PlatformTransactionManager;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class MinistryQualityCheckWriteRulesTest {

    private MinistryQualityCheckRepository repository;
    private GoodsRepository goodsRepository;
    private GoodsCategoryRepository goodsCategoryRepository;
    private GoodsCategoryMinistryRepository categoryMinistryRepository;
    private WarehouseRepository warehouseRepository;
    private MinistryQualityCheckMapper mapper;
    private DocumentService documentService;
    private MinistryQualityCheckServiceImpl service;

    @BeforeEach
    void setUp() {
        repository = mock(MinistryQualityCheckRepository.class);
        goodsRepository = mock(GoodsRepository.class);
        goodsCategoryRepository = mock(GoodsCategoryRepository.class);
        categoryMinistryRepository = mock(GoodsCategoryMinistryRepository.class);
        warehouseRepository = mock(WarehouseRepository.class);
        mapper = mock(MinistryQualityCheckMapper.class);
        documentService = mock(DocumentService.class);
        MessageHelper messageHelper = mock(MessageHelper.class);
        when(messageHelper.getMessage(any(), any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(messageHelper.getMessage(any())).thenAnswer(invocation -> invocation.getArgument(0));
        service = new MinistryQualityCheckServiceImpl(
                repository,
                mapper,
                goodsRepository,
                goodsCategoryRepository,
                categoryMinistryRepository,
                warehouseRepository,
                messageHelper,
                documentService,
                new MinistryQualityCheckExcelHelper(),
                mock(PlatformTransactionManager.class));
    }

    @Test
    void searchEnrichesRowsWithMinistryAndGoodsCategoryAndKeepsUpdateAuditFields() {
        LocalDateTime updatedAt = LocalDateTime.of(2026, 10, 28, 10, 30);
        MinistryQualityCheck record = MinistryQualityCheck.builder()
                .checkId(42L)
                .goodsId(10L)
                .warehouseId(2L)
                .updatedBy("editor")
                .updatedAt(updatedAt)
                .build();
        MinistryQualityCheckDto dto = MinistryQualityCheckDto.builder()
                .checkId(42L)
                .goodsId(10L)
                .warehouseId(2L)
                .updatedBy("editor")
                .updatedAt(updatedAt)
                .build();
        Goods goods = Goods.builder()
                .goodsId(10L)
                .goodsName("Gạo")
                .goodsCategoryId(20L)
                .uom("KG")
                .build();
        GoodsCategory category = GoodsCategory.builder().id(20L).categoryName("Lương thực").build();
        Warehouse childWarehouse = Warehouse.builder().id(2L).name("Kho A").parentId(1L).whLevel("SITE").build();
        Warehouse ministryWarehouse = Warehouse.builder().id(1L).code("M01").whLevel(null).build();
        MinistryNameProjection ministry = mock(MinistryNameProjection.class);
        UomNameProjection uom = mock(UomNameProjection.class);
        when(repository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(java.util.List.of(record)));
        when(mapper.toDtos(java.util.List.of(record))).thenReturn(java.util.List.of(dto));
        when(goodsRepository.findByGoodsIdIn(java.util.List.of(10L))).thenReturn(java.util.List.of(goods));
        when(goodsRepository.findUomNamesByCodeIn(java.util.List.of("KG"))).thenReturn(java.util.List.of(uom));
        when(uom.getCode()).thenReturn("KG");
        when(uom.getName()).thenReturn("Kilogram");
        when(goodsCategoryRepository.findByIdIn(java.util.List.of(20L))).thenReturn(java.util.List.of(category));
        when(warehouseRepository.findByIdIn(java.util.List.of(2L))).thenReturn(java.util.List.of(childWarehouse));
        when(warehouseRepository.findByIdIn(java.util.List.of(1L))).thenReturn(java.util.List.of(ministryWarehouse));
        when(categoryMinistryRepository.findMinistryNamesByCodes(java.util.List.of("M01")))
                .thenReturn(java.util.List.of(ministry));
        when(ministry.getCode()).thenReturn("M01");
        when(ministry.getName()).thenReturn("Bộ A");

        SearchRequest<MinistryQualityCheckFilterRequest> request = new SearchRequest<>();
        Pagination pagination = new Pagination();
        pagination.setPage(1);
        pagination.setSize(10);
        request.setPagination(pagination);

        var result = service.search(request);

        assertThat(result.getContent()).singleElement().satisfies(row -> {
            assertThat(row.getMinistryCode()).isEqualTo("M01");
            assertThat(row.getMinistryName()).isEqualTo("Bộ A");
            assertThat(row.getGoodsCategoryId()).isEqualTo(20L);
            assertThat(row.getGoodsCategoryName()).isEqualTo("Lương thực");
            assertThat(row.getGoodsName()).isEqualTo("Gạo");
            assertThat(row.getUom()).isEqualTo("Kilogram");
            assertThat(row.getWarehouseName()).isEqualTo("Kho A");
            assertThat(row.getUpdatedBy()).isEqualTo("editor");
            assertThat(row.getUpdatedAt()).isEqualTo(updatedAt);
        });
    }

    @Test
    void createRejectsInspectionDateAfterToday() {
        Goods goods = Goods.builder().goodsId(10L).goodsCategoryId(20L).build();
        when(goodsRepository.findByGoodsIdAndScopeAndStatus(10L, "BO_NGANH", 1))
                .thenReturn(Optional.of(goods));
        when(categoryMinistryRepository.existsByGoodsCategoryIdAndMinistryCode(20L, "M01"))
                .thenReturn(true);
        when(warehouseRepository.findFirstByCodeAndWhLevelIsNullAndParentIdIsNull("M01"))
                .thenReturn(Optional.of(Warehouse.builder().id(1L).code("M01").build()));
        when(warehouseRepository.findById(2L))
                .thenReturn(Optional.of(Warehouse.builder().id(2L).parentId(1L).build()));

        MinistryQualityCheckDto dto = validDto();
        dto.setCheckDate(LocalDate.now(ZoneIdConstants.ASIA_HO_CHI_MINH).plusDays(1));

        assertThatThrownBy(() -> service.create(dto, java.util.List.of()))
                .isInstanceOf(ValidationException.class);
        verify(repository, never()).save(any(MinistryQualityCheck.class));
    }

    @Test
    void updateRejectsRecordsCreatedMoreThanSevenDaysAgo() {
        LocalDateTime createdAt = LocalDate.now(ZoneIdConstants.ASIA_HO_CHI_MINH)
                .minusDays(8).atStartOfDay();
        MinistryQualityCheck record = MinistryQualityCheck.builder()
                .checkId(42L)
                .createdAt(createdAt)
                .build();
        when(repository.findById(42L)).thenReturn(Optional.of(record));

        assertThatThrownBy(() -> service.update(
                MinistryQualityCheckDto.builder().checkId(42L).build(), java.util.List.of()))
                .isInstanceOf(ValidationException.class);
        verify(repository, never()).save(any(MinistryQualityCheck.class));
    }

    @Test
    void deleteRejectsRecordsCreatedMoreThanSevenDaysAgo() {
        LocalDateTime createdAt = LocalDate.now(ZoneIdConstants.ASIA_HO_CHI_MINH)
                .minusDays(8).atStartOfDay();
        MinistryQualityCheck record = MinistryQualityCheck.builder()
                .checkId(42L)
                .createdAt(createdAt)
                .build();
        when(repository.findById(42L)).thenReturn(Optional.of(record));

        assertThatThrownBy(() -> service.delete(42L))
                .isInstanceOf(ValidationException.class);
        verify(repository, never()).delete(any(MinistryQualityCheck.class));
    }

    @Test
    void updateAllowsRecordCreatedExactlySevenDaysAgo() {
        LocalDate today = LocalDate.now(ZoneIdConstants.ASIA_HO_CHI_MINH);
        Goods goods = Goods.builder().goodsId(10L).goodsCategoryId(20L).uom("KG").build();
        GoodsCategoryMinistry categoryMinistry = new GoodsCategoryMinistry();
        categoryMinistry.setMinistryCode("M01");
        MinistryQualityCheck record = MinistryQualityCheck.builder()
                .checkId(42L)
                .createdAt(today.minusDays(7).atStartOfDay())
                .goodsId(10L)
                .build();

        when(repository.findById(42L)).thenReturn(Optional.of(record));
        when(goodsRepository.findByGoodsIdAndScopeAndStatus(10L, "BO_NGANH", 1))
                .thenReturn(Optional.of(goods));
        when(categoryMinistryRepository.existsByGoodsCategoryIdAndMinistryCode(20L, "M01"))
                .thenReturn(true);
        when(categoryMinistryRepository.findFirstByGoodsCategoryIdOrderBySortOrderAscIdAsc(20L))
                .thenReturn(Optional.of(categoryMinistry));
        when(warehouseRepository.findFirstByCodeAndWhLevelIsNullAndParentIdIsNull("M01"))
                .thenReturn(Optional.of(Warehouse.builder().id(1L).code("M01").build()));
        when(warehouseRepository.findById(2L))
                .thenReturn(Optional.of(Warehouse.builder().id(2L).parentId(1L).build()));
        when(repository.countByMinutesNoAndMinistryCode("minutes-1", "M01", 42L)).thenReturn(0L);
        when(repository.save(record)).thenReturn(record);
        when(documentService.getDocumentsByObject("MINISTRY_QUALITY_CHECK", 42L, "ATTACHMENT"))
                .thenReturn(java.util.List.of(DocumentRes.builder()
                        .documentId(100L)
                        .description("Nội dung cũ")
                        .build()));
        when(goodsRepository.findById(10L)).thenReturn(Optional.of(goods));
        when(goodsRepository.findUomNameByCode("KG")).thenReturn("Kilogram");
        when(mapper.toDto(record)).thenReturn(MinistryQualityCheckDto.builder().checkId(42L).build());

        MinistryQualityCheckDto dto = validDto();
        dto.setCheckId(42L);
        dto.setCheckDate(today.minusDays(7));
        dto.setAttachments(java.util.List.of(MinistryQualityCheckAttachmentDto.builder()
                .documentId(100L)
                .content("Nội dung mới")
                .build()));

        service.update(dto, java.util.List.of());

        assertThat(record.getUpdatedAt()).isNotNull();
        verify(repository).save(record);
        verify(documentService).updateDocumentDescription(100L, "Nội dung mới");
    }

    @Test
    void getByIdEnrichesUnitDisplayName() {
        MinistryQualityCheck record = MinistryQualityCheck.builder()
                .checkId(42L)
                .goodsId(10L)
                .warehouseId(2L)
                .build();
        Goods goods = Goods.builder().goodsId(10L).goodsCategoryId(20L).uom("KG").build();
        Warehouse warehouse = Warehouse.builder().id(2L).name("Kho A").build();
        when(repository.findById(42L)).thenReturn(Optional.of(record));
        when(mapper.toDto(record)).thenReturn(MinistryQualityCheckDto.builder().checkId(42L).build());
        when(goodsRepository.findById(10L)).thenReturn(Optional.of(goods));
        when(goodsRepository.findUomNameByCode("KG")).thenReturn("Kilogram");
        when(warehouseRepository.findById(2L)).thenReturn(Optional.of(warehouse));
        when(categoryMinistryRepository.findFirstByGoodsCategoryIdOrderBySortOrderAscIdAsc(20L))
                .thenReturn(Optional.empty());
        when(documentService.getDocumentsByObject("MINISTRY_QUALITY_CHECK", 42L, "ATTACHMENT"))
                .thenReturn(java.util.List.of(DocumentRes.builder()
                        .documentId(100L)
                        .description("Nội dung tài liệu")
                        .files(java.util.List.of(DocumentFileRes.builder()
                                .fileId(200L)
                                .fileName("inspection.pdf")
                                .uploadStatus("COMPLETED")
                                .build()))
                        .build()));

        MinistryQualityCheckDto result = service.getById(42L);

        assertThat(result.getUom()).isEqualTo("Kilogram");
        assertThat(result.getWarehouseName()).isEqualTo("Kho A");
        assertThat(result.getAttachments()).singleElement()
                .extracting(MinistryQualityCheckAttachmentDto::getContent)
                .isEqualTo("Nội dung tài liệu");
    }

    @Test
    void createUploadsAndLinksNewAttachment() {
        Goods goods = Goods.builder().goodsId(10L).goodsCategoryId(20L).build();
        MinistryQualityCheck record = MinistryQualityCheck.builder().goodsId(10L).build();
        MinistryQualityCheckAttachmentDto newAttachment = MinistryQualityCheckAttachmentDto.builder()
                .content("Biên bản kiểm tra")
                .build();
        MockMultipartFile file = new MockMultipartFile(
                "files", "inspection.pdf", "application/pdf", new byte[] {1, 2, 3});

        when(goodsRepository.findByGoodsIdAndScopeAndStatus(10L, "BO_NGANH", 1))
                .thenReturn(Optional.of(goods));
        when(categoryMinistryRepository.existsByGoodsCategoryIdAndMinistryCode(20L, "M01"))
                .thenReturn(true);
        when(warehouseRepository.findFirstByCodeAndWhLevelIsNullAndParentIdIsNull("M01"))
                .thenReturn(Optional.of(Warehouse.builder().id(1L).code("M01").build()));
        when(warehouseRepository.findById(2L))
                .thenReturn(Optional.of(Warehouse.builder().id(2L).parentId(1L).build()));
        when(repository.countByMinutesNoAndMinistryCode("minutes-1", "M01", null)).thenReturn(0L);
        when(mapper.toEntity(any(MinistryQualityCheckDto.class))).thenReturn(record);
        when(repository.save(any(MinistryQualityCheck.class))).thenAnswer(invocation -> {
            MinistryQualityCheck saved = invocation.getArgument(0);
            saved.setCheckId(42L);
            return saved;
        });
        when(repository.findById(42L)).thenReturn(Optional.of(record));
        when(mapper.toDto(record)).thenReturn(MinistryQualityCheckDto.builder().checkId(42L).build());
        when(documentService.createDocument(any(DocumentReq.class), anyList()))
                .thenReturn(DocumentRes.builder().documentId(100L).build());
        when(documentService.getDocumentsByObject("MINISTRY_QUALITY_CHECK", 42L, "ATTACHMENT"))
                .thenReturn(java.util.List.of(DocumentRes.builder()
                        .documentId(100L)
                        .description("Biên bản kiểm tra")
                        .files(java.util.List.of(DocumentFileRes.builder()
                                .fileId(200L)
                                .fileName("inspection.pdf")
                                .uploadStatus("COMPLETED")
                                .build()))
                        .build()));

        MinistryQualityCheckDto dto = validDto();
        dto.setAttachments(java.util.List.of(newAttachment));

        MinistryQualityCheckDto response = service.create(dto, java.util.List.of(file));

        assertThat(response.getAttachments()).singleElement().satisfies(attachment -> {
            assertThat(attachment.getDocumentId()).isEqualTo(100L);
            assertThat(attachment.getFileId()).isEqualTo(200L);
            assertThat(attachment.getContent()).isEqualTo("Biên bản kiểm tra");
            assertThat(attachment.getDownloadUrl())
                    .isEqualTo("/inventory/api/documents/files/200/download");
        });
        org.mockito.ArgumentCaptor<DocumentReq> documentReq =
                org.mockito.ArgumentCaptor.forClass(DocumentReq.class);
        verify(documentService).createDocument(documentReq.capture(), anyList());
        assertThat(documentReq.getValue().getDescription()).isEqualTo("Biên bản kiểm tra");
        verify(documentService).linkDocumentToObject(100L, "MINISTRY_QUALITY_CHECK", 42L, "ATTACHMENT");
    }

    private MinistryQualityCheckDto validDto() {
        return MinistryQualityCheckDto.builder()
                .ministryCode("M01")
                .goodsId(10L)
                .warehouseId(2L)
                .inspectionKind("1")
                .checkDate(LocalDate.now(ZoneIdConstants.ASIA_HO_CHI_MINH))
                .inspectorName("Inspector")
                .minutesNo("minutes-1")
                .checkResult("PASS")
                .build();
    }
}
