package com.fis.audit.model.mapper;

import com.fis.audit.entity.AuditConfig;
import com.fis.audit.dto.AuditConfigDto;
import com.fis.common.config.MapstructConfig;
import org.mapstruct.Mapper;

import java.util.List;

/**
 * MapStruct mapper chuyển đổi Entity dùng chung {@link AuditConfig} (module common) &lt;-&gt;
 * {@link AuditConfigDto} cho màn S11. Dùng config chung {@link MapstructConfig}, không map thủ công.
 *
 * @author system
 * @since 2026-07-01
 */
@Mapper(config = MapstructConfig.class)
public interface AuditConfigMapper {

    AuditConfigDto toAuditConfigDto(AuditConfig entity);

    AuditConfig toAuditConfigEntity(AuditConfigDto dto);

    List<AuditConfigDto> toAuditConfigDtos(List<AuditConfig> entities);
}
