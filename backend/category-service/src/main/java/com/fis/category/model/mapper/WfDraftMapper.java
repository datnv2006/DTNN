package com.fis.category.model.mapper;

import com.fis.category.dto.WfDraftDto;
import com.fis.category.entity.WfDraft;
import com.fis.category.model.response.WfDraftSummaryRes;
import com.fis.common.config.MapstructConfig;
import org.mapstruct.Mapper;

import java.util.List;

/**
 * @author system
 * @since 2026-08-20
 */
@Mapper(config = MapstructConfig.class)
public interface WfDraftMapper {

    /** Entity -> Dto. {@code bpmnXml} không có nguồn trong entity, service tự set sau khi đọc MinIO. */
    WfDraftDto toWfDraftDto(WfDraft wfDraft);

    WfDraftSummaryRes toWfDraftSummaryRes(WfDraft wfDraft);

    List<WfDraftSummaryRes> toWfDraftSummaryResList(List<WfDraft> wfDrafts);
}
