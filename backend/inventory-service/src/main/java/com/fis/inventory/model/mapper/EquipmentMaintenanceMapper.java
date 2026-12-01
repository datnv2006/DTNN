package com.fis.inventory.model.mapper;

import com.fis.inventory.dto.EquipmentMaintenanceDto;
import com.fis.inventory.dto.EquipmentMaintenancePartDto;
import com.fis.inventory.entity.EquipmentMaintenance;
import com.fis.inventory.entity.EquipmentMaintenancePart;
import com.fis.common.config.MapstructConfig;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import java.util.List;

/**
 * Map Hồ sơ bảo hành / phiếu bảo dưỡng (entity) &lt;-&gt; DTO.
 *
 * <p>Khóa chính đổi tên: entity dùng {@code equipmentMaintenanceId} (quy ước {@code <TABLE>_ID}),
 * DTO dùng {@code id} cho khớp cách FE xử lý mọi bảng danh sách.</p>
 */
@Mapper(config = MapstructConfig.class)
public interface EquipmentMaintenanceMapper {

    @Mapping(target = "id", source = "equipmentMaintenanceId")
    EquipmentMaintenanceDto toDto(EquipmentMaintenance entity);

    List<EquipmentMaintenanceDto> toDtos(List<EquipmentMaintenance> entities);

    @Mapping(target = "equipmentMaintenanceId", source = "id")
    EquipmentMaintenance toEntity(EquipmentMaintenanceDto dto);

    @Mapping(target = "id", source = "equipmentMaintenancePartId")
    EquipmentMaintenancePartDto toPartDto(EquipmentMaintenancePart entity);

    List<EquipmentMaintenancePartDto> toPartDtos(List<EquipmentMaintenancePart> entities);
}
