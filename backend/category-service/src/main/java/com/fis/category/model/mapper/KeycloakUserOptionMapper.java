package com.fis.category.model.mapper;

import com.business.common.entity.SyncOrgUnit;
import com.business.common.entity.SyncPosition;
import com.fis.category.dto.SyncOrgUnitOptionDto;
import com.fis.category.dto.SyncPositionOptionDto;
import com.fis.common.config.MapstructConfig;
import org.mapstruct.Mapper;

import java.util.List;

/** Map bảng {@code SYNC_ORG_UNIT}/{@code SYNC_POSITION} sang ô chọn của màn Quản lý người dùng. */
@Mapper(config = MapstructConfig.class)
public interface KeycloakUserOptionMapper {

    List<SyncOrgUnitOptionDto> toOrgUnitOptions(List<SyncOrgUnit> orgUnits);

    List<SyncPositionOptionDto> toPositionOptions(List<SyncPosition> positions);
}
