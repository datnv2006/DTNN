package com.fis.category.service;

import com.fis.category.dto.KeycloakUserDto;
import com.fis.category.dto.SyncOrgUnitOptionDto;
import com.fis.category.dto.SyncPositionOptionDto;
import com.fis.category.model.request.KeycloakUserFilterRequest;
import com.fis.category.model.request.KeycloakUserRequest;
import com.fis.common.model.request.SearchRequest;
import com.fis.common.model.response.PageableResponse;

import java.util.List;

public interface KeycloakUserService {

    PageableResponse<KeycloakUserDto> search(SearchRequest<KeycloakUserFilterRequest> request);

    KeycloakUserDto getById(String id);

    KeycloakUserDto create(KeycloakUserRequest request);

    KeycloakUserDto update(KeycloakUserRequest request);

    void delete(String id);

    /** Chức vụ còn hiệu lực cho ô chọn — thứ tự mặc định chung (mới tạo lên đầu). */
    List<SyncPositionOptionDto> getPositions();

    /** Đơn vị còn hiệu lực cho cây chọn đơn vị (FE dựng cây theo {@code parentId}). */
    List<SyncOrgUnitOptionDto> getOrgUnits();
}
