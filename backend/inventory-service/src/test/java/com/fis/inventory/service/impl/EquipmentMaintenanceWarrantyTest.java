package com.fis.inventory.service.impl;

import com.fis.core.helper.MessageHelper;
import com.fis.inventory.dto.EquipmentMaintenanceDto;
import com.fis.inventory.dto.EquipmentMaintenancePartDto;
import com.fis.inventory.dto.WarrantyContractOptionDto;
import com.fis.inventory.dto.WarrantyStockInfoDto;
import org.mockito.ArgumentCaptor;
import com.fis.inventory.entity.EquipmentMaintenance;
import com.fis.inventory.entity.EquipmentMaintenancePart;
import com.fis.inventory.entity.Warehouse;
import com.fis.inventory.model.mapper.EquipmentMaintenanceMapper;
import com.fis.inventory.repository.EquipmentMaintenancePartRepository;
import com.fis.inventory.repository.EquipmentMaintenanceRepository;
import com.fis.inventory.repository.GoodsCategoryRepository;
import com.fis.inventory.repository.GoodsRepository;
import com.fis.inventory.model.response.DocumentRes;
import com.fis.inventory.repository.WarehouseRepository;
import com.fis.inventory.service.DocumentService;
import jakarta.validation.ValidationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Tab Bảo hành theo đặc tả {@code bao-hanh-vt-tb.md} (BA gửi 2026-09-30): trường bắt buộc khi Lưu
 * và ô "Số hợp đồng" đọc từ bảng đồng bộ SYNC_CONTRACT.
 */
class EquipmentMaintenanceWarrantyTest {

    private EquipmentMaintenanceRepository repository;
    private EquipmentMaintenanceMapper mapper;
    private WarehouseRepository warehouseRepository;
    private DocumentService documentService;
    private EquipmentMaintenancePartRepository partRepository;
    private GoodsRepository goodsRepository;
    private EquipmentMaintenanceServiceImpl service;

    @BeforeEach
    void setUp() {
        repository = mock(EquipmentMaintenanceRepository.class);
        mapper = mock(EquipmentMaintenanceMapper.class);
        warehouseRepository = mock(WarehouseRepository.class);
        documentService = mock(DocumentService.class);
        partRepository = mock(EquipmentMaintenancePartRepository.class);
        goodsRepository = mock(GoodsRepository.class);
        MessageHelper messageHelper = mock(MessageHelper.class);
        // Trả thẳng key (và tham số) để test đọc được trường nào bị báo thiếu.
        when(messageHelper.getMessage(anyString())).thenAnswer(call -> call.getArgument(0));
        when(messageHelper.getMessage(anyString(), any(Object[].class))).thenAnswer(call ->
                call.getArgument(0) + ":" + call.getArgument(1));
        service = new EquipmentMaintenanceServiceImpl(
                repository,
                mapper,
                messageHelper,
                goodsRepository,
                mock(GoodsCategoryRepository.class),
                warehouseRepository,
                mock(EquipmentMaintenanceExcelHelper.class),
                documentService,
                partRepository);

        when(mapper.toEntity(any(EquipmentMaintenanceDto.class))).thenAnswer(call -> {
            EquipmentMaintenanceDto dto = call.getArgument(0);
            EquipmentMaintenance entity = new EquipmentMaintenance();
            entity.setServiceType(dto.getServiceType());
            entity.setGoodsId(dto.getGoodsId());
            entity.setWarehouseId(dto.getWarehouseId());
            entity.setSerialType(dto.getSerialType());
            entity.setLotQty(dto.getLotQty());
            return entity;
        });
        // toEnrichedDto đi qua toDtos(list).get(0) — mock phải trả đúng số phần tử.
        when(mapper.toDtos(org.mockito.ArgumentMatchers.anyList())).thenAnswer(call -> {
            List<?> entities = call.getArgument(0);
            return entities.stream().map(entity -> new EquipmentMaintenanceDto()).toList();
        });
        when(repository.save(any(EquipmentMaintenance.class))).thenAnswer(call -> call.getArgument(0));
    }

    private Warehouse node(Long id, String level) {
        Warehouse node = new Warehouse();
        node.setId(id);
        node.setWhLevel(level);
        return node;
    }

    private EquipmentMaintenanceDto validWarranty(Long warehouseId) {
        EquipmentMaintenanceDto dto = new EquipmentMaintenanceDto();
        dto.setServiceType("WARRANTY");
        dto.setContractNo("HD-01/2026");
        dto.setSerialType("2");
        dto.setSerialNo("SN-TONG-01");
        dto.setGoodsId(10L);
        dto.setWarehouseId(warehouseId);
        dto.setWarrantyType("THEO_HD");
        dto.setProviderOrg("Công ty A");
        dto.setProviderAddress("Hà Nội");
        dto.setDefectDesc("Hỏng van");
        dto.setResultDesc("Đã thay van");
        return dto;
    }

    @Test
    @DisplayName("Bảo hành trống: báo MỘT lần, liệt kê đủ 10 trường bắt buộc (gồm Kiểu quản lý serial + Số serial), không lưu")
    void createWarranty_missingAll_listsEveryRequiredField() {
        EquipmentMaintenanceDto dto = new EquipmentMaintenanceDto();
        dto.setServiceType("WARRANTY");

        assertThatThrownBy(() -> service.create(dto))
                .isInstanceOf(ValidationException.class)
                .hasMessageStartingWith("equipmentMaintenance.validation.required")
                .hasMessageContaining("equipmentMaintenance.field.contractNo")
                .hasMessageContaining("equipmentMaintenance.field.serialType")
                .hasMessageContaining("equipmentMaintenance.field.serialNo")
                .hasMessageContaining("equipmentMaintenance.field.goods")
                .hasMessageContaining("equipmentMaintenance.field.warehouseBin")
                .hasMessageContaining("equipmentMaintenance.field.warrantyType")
                .hasMessageContaining("equipmentMaintenance.field.providerOrg")
                .hasMessageContaining("equipmentMaintenance.field.providerAddress")
                .hasMessageContaining("equipmentMaintenance.field.defectDesc")
                .hasMessageContaining("equipmentMaintenance.field.resultDesc");
        verify(repository, never()).save(any());
    }

    @Test
    @DisplayName("Mới chọn tới Kho (chưa chọn Ngăn/Lô) → báo thiếu vị trí kho")
    void createWarranty_warehouseAtBuilding_isRejected() {
        when(warehouseRepository.findById(5L)).thenReturn(Optional.of(node(5L, "BUILDING")));
        EquipmentMaintenanceDto dto = validWarranty(5L);

        assertThatThrownBy(() -> service.create(dto))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("equipmentMaintenance.field.warehouseBin")
                .satisfies(error -> assertThat(error.getMessage()).doesNotContain("field.contractNo"));
    }

    @Test
    @DisplayName("Đủ trường, vị trí ở Ngăn (kho chưa chia lô) → lưu được, tự sinh số BH-")
    void createWarranty_complete_isSaved() {
        when(warehouseRepository.findById(7L)).thenReturn(Optional.of(node(7L, "COMPARTMENT")));

        service.create(validWarranty(7L));

        verify(repository).save(any(EquipmentMaintenance.class));
    }

    // ───── Kiểu quản lý serial + Số lượng theo lô + Bộ phận thiết bị (bao-hanh-vt-tb.md 28/10) ─────

    private EquipmentMaintenanceDto withParts(String serialType, EquipmentMaintenancePartDto... parts) {
        when(warehouseRepository.findById(7L)).thenReturn(Optional.of(node(7L, "LOT")));
        EquipmentMaintenanceDto dto = validWarranty(7L);
        dto.setSerialType(serialType);
        dto.setParts(List.of(parts));
        return dto;
    }

    private static EquipmentMaintenancePartDto part(String name, String serial) {
        return EquipmentMaintenancePartDto.builder().partName(name).partSerialNo(serial).build();
    }

    @Test
    @DisplayName("Thiếu Số serial: nhãn báo theo kiểu — kiểu 1 là 'Số serial lô', kiểu 2/3 là 'Số serial tổng'")
    void createWarranty_missingSerialNo_labelFollowsType() {
        when(warehouseRepository.findById(7L)).thenReturn(Optional.of(node(7L, "LOT")));
        EquipmentMaintenanceDto lot = validWarranty(7L);
        lot.setSerialType("1");
        lot.setSerialNo(" ");
        EquipmentMaintenanceDto device = validWarranty(7L);
        device.setSerialType("3");
        device.setSerialNo(null);

        assertThatThrownBy(() -> service.create(lot)).hasMessageContaining("equipmentMaintenance.field.serialNoLot");
        assertThatThrownBy(() -> service.create(device)).hasMessageContaining("equipmentMaintenance.field.serialNoTotal");
        verify(repository, never()).save(any());
    }

    @Test
    @DisplayName("Kiểu quản lý serial lạ (không phải 1/2/3) → báo lỗi, không lưu")
    void createWarranty_unknownSerialType_isRejected() {
        EquipmentMaintenanceDto dto = withParts("9");

        assertThatThrownBy(() -> service.create(dto))
                .isInstanceOf(ValidationException.class)
                .hasMessage("equipmentMaintenance.validation.serialType.invalid:9");
        verify(repository, never()).save(any());
    }

    @Test
    @DisplayName("Kiểu 1: Số lượng theo lô có nhập phải là số nguyên > 0 (0 và âm bị chặn, trống thì được)")
    void createWarranty_lotQty_mustBePositive() {
        EquipmentMaintenanceDto zero = withParts("1");
        zero.setLotQty(0L);
        EquipmentMaintenanceDto negative = withParts("1");
        negative.setLotQty(-3L);

        assertThatThrownBy(() -> service.create(zero)).hasMessage("equipmentMaintenance.validation.lotQty.invalid");
        assertThatThrownBy(() -> service.create(negative)).hasMessage("equipmentMaintenance.validation.lotQty.invalid");

        EquipmentMaintenanceDto empty = withParts("1");
        empty.setLotQty(null);
        service.create(empty);
        verify(repository).save(any(EquipmentMaintenance.class));
    }

    @Test
    @DisplayName("Số lượng theo lô chỉ lưu với kiểu 1 — kiểu 2 gửi kèm 5 thì lưu null")
    void createWarranty_lotQty_keptOnlyForLotType() {
        EquipmentMaintenanceDto lot = withParts("1");
        lot.setLotQty(120L);
        service.create(lot);
        EquipmentMaintenanceDto device = withParts("2");
        device.setLotQty(5L);
        service.create(device);

        ArgumentCaptor<EquipmentMaintenance> captor = ArgumentCaptor.forClass(EquipmentMaintenance.class);
        verify(repository, org.mockito.Mockito.times(2)).save(captor.capture());
        assertThat(captor.getAllValues()).extracting(EquipmentMaintenance::getLotQty).containsExactly(120L, null);
    }

    @Test
    @DisplayName("Kiểu 3: dòng có nhập mà thiếu Số serial bộ phận → báo STT dòng (vị trí người dùng thấy), không lưu")
    void createWarranty_partWithoutSerial_reportsRowNumber() {
        EquipmentMaintenanceDto dto = withParts("3", part("Động cơ", "ĐC-01"), part("Máy phát", "  "), part("Bình dầu", ""));

        assertThatThrownBy(() -> service.create(dto))
                .isInstanceOf(ValidationException.class)
                .hasMessage("equipmentMaintenance.validation.partSerial.required:2");
        verify(repository, never()).save(any());
        verify(partRepository, never()).saveAll(any());
    }

    @Test
    @DisplayName("Kiểu 3: serial bộ phận trùng nhau (không phân biệt hoa thường) → liệt kê các serial trùng")
    void createWarranty_duplicatePartSerial_isRejected() {
        EquipmentMaintenanceDto dto = withParts("3",
                part("Động cơ", "ab-01"), part("Máy phát", "AB-01"), part("Bình dầu", "CD-02"), part("Bơm", "cd-02"));

        assertThatThrownBy(() -> service.create(dto))
                .isInstanceOf(ValidationException.class)
                .hasMessage("equipmentMaintenance.validation.partSerial.duplicate:ab-01, CD-02");
        verify(repository, never()).save(any());
    }

    @Test
    @DisplayName("Kiểu 3: dòng bỏ trống cả 2 ô bị bỏ qua, STT đánh lại 1..n, serial được cắt khoảng trắng")
    void createWarranty_parts_blankRowsSkippedAndRenumbered() {
        EquipmentMaintenanceDto dto = withParts("3",
                part(" Động cơ ", " ĐC-01 "), part("", " "), part(null, "ML-02"), part(null, null));

        service.create(dto);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Iterable<EquipmentMaintenancePart>> captor = ArgumentCaptor.forClass(Iterable.class);
        verify(partRepository).saveAll(captor.capture());
        List<EquipmentMaintenancePart> saved = new java.util.ArrayList<>();
        captor.getValue().forEach(saved::add);
        assertThat(saved).extracting(EquipmentMaintenancePart::getRowNo).containsExactly(1, 2);
        assertThat(saved).extracting(EquipmentMaintenancePart::getPartName).containsExactly("Động cơ", null);
        assertThat(saved).extracting(EquipmentMaintenancePart::getPartSerialNo).containsExactly("ĐC-01", "ML-02");
    }

    @Test
    @DisplayName("Kiểu 2: gửi kèm bộ phận cũng KHÔNG lưu dòng nào (chỉ kiểu 3 mới có bảng Bộ phận)")
    void createWarranty_deviceType_ignoresParts() {
        EquipmentMaintenanceDto dto = withParts("2", part("Động cơ", "ĐC-01"));

        service.create(dto);

        verify(partRepository, never()).saveAll(any());
    }

    @Test
    @DisplayName("Sửa: đổi kiểu 3 → 2 thì xóa hết dòng Bộ phận đã lưu, không ghi dòng mới")
    void updateWarranty_changeTypeAwayFromParts_deletesParts() {
        when(warehouseRepository.findById(7L)).thenReturn(Optional.of(node(7L, "LOT")));
        EquipmentMaintenance existing = new EquipmentMaintenance();
        existing.setEquipmentMaintenanceId(10L);
        existing.setServiceType("WARRANTY");
        existing.setSerialType("3");
        existing.setApprovalStatus("DuThao");
        when(repository.findById(10L)).thenReturn(Optional.of(existing));
        EquipmentMaintenanceDto dto = validWarranty(7L);
        dto.setId(10L);
        dto.setSerialType("2");
        dto.setParts(List.of(part("Động cơ", "ĐC-01")));

        service.update(dto);

        assertThat(existing.getSerialType()).isEqualTo("2");
        verify(partRepository).deleteByMaintenanceId(10L);
        verify(partRepository, never()).saveAll(any());
    }

    @Test
    @DisplayName("Sửa: kiểu 3 thay TOÀN BỘ dòng — xóa dòng cũ rồi ghi danh sách mới")
    void updateWarranty_typeParts_replacesAllRows() {
        when(warehouseRepository.findById(7L)).thenReturn(Optional.of(node(7L, "LOT")));
        EquipmentMaintenance existing = new EquipmentMaintenance();
        existing.setEquipmentMaintenanceId(10L);
        existing.setServiceType("WARRANTY");
        existing.setSerialType("3");
        existing.setApprovalStatus("DuThao");
        when(repository.findById(10L)).thenReturn(Optional.of(existing));
        EquipmentMaintenanceDto dto = validWarranty(7L);
        dto.setId(10L);
        dto.setSerialType("3");
        dto.setParts(List.of(part("Bơm", "BM-09")));

        service.update(dto);

        org.mockito.InOrder order = org.mockito.Mockito.inOrder(partRepository);
        order.verify(partRepository).deleteByMaintenanceId(10L);
        order.verify(partRepository).saveAll(any());
    }

    private String savedWarrantyTypeOnCreate(EquipmentMaintenanceDto dto) {
        service.create(dto);
        ArgumentCaptor<EquipmentMaintenance> captor = ArgumentCaptor.forClass(EquipmentMaintenance.class);
        verify(repository).save(captor.capture());
        return captor.getValue().getWarrantyType();
    }

    @Test
    @DisplayName("Tạo Bảo hành: mã cũ (THEO_HD/PERIODIC/INCIDENT/REPAIR) ghi thành mã mới 0..3, mã mới giữ nguyên")
    void createWarranty_writesNewWarrantyTypeCodes() {
        when(warehouseRepository.findById(7L)).thenReturn(Optional.of(node(7L, "COMPARTMENT")));
        String[][] cases = {{"THEO_HD", "0"}, {"PERIODIC", "1"}, {"INCIDENT", "2"}, {"REPAIR", "3"}, {"2", "2"}};
        for (String[] c : cases) {
            org.mockito.Mockito.clearInvocations(repository);
            EquipmentMaintenanceDto dto = validWarranty(7L);
            dto.setWarrantyType(c[0]);
            assertThat(savedWarrantyTypeOnCreate(dto)).as(c[0]).isEqualTo(c[1]);
        }
    }

    @Test
    @DisplayName("Tạo Bảo dưỡng: bảng mã riêng — PERIODIC là 0 (khác Bảo hành là 1); INCIDENT_WARRANTY là 4")
    void createMaintenance_writesNewWarrantyTypeCodes() {
        String[][] cases = {{"PERIODIC", "0"}, {"INCIDENT", "1"}, {"REPAIR", "2"}, {"THEO_HD", "3"},
                {"INCIDENT_WARRANTY", "4"}, {"1", "1"}};
        for (String[] c : cases) {
            org.mockito.Mockito.clearInvocations(repository);
            EquipmentMaintenanceDto dto = new EquipmentMaintenanceDto();
            dto.setServiceType("MAINTENANCE");
            dto.setWarrantyType(c[0]);
            assertThat(savedWarrantyTypeOnCreate(dto)).as(c[0]).isEqualTo(c[1]);
        }
    }

    @Test
    @DisplayName("Sửa: ghi mã mới theo SERVICE_TYPE của hồ sơ; mã không nhận ra giữ nguyên để validate xử lý")
    void update_writesNewWarrantyTypeBySavedServiceType() {
        when(warehouseRepository.findById(7L)).thenReturn(Optional.of(node(7L, "LOT")));
        EquipmentMaintenance warranty = new EquipmentMaintenance();
        warranty.setEquipmentMaintenanceId(10L);
        warranty.setServiceType("WARRANTY");
        warranty.setSerialType("2");
        warranty.setApprovalStatus("DuThao");
        when(repository.findById(10L)).thenReturn(Optional.of(warranty));
        EquipmentMaintenanceDto dto = validWarranty(7L);
        dto.setId(10L);
        dto.setWarrantyType("PERIODIC");
        service.update(dto);
        assertThat(warranty.getWarrantyType()).isEqualTo("1");

        dto.setWarrantyType("ZZZ");
        service.update(dto);
        assertThat(warranty.getWarrantyType()).isEqualTo("ZZZ");

        EquipmentMaintenance maintenance = new EquipmentMaintenance();
        maintenance.setEquipmentMaintenanceId(11L);
        maintenance.setServiceType("MAINTENANCE");
        maintenance.setApprovalStatus("DuThao");
        when(repository.findById(11L)).thenReturn(Optional.of(maintenance));
        EquipmentMaintenanceDto mdto = new EquipmentMaintenanceDto();
        mdto.setId(11L);
        mdto.setWarrantyType("PERIODIC");
        service.update(mdto);
        assertThat(maintenance.getWarrantyType()).isEqualTo("0");
    }

    @Test
    @DisplayName("Phiếu Bảo dưỡng: gửi kèm kiểu serial/Số lượng theo lô thì bỏ hết, không ghi bộ phận")
    void createMaintenance_dropsSerialTypeColumns() {
        EquipmentMaintenanceDto dto = new EquipmentMaintenanceDto();
        dto.setServiceType("MAINTENANCE");
        dto.setSerialType("1");
        dto.setLotQty(7L);
        dto.setParts(List.of(part("Động cơ", "ĐC-01")));

        service.create(dto);

        ArgumentCaptor<EquipmentMaintenance> captor = ArgumentCaptor.forClass(EquipmentMaintenance.class);
        verify(repository).save(captor.capture());
        assertThat(captor.getValue().getSerialType()).isNull();
        assertThat(captor.getValue().getLotQty()).isNull();
        verify(partRepository, never()).saveAll(any());
    }

    @Test
    @DisplayName("Đọc chi tiết hồ sơ kiểu 3: trả dòng Bộ phận theo STT; hồ sơ kiểu khác trả danh sách rỗng, không truy vấn")
    void getById_partsLoadedOnlyForPartsType() {
        EquipmentMaintenance entity = new EquipmentMaintenance();
        entity.setEquipmentMaintenanceId(10L);
        when(repository.findById(10L)).thenReturn(Optional.of(entity));
        EquipmentMaintenanceDto row = new EquipmentMaintenanceDto();
        row.setId(10L);
        row.setSerialType("3");
        when(mapper.toDtos(org.mockito.ArgumentMatchers.anyList())).thenReturn(List.of(row));
        EquipmentMaintenancePart stored = EquipmentMaintenancePart.builder()
                .equipmentMaintenanceId(10L).rowNo(1).partName("Bơm").partSerialNo("BM-09").build();
        when(partRepository.findByEquipmentMaintenanceIdInOrderByEquipmentMaintenanceIdAscRowNoAscEquipmentMaintenancePartIdAsc(
                org.mockito.ArgumentMatchers.anyCollection())).thenReturn(List.of(stored));
        when(mapper.toPartDto(stored)).thenReturn(part("Bơm", "BM-09"));

        EquipmentMaintenanceDto result = service.getById(10L);

        assertThat(result.getParts()).extracting(EquipmentMaintenancePartDto::getPartSerialNo).containsExactly("BM-09");

        // Kiểu 2: không có bảng Bộ phận → danh sách rỗng và không chạm repository bộ phận.
        org.mockito.Mockito.clearInvocations(partRepository);
        EquipmentMaintenanceDto device = new EquipmentMaintenanceDto();
        device.setId(10L);
        device.setSerialType("2");
        when(mapper.toDtos(org.mockito.ArgumentMatchers.anyList())).thenReturn(List.of(device));
        assertThat(service.getById(10L).getParts()).isEmpty();
        verify(partRepository, never())
                .findByEquipmentMaintenanceIdInOrderByEquipmentMaintenanceIdAscRowNoAscEquipmentMaintenancePartIdAsc(any());
    }

    @Test
    @DisplayName("Đọc chi tiết: trả Tên hàng + Mã hàng (GOODS_CODE) — panel hiện Mã hàng làm 'Mã thiết bị'")
    void getById_includesGoodsNameAndCode() {
        EquipmentMaintenance entity = new EquipmentMaintenance();
        entity.setEquipmentMaintenanceId(10L);
        entity.setGoodsId(26L);
        when(repository.findById(10L)).thenReturn(Optional.of(entity));
        EquipmentMaintenanceDto row = new EquipmentMaintenanceDto();
        row.setId(10L);
        row.setGoodsId(26L);
        when(mapper.toDtos(org.mockito.ArgumentMatchers.anyList())).thenReturn(List.of(row));
        com.fis.inventory.entity.Goods goods = new com.fis.inventory.entity.Goods();
        goods.setGoodsId(26L);
        goods.setGoodsName("Phao áo cứu sinh");
        goods.setGoodsCode("VT-PHAO-01");
        when(goodsRepository.findByGoodsIdIn(org.mockito.ArgumentMatchers.anyList())).thenReturn(List.of(goods));

        EquipmentMaintenanceDto result = service.getById(10L);

        assertThat(result.getGoodsName()).isEqualTo("Phao áo cứu sinh");
        assertThat(result.getGoodsCode()).isEqualTo("VT-PHAO-01");
    }

    @Test
    @DisplayName("Repository Bộ phận: mọi method findBy… parse được theo Spring Data (đúng tên thuộc tính entity) — test Mockito không bắt được lỗi này")
    void partRepository_derivedQueryNames_areValid() {
        long checked = java.util.Arrays.stream(EquipmentMaintenancePartRepository.class.getDeclaredMethods())
                .map(java.lang.reflect.Method::getName)
                .filter(name -> name.startsWith("findBy"))
                .peek(name -> new org.springframework.data.repository.query.parser.PartTree(name, EquipmentMaintenancePart.class))
                .count();

        assertThat(checked).isPositive();
    }

    // ───── Gửi duyệt (bao-hanh-vt-tb.md 28/10): bên ngoài → chuyển thẳng Đã duyệt ─────

    private EquipmentMaintenance draftWarranty() {
        EquipmentMaintenance draft = new EquipmentMaintenance();
        draft.setEquipmentMaintenanceId(5L);
        draft.setServiceType("WARRANTY");
        draft.setApprovalStatus("DuThao");
        when(repository.findById(5L)).thenReturn(Optional.of(draft));
        return draft;
    }

    @Test
    @DisplayName("Gửi duyệt bên ngoài (đủ Số văn bản + Ngày phê duyệt) → Đã duyệt ngay, có ngày duyệt")
    void submitExternal_goesStraightToApproved() {
        EquipmentMaintenance draft = draftWarranty();
        EquipmentMaintenanceDto request = new EquipmentMaintenanceDto();
        request.setSignSubmitMode("EXTERNAL");
        request.setExtApprovalNo("VB-01/2026");
        request.setExtApprovalDate(LocalDate.of(2026, 10, 20));

        service.submit(5L, request);

        assertThat(draft.getApprovalStatus()).isEqualTo("DaDuyet");
        assertThat(draft.getApprovedDate()).isNotNull();
        assertThat(draft.getExtApprovalNo()).isEqualTo("VB-01/2026");
    }

    @Test
    @DisplayName("Gửi duyệt bên ngoài thiếu Số văn bản hoặc Ngày phê duyệt → báo lỗi, giữ Dự thảo")
    void submitExternal_missingDocumentInfo_isRejected() {
        EquipmentMaintenance draft = draftWarranty();
        EquipmentMaintenanceDto noNumber = new EquipmentMaintenanceDto();
        noNumber.setSignSubmitMode("EXTERNAL");
        noNumber.setExtApprovalDate(LocalDate.of(2026, 10, 20));
        EquipmentMaintenanceDto noDate = new EquipmentMaintenanceDto();
        noDate.setSignSubmitMode("EXTERNAL");
        noDate.setExtApprovalNo("VB-01/2026");

        assertThatThrownBy(() -> service.submit(5L, noNumber))
                .hasMessage("equipmentMaintenance.validation.extApprovalNo.required");
        assertThatThrownBy(() -> service.submit(5L, noDate))
                .hasMessage("equipmentMaintenance.validation.extApprovalDate.required");
        assertThat(draft.getApprovalStatus()).isEqualTo("DuThao");
    }

    @Test
    @DisplayName("Gửi duyệt trong hệ thống (hoặc không gửi kèm gì) → Chờ duyệt, KHÔNG sang Đã duyệt")
    void submitInternal_goesToPending() {
        EquipmentMaintenance draft = draftWarranty();
        EquipmentMaintenanceDto request = new EquipmentMaintenanceDto();
        request.setSignSubmitMode("INTERNAL");

        service.submit(5L, request);

        assertThat(draft.getApprovalStatus()).isEqualTo("ChoDuyet");
        assertThat(draft.getApprovedDate()).isNull();
    }

    @Test
    @DisplayName("Xóa hồ sơ Dự thảo → xóa luôn dòng Bộ phận (không dựa vào ON DELETE CASCADE)")
    void deleteDraft_removesParts() {
        EquipmentMaintenance draft = new EquipmentMaintenance();
        draft.setApprovalStatus("DuThao");
        when(repository.findById(11L)).thenReturn(Optional.of(draft));

        service.delete(11L);

        verify(partRepository).deleteByMaintenanceId(11L);
        verify(repository).delete(draft);
    }

    @Test
    @DisplayName("Bảo dưỡng KHÔNG bị bắt các trường của Bảo hành")
    void createMaintenance_notBoundByWarrantyRules() {
        EquipmentMaintenanceDto dto = new EquipmentMaintenanceDto();
        dto.setServiceType("MAINTENANCE");

        service.create(dto);

        verify(repository).save(any(EquipmentMaintenance.class));
    }

    @Test
    @DisplayName("Tra hợp đồng: từ khóa viết hoa bọc %, dòng native query đổi đúng kiểu")
    void warrantyContracts_mapsNativeRow() {
        Object[] row = {
                "HD-01/2026", Timestamp.valueOf("2026-03-15 00:00:00"), "Mua phao áo cứu sinh",
                "Công ty B", "Số 1 Láng Hạ", new BigDecimal("3"), new BigDecimal("12"),
                "Phao áo cứu sinh", new BigDecimal("2025"), "Việt Nam", "Vụ Đông Xuân"};
        when(repository.findWarrantyContracts("%HD-01%")).thenReturn(List.<Object[]>of(row));

        List<WarrantyContractOptionDto> result = service.getWarrantyContracts("  hd-01 ");

        assertThat(result).singleElement().satisfies(option -> {
            assertThat(option.getContractNo()).isEqualTo("HD-01/2026");
            assertThat(option.getContractSignDate()).isEqualTo(LocalDate.of(2026, 3, 15));
            assertThat(option.getSupplierName()).isEqualTo("Công ty B");
            assertThat(option.getSupplierAddress()).isEqualTo("Số 1 Láng Hạ");
            assertThat(option.getGoodsCategoryId()).isEqualTo(3L);
            assertThat(option.getGoodsId()).isEqualTo(12L);
            assertThat(option.getManufactureYear()).isEqualTo(2025);
            assertThat(option.getOrigin()).isEqualTo("Việt Nam");
            assertThat(option.getCropSeason()).isEqualTo("Vụ Đông Xuân");
        });
    }

    @Test
    @DisplayName("Tra hợp đồng: từ khóa trống → không lọc (tham số NULL)")
    void warrantyContracts_blankKeyword_noFilter() {
        when(repository.findWarrantyContracts(isNull())).thenReturn(List.of());

        assertThat(service.getWarrantyContracts("   ")).isEmpty();
        verify(repository).findWarrantyContracts(null);
    }

    @Test
    @DisplayName("Xóa hồ sơ Dự thảo → xóa luôn tài liệu đính kèm đã gắn")
    void deleteDraft_removesLinkedAttachments() {
        EquipmentMaintenance draft = new EquipmentMaintenance();
        draft.setApprovalStatus("DuThao");
        when(repository.findById(10L)).thenReturn(Optional.of(draft));
        DocumentRes first = new DocumentRes();
        first.setDocumentId(196L);
        DocumentRes second = new DocumentRes();
        second.setDocumentId(197L);
        when(documentService.getDocumentsByObject("EQUIPMENT_MAINTENANCE", 10L, null)).thenReturn(List.of(first, second));

        service.delete(10L);

        verify(repository).delete(draft);
        verify(documentService).deleteDocument(196L);
        verify(documentService).deleteDocument(197L);
    }

    // ───── Thời hạn BH + Ngày bắt đầu BH tự điền từ tồn kho (anh Hà 23/10: STOCK_INVENTORY_DETAIL) ─────

    private static List<Object[]> stockRow(LocalDate start, LocalDate end, String serial) {
        List<Object[]> rows = new java.util.ArrayList<>();
        rows.add(new Object[]{Timestamp.valueOf(start.atStartOfDay()), Timestamp.valueOf(end.atStartOfDay()), serial});
        return rows;
    }

    @Test
    @DisplayName("Tra tồn kho: có ngày bảo hành → trả ngày bắt đầu, hết hạn và số tháng; serial trống truyền '-'")
    void stockWarranty_found_returnsDatesAndMonths() {
        when(repository.findStockWarranty(7L, 10L, "-"))
                .thenReturn(stockRow(LocalDate.of(2026, 1, 15), LocalDate.of(2028, 1, 15), "SN-01"));

        WarrantyStockInfoDto info = service.getStockWarranty(7L, 10L, "  ");

        assertThat(info.getWarrantyStartDate()).isEqualTo(LocalDate.of(2026, 1, 15));
        assertThat(info.getWarrantyEndDate()).isEqualTo(LocalDate.of(2028, 1, 15));
        assertThat(info.getWarrantyMonths()).isEqualTo(24);
        assertThat(info.getSerialNo()).isEqualTo("SN-01");
    }

    @Test
    @DisplayName("Tra tồn kho: thiếu hàng hoặc tồn kho chưa có ngày bảo hành → null")
    void stockWarranty_missing_returnsNull() {
        assertThat(service.getStockWarranty(7L, null, null)).isNull();
        assertThat(service.getStockWarranty(7L, 10L, "SN-09")).isNull();
        verify(repository).findStockWarranty(7L, 10L, "SN-09");
    }

    @Test
    @DisplayName("Bug 26/10: chưa chọn vị trí vẫn tra theo Tên hàng (vị trí truyền -1 = không ưu tiên vị trí nào)")
    void stockWarranty_byGoodsOnly_whenNoLocation() {
        when(repository.findStockWarranty(-1L, 10L, "-"))
                .thenReturn(stockRow(LocalDate.of(2026, 1, 1), LocalDate.of(2028, 1, 1), null));

        WarrantyStockInfoDto info = service.getStockWarranty(null, 10L, null);

        assertThat(info.getWarrantyMonths()).isEqualTo(24);
        assertThat(info.getWarrantyStartDate()).isEqualTo(LocalDate.of(2026, 1, 1));
    }

    @Test
    @DisplayName("Lưu hồ sơ Bảo hành: thời hạn lấy lại từ tồn kho, bỏ giá trị client gửi")
    void createWarranty_takesWarrantyFromStock() {
        when(warehouseRepository.findById(7L)).thenReturn(Optional.of(node(7L, "LOT")));
        when(repository.findStockWarranty(eq(7L), eq(10L), anyString()))
                .thenReturn(stockRow(LocalDate.of(2026, 3, 1), LocalDate.of(2027, 3, 1), null));
        EquipmentMaintenanceDto dto = validWarranty(7L);
        dto.setWarrantyMonths(99);
        dto.setWarrantyStartDate(LocalDate.of(2020, 1, 1));

        service.create(dto);

        ArgumentCaptor<EquipmentMaintenance> captor = ArgumentCaptor.forClass(EquipmentMaintenance.class);
        verify(repository).save(captor.capture());
        assertThat(captor.getValue().getWarrantyStartDate()).isEqualTo(LocalDate.of(2026, 3, 1));
        assertThat(captor.getValue().getWarrantyMonths()).isEqualTo(12);
        assertThat(captor.getValue().getWarrantyEndDate()).isEqualTo(LocalDate.of(2027, 3, 1));
    }

    @Test
    @DisplayName("Lưu hồ sơ Bảo dưỡng: không tra tồn kho")
    void createMaintenance_doesNotReadStock() {
        EquipmentMaintenanceDto dto = new EquipmentMaintenanceDto();
        dto.setServiceType("MAINTENANCE");
        dto.setGoodsId(10L);
        dto.setWarehouseId(7L);

        service.create(dto);

        verify(repository, never()).findStockWarranty(any(), any(), any());
    }
}
