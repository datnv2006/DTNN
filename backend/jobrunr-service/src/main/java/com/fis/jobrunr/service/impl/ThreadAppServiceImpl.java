package com.fis.jobrunr.service.impl;


import com.fis.data.service.impl.BaseServiceImpl;
import com.fis.jobrunr.entity.ThreadApp;
import com.fis.jobrunr.model.mapper.ThreadAppMapper;
import com.fis.jobrunr.model.request.ThreadAppRequest;
import com.fis.jobrunr.model.response.ThreadAppResponse;
import com.fis.jobrunr.repository.ThreadAppRepository;
import com.fis.jobrunr.service.ThreadAppService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

/**
 * @author Tùng Huynh - sondt@fpt.com
 * @date 10/31/2023 1:46 PM
 */
@Slf4j
@Service
@Transactional
@RequiredArgsConstructor
public class ThreadAppServiceImpl extends BaseServiceImpl<ThreadApp, UUID, ThreadAppRepository> implements ThreadAppService {
    private final ThreadAppMapper threadAppMapper;

    @Override
    public ThreadAppResponse saveFromRequest(ThreadAppRequest request) {
        // Gọi qua repository được inject, không gọi save() kế thừa qua this (bỏ qua proxy @Transactional).
        ThreadApp saved = repo.save(threadAppMapper.toEntity(request));
        return threadAppMapper.toResponse(saved);
    }

    public List<ThreadApp> getByStatus(int status){
        return repo.findAllByStatus(status);
    }
}
