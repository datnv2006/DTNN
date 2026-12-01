package com.fis.integration.service;

import com.fis.common.model.response.PageableResponse;
import com.fis.data.service.BaseService;
import com.fis.integration.entity.ItgEndpoint;
import com.fis.integration.model.EndpointConfig;
import com.fis.integration.model.request.EndpointDto;

/**
 * Quản lý cấu hình endpoint bên thứ 3 (CRUD) + phân giải cấu hình có cache cho engine.
 *
 * @author system
 * @since 2026-07-16
 */
public interface EndpointConfigService extends BaseService<ItgEndpoint, Long> {

    // region CRUD endpoint

    EndpointDto create(EndpointDto dto);

    EndpointDto update(EndpointDto dto);

    void delete(Long id);

    EndpointDto getById(Long id);

    PageableResponse<EndpointDto> list(int page, int size);

    // endregion

    // region Engine support

    /**
     * Phân giải cấu hình endpoint đang hoạt động theo mã (có cache Redis).
     *
     * @param code mã endpoint
     * @return cấu hình runtime
     * @throws com.fis.integration.exception.IntegrationException nếu không tìm thấy / đã tắt
     */
    EndpointConfig resolve(String code);

    /** Xóa cache cấu hình của một endpoint. */
    void evictCache(String code);

    // endregion
}
