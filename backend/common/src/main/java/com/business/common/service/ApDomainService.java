package com.business.common.service;

import com.business.common.dto.ApDomainDto;
import com.business.common.entity.ApDomain;
import com.business.common.model.request.ApDomainFilterRequest;
import com.fis.common.model.request.SearchRequest;
import com.fis.common.model.response.PageableResponse;
import com.fis.data.service.BaseService;

import java.util.List;

/**
 * @author system
 * @since 2025-01-30
 */
public interface ApDomainService extends BaseService<ApDomain, Long> {

    ApDomainDto addNewApDomain(ApDomainDto dto);

    PageableResponse<ApDomainDto> getAllApDomains(int page, int size);

    void deleteApDomain(Long id);

    ApDomainDto updateApDomain(ApDomainDto dto);

    PageableResponse<ApDomainDto> searchApDomains(SearchRequest<ApDomainFilterRequest> request);

    ApDomainDto getApDomainById(Long id);

    List<ApDomainDto> getApDomainsByTypeAndStatus(String type, Integer status);

    List<ApDomainDto> getActiveApDomainsByType(String type);

    byte[] exportApDomainToExcel(List<ApDomainDto> listData);

    void deleteMany(List<Long> ids);
}
