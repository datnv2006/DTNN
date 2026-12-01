package com.fis.inventory.service.impl;

import com.fis.core.helper.MessageHelper;
import com.fis.inventory.dto.PreservationStockInfoDto;
import com.fis.inventory.entity.Warehouse;
import com.fis.inventory.model.mapper.PreservationBookMapper;
import com.fis.inventory.repository.DocSignatureRepository;
import com.fis.inventory.repository.GoodsCategoryRepository;
import com.fis.inventory.repository.PreservationBookRepository;
import com.fis.inventory.repository.PreservationLogRepository;
import com.fis.inventory.repository.WarehouseRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.sql.Date;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit test phần TỰ ĐIỀN trang bìa Sổ theo dõi bảo quản khi chọn Lô/Ngăn.
 *
 * <p>Quan trọng: khối kho ({@code STOCK_INVENTORY}…) hiện 0 dòng trên DEV, nên ca "không có tồn
 * kho" là ca CHẠY THẬT hằng ngày, không phải ca biên.</p>
 */
class PreservationStockInfoTest {

    private static final Long BIN_ID = 40L;
    private static final Long BUILDING_ID = 30L;
    private static final Long SITE_ID = 20L;

    private PreservationBookRepository bookRepository;
    private WarehouseRepository warehouseRepository;
    private DocSignatureRepository signatureRepository;
    private PreservationBookServiceImpl service;

    @BeforeEach
    void setUp() {
        bookRepository = mock(PreservationBookRepository.class);
        warehouseRepository = mock(WarehouseRepository.class);
        signatureRepository = mock(DocSignatureRepository.class);
        service = new PreservationBookServiceImpl(
                bookRepository,
                mock(PreservationLogRepository.class),
                warehouseRepository,
                mock(GoodsCategoryRepository.class),
                mock(PreservationBookExcelHelper.class),
                mock(PreservationDiaryExcelHelper.class),
                mock(PreservationBookMapper.class),
                mock(MessageHelper.class),
                mock(com.fis.inventory.repository.GoodsRepository.class),
                mock(DocNoGenerator.class),
                signatureRepository,
                mock(PreservationBookApprovalFlow.class),
                mock(PreservationBookDocumentService.class),
                mock(com.fis.file.document.pdf.PdfConverter.class),
                TestCatalogs.preservationDocConfig());
    }

    private Warehouse node(Long id, Long parentId, String level, String name, String keeper, String condition) {
        Warehouse warehouse = new Warehouse();
        warehouse.setId(id);
        warehouse.setParentId(parentId);
        warehouse.setWhLevel(level);
        warehouse.setName(name);
        warehouse.setKeeper(keeper);
        warehouse.setPreservationCondition(condition);
        when(warehouseRepository.findById(id)).thenReturn(Optional.of(warehouse));
        return warehouse;
    }

    /** Cây: Điểm kho Phúc Lý (có thủ kho) -> Nhà kho A2 (có điều kiện bảo quản) -> Ngăn 113. */
    private void seedWarehouseTree() {
        node(SITE_ID, null, "SITE", "Điểm kho Phúc Lý", "Nguyễn Văn A", null);
        node(BUILDING_ID, SITE_ID, "BUILDING", "Nhà kho A2", null, "Kín bổ sung khí N2");
        node(BIN_ID, BUILDING_ID, "COMPARTMENT", "Ngăn 113", null, null);
    }

    @Test
    @DisplayName("Không có tồn kho: vẫn trả thủ kho + phương thức bảo quản + tên các cấp kho")
    void getStockInfo_withoutStockStillFillsWarehouseFields() {
        seedWarehouseTree();
        when(bookRepository.findStockInfoByWarehouse(BIN_ID)).thenReturn(List.of());

        PreservationStockInfoDto info = service.getStockInfo(BIN_ID);

        assertThat(info.getKeeper()).isEqualTo("Nguyễn Văn A");
        assertThat(info.getPreservationMethod()).isEqualTo("Kín bổ sung khí N2");
        assertThat(info.getBinName()).isEqualTo("Ngăn 113");
        assertThat(info.getBuildingName()).isEqualTo("Nhà kho A2");
        assertThat(info.getSiteName()).isEqualTo("Điểm kho Phúc Lý");
        // 4 ô suy từ khối kho phải là null, KHÔNG bịa số liệu.
        assertThat(info.getGoodsId()).isNull();
        assertThat(info.getQty()).isNull();
        assertThat(info.getImportFromDate()).isNull();
        assertThat(info.getQualitySpec()).isNull();
    }

    @Test
    @DisplayName("Có tồn kho: điền loại hàng, số lượng, đơn vị, thời gian nhập, quy cách phẩm chất")
    void getStockInfo_fillsFromStock() {
        seedWarehouseTree();
        when(bookRepository.findStockInfoByWarehouse(BIN_ID)).thenReturn(List.<Object[]>of(
                new Object[] {501L, 77L, new BigDecimal("125.500"), "Gạo 15% tấm", "5", 9L, "Lương thực"}));
        when(bookRepository.findUomNames()).thenReturn(List.<Object[]>of(new Object[] {"5", "kg"}));
        when(bookRepository.findImportPeriod(501L)).thenReturn(List.<Object[]>of(
                new Object[] {Date.valueOf("2026-03-01"), Date.valueOf("2026-04-15")}));
        when(bookRepository.findQualityGrades(501L)).thenReturn(List.of("Hạng A", "Hạng B"));

        PreservationStockInfoDto info = service.getStockInfo(BIN_ID);

        assertThat(info.getStockInventoryId()).isEqualTo(501L);
        assertThat(info.getGoodsId()).isEqualTo(77L);
        assertThat(info.getGoodsName()).isEqualTo("Gạo 15% tấm");
        assertThat(info.getGoodsCategoryName()).isEqualTo("Lương thực");
        assertThat(info.getQty()).isEqualByComparingTo("125.500");
        assertThat(info.getUom()).isEqualTo("5");
        assertThat(info.getUomName()).isEqualTo("kg");
        assertThat(info.getImportFromDate()).isEqualTo(LocalDate.of(2026, 3, 1));
        assertThat(info.getImportToDate()).isEqualTo(LocalDate.of(2026, 4, 15));
        assertThat(info.getQualitySpec()).isEqualTo("Hạng A; Hạng B");
    }

    @Test
    @DisplayName("Tester 16/10: đơn vị tính của tồn kho lưu MÃ UNIT ở uom, tên (Tấn) ở uomName; mã không có trong danh mục thì tên giữ nguyên mã")
    void getStockInfo_translatesUomCodeToName() {
        seedWarehouseTree();
        when(bookRepository.findUomNames()).thenReturn(List.<Object[]>of(new Object[] {"11", "Tấn"}));
        when(bookRepository.findStockInfoByWarehouse(BIN_ID)).thenReturn(List.<Object[]>of(
                new Object[] {501L, 77L, new BigDecimal("12"), "Gạo", "11", 9L, "Lương thực"}));
        when(bookRepository.findImportPeriod(501L)).thenReturn(List.of());
        when(bookRepository.findQualityGrades(501L)).thenReturn(List.of());

        assertThat(service.getStockInfo(BIN_ID).getUom()).isEqualTo("11");
        assertThat(service.getStockInfo(BIN_ID).getUomName()).isEqualTo("Tấn");

        when(bookRepository.findStockInfoByWarehouse(BIN_ID)).thenReturn(List.<Object[]>of(
                new Object[] {501L, 77L, new BigDecimal("12"), "Gạo", "99", 9L, "Lương thực"}));

        assertThat(service.getStockInfo(BIN_ID).getUomName()).isEqualTo("99");
    }

    @Test
    @DisplayName("Ngăn chứa nhiều mặt hàng: lấy lô có số lượng lớn nhất (dòng đầu do SQL đã xếp)")
    void getStockInfo_takesLargestLot() {
        seedWarehouseTree();
        when(bookRepository.findStockInfoByWarehouse(BIN_ID)).thenReturn(List.<Object[]>of(
                new Object[] {502L, 88L, new BigDecimal("900"), "Thóc", "kg", 9L, "Lương thực"},
                new Object[] {503L, 99L, new BigDecimal("10"), "Muối", "kg", 8L, "Muối"}));
        when(bookRepository.findImportPeriod(502L)).thenReturn(List.<Object[]>of(new Object[] {null, null}));
        when(bookRepository.findQualityGrades(502L)).thenReturn(List.of());

        PreservationStockInfoDto info = service.getStockInfo(BIN_ID);

        assertThat(info.getGoodsName()).isEqualTo("Thóc");
        assertThat(info.getQty()).isEqualByComparingTo("900");
        assertThat(info.getQualitySpec()).isNull();
    }

    @Test
    @DisplayName("Đặc tả 01/10: thủ kho lấy theo NHÀ KHO — Ngăn cũng khai thủ kho thì vẫn lấy của Nhà kho")
    void getStockInfo_prefersBuildingKeeper() {
        node(SITE_ID, null, "SITE", "Điểm kho Phúc Lý", "Nguyễn Văn A", null);
        node(BUILDING_ID, SITE_ID, "BUILDING", "Nhà kho A2", "Lê Văn C", "Thoáng tự nhiên");
        node(BIN_ID, BUILDING_ID, "COMPARTMENT", "Ngăn 113", "Trần Thị B", null);
        when(bookRepository.findStockInfoByWarehouse(BIN_ID)).thenReturn(List.of());

        assertThat(service.getStockInfo(BIN_ID).getKeeper()).isEqualTo("Lê Văn C");
    }

    @Test
    @DisplayName("Nhà kho chưa khai thủ kho: lấy nút gần nhất có khai (Ngăn), không leo lên Điểm kho")
    void getStockInfo_prefersNearestKeeper() {
        node(SITE_ID, null, "SITE", "Điểm kho Phúc Lý", "Nguyễn Văn A", null);
        node(BUILDING_ID, SITE_ID, "BUILDING", "Nhà kho A2", null, "Thoáng tự nhiên");
        node(BIN_ID, BUILDING_ID, "COMPARTMENT", "Ngăn 113", "Trần Thị B", null);
        when(bookRepository.findStockInfoByWarehouse(BIN_ID)).thenReturn(List.of());

        assertThat(service.getStockInfo(BIN_ID).getKeeper()).isEqualTo("Trần Thị B");
    }

    @Test
    @DisplayName("Tester 16/10: Nhà kho khai thủ kho bằng TÊN ĐĂNG NHẬP — trả Họ tên đầy đủ + chức vụ của tài khoản đó")
    void getStockInfo_resolvesKeeperUsernameToFullNameAndPosition() {
        node(SITE_ID, null, "SITE", "Điểm kho Phúc Lý", null, null);
        node(BUILDING_ID, SITE_ID, "BUILDING", "Nhà kho A2", "thukho09", null);
        node(BIN_ID, BUILDING_ID, "COMPARTMENT", "Ngăn 113", null, null);
        when(bookRepository.findStockInfoByWarehouse(BIN_ID)).thenReturn(List.of());
        when(signatureRepository.findFullName("thukho09")).thenReturn("Nguyễn Văn A");
        when(signatureRepository.findPositionName("thukho09")).thenReturn("Kỹ thuật viên bảo quản");

        PreservationStockInfoDto info = service.getStockInfo(BIN_ID);

        assertThat(info.getKeeper()).isEqualTo("Nguyễn Văn A");
        assertThat(info.getKeeperPosition()).isEqualTo("Kỹ thuật viên bảo quản");
    }

    @Test
    @DisplayName("Thủ kho khai sẵn Họ tên (không khớp tên đăng nhập nào): giữ nguyên chữ đã khai, chức danh mặc định 'Thủ kho'")
    void getStockInfo_keepsDeclaredNameAndDefaultsPosition() {
        seedWarehouseTree();
        when(bookRepository.findStockInfoByWarehouse(BIN_ID)).thenReturn(List.of());

        PreservationStockInfoDto info = service.getStockInfo(BIN_ID);

        assertThat(info.getKeeper()).isEqualTo("Nguyễn Văn A");
        assertThat(info.getKeeperPosition()).isEqualTo("Thủ kho");
    }

    @Test
    @DisplayName("Tài khoản thủ kho chưa có chức vụ đồng bộ: vẫn đổi sang Họ tên, chức danh rơi về 'Thủ kho'")
    void getStockInfo_defaultsPositionWhenAccountHasNone() {
        node(SITE_ID, null, "SITE", "Điểm kho Phúc Lý", "thukho09", null);
        node(BIN_ID, SITE_ID, "COMPARTMENT", "Ngăn 113", null, null);
        when(bookRepository.findStockInfoByWarehouse(BIN_ID)).thenReturn(List.of());
        when(signatureRepository.findFullName("thukho09")).thenReturn("Nguyễn Văn A");

        PreservationStockInfoDto info = service.getStockInfo(BIN_ID);

        assertThat(info.getKeeper()).isEqualTo("Nguyễn Văn A");
        assertThat(info.getKeeperPosition()).isEqualTo("Thủ kho");
    }

    @Test
    @DisplayName("Chưa khai thủ kho ở nút nào: cả Họ tên lẫn chức danh để trống, không tra tài khoản")
    void getStockInfo_noKeeperLeavesBothEmpty() {
        node(SITE_ID, null, "SITE", "Điểm kho Phúc Lý", null, null);
        node(BIN_ID, SITE_ID, "COMPARTMENT", "Ngăn 113", null, null);
        when(bookRepository.findStockInfoByWarehouse(BIN_ID)).thenReturn(List.of());

        PreservationStockInfoDto info = service.getStockInfo(BIN_ID);

        assertThat(info.getKeeper()).isNull();
        assertThat(info.getKeeperPosition()).isNull();
        verify(signatureRepository, never()).findFullName(org.mockito.ArgumentMatchers.anyString());
    }

    @Test
    @DisplayName("Không truyền nút kho: trả rỗng, KHÔNG gọi DB")
    void getStockInfo_nullWarehouseSkipsDb() {
        PreservationStockInfoDto info = service.getStockInfo(null);

        assertThat(info.getKeeper()).isNull();
        verify(warehouseRepository, never()).findById(anyLong());
        verify(bookRepository, never()).findStockInfoByWarehouse(anyLong());
    }
}
