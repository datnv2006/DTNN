package com.fis.notify.model.mapper;

import java.util.List;

import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.springframework.util.StringUtils;

import com.fis.common.config.MapstructConfig;
import com.fis.notify.dto.NtfClientAppDto;
import com.fis.notify.entity.NtfClientApp;

/**
 * Chiều entity → DTO thôi. {@code moduleCodes} do service điền (bảng con); credential KHÔNG bao
 * giờ được map ra — chỉ cờ {@code hasCredential}. Chiều ngược service chép từng field có kiểm.
 */
@Mapper(config = MapstructConfig.class, imports = StringUtils.class)
public interface NtfClientAppMapper {

    @Mapping(target = "hasCredential", expression = "java(StringUtils.hasText(entity.getFcmCredentialEnc()))")
    @Mapping(target = "moduleCodes", ignore = true)
    @Mapping(target = "credentialJson", ignore = true)
    @Mapping(target = "clearCredential", ignore = true)
    NtfClientAppDto toDto(NtfClientApp entity);

    List<NtfClientAppDto> toDtos(List<NtfClientApp> entities);
}
