package com.fis.inventory.model.mapper;

import com.fis.inventory.dto.PreservationBookDto;
import com.fis.inventory.dto.PreservationLogDto;
import com.fis.inventory.dto.PreservationLogItemDto;
import com.fis.inventory.entity.PreservationBook;
import com.fis.inventory.entity.PreservationLog;
import com.fis.inventory.entity.PreservationLogItem;
import com.fis.common.config.MapstructConfig;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import java.util.List;

/**
 * Map Sổ theo dõi bảo quản + nhật ký (entity) &lt;-&gt; DTO.
 *
 * <p>Khóa chính đổi tên: entity dùng {@code bookId}/{@code logId} theo quy ước
 * {@code <TABLE>_ID}, DTO dùng {@code id} cho khớp cách FE xử lý mọi bảng danh sách.</p>
 */
@Mapper(config = MapstructConfig.class)
public interface PreservationBookMapper {

    @Mapping(target = "id", source = "bookId")
    PreservationBookDto toDto(PreservationBook entity);

    List<PreservationBookDto> toDtos(List<PreservationBook> entities);

    @Mapping(target = "bookId", source = "id")
    @Mapping(target = "currentFileKey", ignore = true)
    PreservationBook toEntity(PreservationBookDto dto);

    @Mapping(target = "id", source = "logId")
    @Mapping(target = "hasIncident", ignore = true)
    PreservationLogDto toLogDto(PreservationLog entity);

    List<PreservationLogDto> toLogDtos(List<PreservationLog> entities);

    // Cột sự cố: HAS_INCIDENT là số 0/1 (DTO Boolean) — service tự gán; kết quả xử lý chỉ ghi qua API riêng.
    @Mapping(target = "logId", source = "id")
    @Mapping(target = "hasIncident", ignore = true)
    @Mapping(target = "incidentHandling", ignore = true)
    @Mapping(target = "incidentScope", ignore = true)
    @Mapping(target = "incidentSubmitForm", ignore = true)
    @Mapping(target = "incidentTarget", ignore = true)
    @Mapping(target = "incidentAccessoryId", ignore = true)
    @Mapping(target = "incidentAccessoryName", ignore = true)
    @Mapping(target = "incidentQty", ignore = true)
    @Mapping(target = "incidentResolvedAt", ignore = true)
    @Mapping(target = "incidentResolvedBy", ignore = true)
    PreservationLog toLogEntity(PreservationLogDto dto);

    @Mapping(target = "id", source = "logItemId")
    PreservationLogItemDto toLogItemDto(PreservationLogItem entity);

    @Mapping(target = "logItemId", source = "id")
    PreservationLogItem toLogItemEntity(PreservationLogItemDto dto);
}
