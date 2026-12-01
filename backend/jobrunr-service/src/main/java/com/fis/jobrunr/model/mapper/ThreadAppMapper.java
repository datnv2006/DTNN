package com.fis.jobrunr.model.mapper;

import com.fis.common.config.MapstructConfig;
import com.fis.jobrunr.entity.ThreadApp;
import com.fis.jobrunr.model.request.ThreadAppRequest;
import com.fis.jobrunr.model.response.ThreadAppResponse;
import org.mapstruct.Mapper;

@Mapper(config = MapstructConfig.class)
public interface ThreadAppMapper {
    ThreadApp toEntity(ThreadAppRequest request);

    ThreadAppResponse toResponse(ThreadApp entity);
}
