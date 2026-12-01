package com.business.common.model.mapper;


import com.fis.common.config.MapstructConfig;
import com.business.common.entity.SystemEventNotify;
import com.business.common.model.response.NotificationResponse;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import java.util.List;

@Mapper(config = MapstructConfig.class)
public interface NotificationMapper {

    @Mapping(target = "sendTime", expression = "java(entity.getSentAt() == null ? null : entity.getSentAt().toString())")
    @Mapping(target = "isRead", expression = "java(String.valueOf(entity.getReadAt() != null))")
    @Mapping(target = "payload", ignore = true)
    NotificationResponse toResponse(SystemEventNotify entity);

    List<NotificationResponse> toResponses(List<SystemEventNotify> entities);
}


