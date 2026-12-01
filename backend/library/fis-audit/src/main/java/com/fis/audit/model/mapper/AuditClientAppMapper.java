package com.fis.audit.model.mapper;

import com.fis.audit.dto.AuditClientAppDto;
import com.fis.audit.entity.AuditClientApp;
import com.fis.common.config.MapstructConfig;
import org.mapstruct.Mapper;

import java.util.List;

/**
 * MapStruct mapper {@link AuditClientApp} -&gt; {@link AuditClientAppDto}. Chiều ngược lại gán tay ở
 * service vì chỉ một phần trường được phép ghi (mã không sửa, audit do server đặt).
 *
 * @since 16/10/2026
 */
@Mapper(config = MapstructConfig.class)
public interface AuditClientAppMapper {

    AuditClientAppDto toDto(AuditClientApp entity);

    List<AuditClientAppDto> toDtos(List<AuditClientApp> entities);
}
