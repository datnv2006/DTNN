package com.fis.jobrunr.model.mapper;

import com.fis.common.config.MapstructConfig;
import com.fis.jobrunr.entity.ThreadGroup;
import com.fis.jobrunr.model.request.ThreadGroupRequest;
import com.fis.jobrunr.model.response.ThreadGroupSaveResponse;
import org.mapstruct.Mapper;

@Mapper(config = MapstructConfig.class)
public interface ThreadGroupMapper {
    ThreadGroup toEntity(ThreadGroupRequest request);

    ThreadGroupSaveResponse toSaveResponse(ThreadGroup entity);
}
