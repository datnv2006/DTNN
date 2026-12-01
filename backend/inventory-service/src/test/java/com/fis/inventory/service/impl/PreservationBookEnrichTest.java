package com.fis.inventory.service.impl;

import com.fis.core.helper.MessageHelper;
import com.fis.inventory.dto.PreservationBookDto;
import com.fis.inventory.entity.GoodsCategory;
import com.fis.inventory.entity.PreservationBook;
import com.fis.inventory.model.mapper.PreservationBookMapper;
import com.fis.inventory.repository.GoodsCategoryRepository;
import com.fis.inventory.repository.PreservationBookRepository;
import com.fis.inventory.repository.PreservationLogRepository;
import com.fis.inventory.repository.WarehouseRepository;
import com.fis.inventory.entity.Warehouse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit test phần BƠM TÊN của Sổ theo dõi bảo quản.
 *
 * <p>Sổ chỉ lưu MỘT {@code WAREHOUSE_ID} là nút lá, nên hai cột "Điểm kho dự trữ" và
 * "Số lô/ngăn/kho" của màn danh sách (và của file Excel xuất ra) hoàn toàn phụ thuộc bước suy
 * ngược qua {@code PARENT_ID} này — thiếu nó thì 2 cột luôn trống, đúng lỗi phát hiện khi test
 * màn hình 16/09.</p>
 */
class PreservationBookEnrichTest {

    private PreservationBookRepository bookRepository;
    private WarehouseRepository warehouseRepository;
    private GoodsCategoryRepository goodsCategoryRepository;
    private PreservationBookMapper mapper;
    private PreservationBookServiceImpl service;

    @BeforeEach
    void setUp() {
        bookRepository = mock(PreservationBookRepository.class);
        warehouseRepository = mock(WarehouseRepository.class);
        goodsCategoryRepository = mock(GoodsCategoryRepository.class);
        mapper = mock(PreservationBookMapper.class);
        service = new PreservationBookServiceImpl(
                bookRepository,
                mock(PreservationLogRepository.class),
                warehouseRepository,
                goodsCategoryRepository,
                mock(PreservationBookExcelHelper.class),
                mock(PreservationDiaryExcelHelper.class),
                mapper,
                mock(MessageHelper.class),
                mock(com.fis.inventory.repository.GoodsRepository.class),
                mock(DocNoGenerator.class),
                mock(com.fis.inventory.repository.DocSignatureRepository.class),
                mock(PreservationBookApprovalFlow.class),
                mock(PreservationBookDocumentService.class),
                mock(com.fis.file.document.pdf.PdfConverter.class),
                TestCatalogs.preservationDocConfig());
    }

    private Warehouse node(Long id, Long parentId, String level, String name) {
        Warehouse warehouse = new Warehouse();
        warehouse.setId(id);
        warehouse.setParentId(parentId);
        warehouse.setWhLevel(level);
        warehouse.setName(name);
        return warehouse;
    }

    /** Chi cục KV Hà Nội -> Điểm kho Phúc Lý -> Nhà kho A2 -> Ngăn 113 -> Lô 02-1. */
    private void seedTree() {
        Warehouse branch = node(10L, null, "BRANCH", "Chi cục KV Hà Nội");
        Warehouse site = node(20L, 10L, "SITE", "Điểm kho Phúc Lý");
        Warehouse building = node(30L, 20L, "BUILDING", "Nhà kho A2");
        Warehouse bin = node(40L, 30L, "COMPARTMENT", "Ngăn 113");
        Warehouse lot = node(50L, 40L, "LOT", "Lô 02-1");
        when(warehouseRepository.findByIdIn(List.of(50L))).thenReturn(List.of(lot));
        when(warehouseRepository.findByIdIn(List.of(40L))).thenReturn(List.of(bin));
        when(warehouseRepository.findByIdIn(List.of(30L))).thenReturn(List.of(building));
        when(warehouseRepository.findByIdIn(List.of(20L))).thenReturn(List.of(site));
        when(warehouseRepository.findByIdIn(List.of(10L))).thenReturn(List.of(branch));
    }

    private PreservationBookDto dto(Long warehouseId, Long goodsCategoryId) {
        PreservationBookDto row = new PreservationBookDto();
        row.setId(7L);
        row.setBookNo("01/2026");
        row.setWarehouseId(warehouseId);
        row.setGoodsCategoryId(goodsCategoryId);
        return row;
    }

    private void stubFind(PreservationBookDto row) {
        PreservationBook entity = new PreservationBook();
        entity.setBookId(7L);
        when(bookRepository.findById(7L)).thenReturn(Optional.of(entity));
        when(mapper.toDto(any(PreservationBook.class))).thenReturn(row);
    }

    @Test
    @DisplayName("getById bơm tên các cấp kho suy ngược từ nút lá; Ngăn và Lô gộp một chuỗi")
    void getById_fillsWarehouseNames() {
        seedTree();
        stubFind(dto(50L, null));

        PreservationBookDto result = service.getById(7L);

        assertThat(result.getBinName()).isEqualTo("Ngăn 113 / Lô 02-1");
        assertThat(result.getBuildingName()).isEqualTo("Nhà kho A2");
        assertThat(result.getWarehouseName()).isEqualTo("Nhà kho A2");
        assertThat(result.getSiteName()).isEqualTo("Điểm kho Phúc Lý");
        assertThat(result.getBranchName()).isEqualTo("Chi cục KV Hà Nội");
    }

    @Test
    @DisplayName("Sổ gắn thẳng vào Ngăn (không có Lô con): Số lô/ngăn/kho chỉ còn tên ngăn")
    void getById_binOnly() {
        seedTree();
        stubFind(dto(40L, null));

        assertThat(service.getById(7L).getBinName()).isEqualTo("Ngăn 113");
    }

    @Test
    @DisplayName("Bơm tên loại hàng theo GOODS_CATEGORY_ID")
    void getById_fillsGoodsCategoryName() {
        seedTree();
        GoodsCategory category = new GoodsCategory();
        category.setId(9L);
        category.setCategoryName("Lương thực");
        when(goodsCategoryRepository.findByIdIn(List.of(9L))).thenReturn(List.of(category));
        stubFind(dto(50L, 9L));

        assertThat(service.getById(7L).getGoodsCategoryName()).isEqualTo("Lương thực");
    }

    @Test
    @DisplayName("Sổ chưa gắn nút kho: KHÔNG gọi danh mục kho, các ô tên để null")
    void getById_withoutWarehouseSkipsLookup() {
        stubFind(dto(null, null));

        PreservationBookDto result = service.getById(7L);

        assertThat(result.getBinName()).isNull();
        assertThat(result.getSiteName()).isNull();
        verify(warehouseRepository, never()).findByIdIn(anyList());
    }

    @Test
    @DisplayName("Cây kho trỏ vòng cũng không làm treo: dừng theo giới hạn độ sâu")
    void getById_cycleSafe() {
        Warehouse a = node(60L, 61L, "COMPARTMENT", "Ngăn A");
        Warehouse b = node(61L, 60L, "BUILDING", "Kho B");
        when(warehouseRepository.findByIdIn(List.of(60L))).thenReturn(List.of(a));
        when(warehouseRepository.findByIdIn(List.of(61L))).thenReturn(List.of(b));
        stubFind(dto(60L, null));

        PreservationBookDto result = service.getById(7L);

        assertThat(result.getBinName()).isEqualTo("Ngăn A");
        assertThat(result.getBuildingName()).isEqualTo("Kho B");
    }

    @Test
    @DisplayName("Năm SX / Xuất xứ / Mùa vụ lấy từ dòng hàng hợp đồng khớp Tên hàng; dòng chưa gắn hàng là dự phòng")
    void getById_fillsContractGoods() {
        PreservationBookDto row = dto(null, null);
        row.setContractNo("HD-01/2026");
        row.setGoodsId(22L);
        stubFind(row);
        when(bookRepository.findContractGoods(List.of("HD-01/2026"))).thenReturn(List.of(
                new Object[]{"HD-01/2026", null, new BigDecimal("2024"), "Lào", "Đông Xuân"},
                new Object[]{"HD-01/2026", new BigDecimal("22"), new BigDecimal("2025"), "Việt Nam", "Hè Thu"}));

        PreservationBookDto result = service.getById(7L);

        assertThat(result.getManufactureYear()).isEqualTo(2025);
        assertThat(result.getOrigin()).isEqualTo("Việt Nam");
        assertThat(result.getCropSeason()).isEqualTo("Hè Thu");

        PreservationBookDto other = dto(null, null);
        other.setContractNo("HD-01/2026");
        other.setGoodsId(99L);
        stubFind(other);
        assertThat(service.getById(7L).getOrigin()).isEqualTo("Lào");
    }

    @Test
    @DisplayName("Bơm totalDocCount = logCount + docHeaderCount theo đặc tả tra-cuu-nhat-ky-bao-quan.md:142")
    void getById_calculatesTotalDocCount() {
        stubFind(dto(null, null));
        when(bookRepository.countDocHeadersByBookIds(List.of(7L)))
                .thenReturn(List.<Object[]>of(new Object[]{7L, 3L}));

        PreservationBookDto result = service.getById(7L);

        assertThat(result.getTotalDocCount()).isEqualTo(3L);
    }

    @Test
    @DisplayName("Thủ kho lưu bằng tên đăng nhập (sổ cũ) → màn Xem / bản in hiện Họ tên; ô đã là họ tên thì giữ nguyên")
    void getById_showsKeeperFullNameInsteadOfUsername() {
        PreservationBookDto row = dto(null, null);
        row.setKeeper("thukho09");
        stubFind(row);
        when(bookRepository.findFullNamesByUsernames(List.of("THUKHO09")))
                .thenReturn(List.<Object[]>of(new Object[] {"THUKHO09", "Nguyễn Văn Chín"}));

        assertThat(service.getById(7L).getKeeper()).isEqualTo("Nguyễn Văn Chín");

        row.setKeeper("Trần Thị B");
        when(bookRepository.findFullNamesByUsernames(List.of("TRẦN THỊ B"))).thenReturn(List.of());

        assertThat(service.getById(7L).getKeeper()).isEqualTo("Trần Thị B");
    }
}
