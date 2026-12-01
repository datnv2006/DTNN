package com.fis.jobrunr.service;

import com.fis.data.service.BaseService;
import com.fis.jobrunr.entity.ThreadApp;
import com.fis.jobrunr.model.request.ThreadAppRequest;
import com.fis.jobrunr.model.response.ThreadAppResponse;

import java.util.List;
import java.util.UUID;

/**
 * @author Tùng Huynh - sondt@fpt.com
 * @date 10/31/2023 1:46 PM
 */
public interface ThreadAppService extends BaseService<ThreadApp, UUID> {
    ThreadAppResponse saveFromRequest(ThreadAppRequest request);
    List<ThreadApp> getByStatus(int status);

}
