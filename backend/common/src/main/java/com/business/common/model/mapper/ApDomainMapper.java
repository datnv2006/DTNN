package com.business.common.model.mapper;

import com.business.common.dto.ApDomainDto;
import com.business.common.entity.ApDomain;
import com.fis.common.config.MapstructConfig;
import org.mapstruct.Mapper;

import java.util.List;

/**
 * @author system
 * @since 2025-01-30
 */
@Mapper(config = MapstructConfig.class)
public interface ApDomainMapper {

    ApDomainDto toApDomainDto(ApDomain apDomain);

    ApDomain toApDomainEntity(ApDomainDto apDomainDto);

    List<ApDomainDto> toApDomainDtos(List<ApDomain> apDomains);
}
