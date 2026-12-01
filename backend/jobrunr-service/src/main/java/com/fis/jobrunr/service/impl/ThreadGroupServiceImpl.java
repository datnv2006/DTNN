package com.fis.jobrunr.service.impl;


import com.fis.data.service.impl.BaseServiceImpl;
import com.fis.jobrunr.entity.ThreadManagement;
import com.fis.jobrunr.model.response.ThreadGroupResponse;
import com.fis.jobrunr.model.mapper.ThreadGroupMapper;
import com.fis.jobrunr.model.request.ThreadGroupRequest;
import com.fis.jobrunr.model.response.ThreadGroupSaveResponse;
import com.fis.jobrunr.repository.ThreadGroupRepository;
import com.fis.jobrunr.repository.ThreadManagementRepository;
import com.fis.jobrunr.service.ThreadGroupService;
import com.fis.jobrunr.util.DateTimeUtils;
import com.fis.security.util.SecurityUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.fis.jobrunr.entity.ThreadGroup;
import java.time.LocalDateTime;
import java.util.*;

/**
 * @author Tùng Huynh - sondt@fpt.com
 * @date 10/31/2023 1:46 PM
 */
@Slf4j
@Service
@Transactional
@RequiredArgsConstructor
public class ThreadGroupServiceImpl extends BaseServiceImpl<com.fis.jobrunr.entity.ThreadGroup, UUID, ThreadGroupRepository> implements ThreadGroupService {

    private final ThreadManagementRepository threadManagementRepository;
    private final ThreadGroupMapper threadGroupMapper;

    @Override
    public ThreadGroupSaveResponse saveFromRequest(ThreadGroupRequest request) {
        // Gọi qua repository được inject, không gọi save() kế thừa qua this (bỏ qua proxy @Transactional).
        ThreadGroup saved = repo.save(threadGroupMapper.toEntity(request));
        return threadGroupMapper.toSaveResponse(saved);
    }
    
    public List<ThreadGroupResponse> getGroupRecursive(UUID parentId) {
        List<ThreadGroupResponse> result = new ArrayList<>();
        List<ThreadGroup> threadGroups = repo.findAllByParentIdAndStatus(parentId, 1);

        threadGroups.forEach(threadGroup -> result.add(new ThreadGroupResponse(
                threadGroup.getId(),
                threadGroup.getCode(),
                threadGroup.getName(),
                threadGroup.getStatus(),
                threadGroup.getParentId(), getGroupRecursive(threadGroup.getId()))));
        return result;
    }

    public List<ThreadGroupResponse> getGroupRecursiveFlat(ThreadGroup parent) {
        List<ThreadGroupResponse> result = new ArrayList<>();
        result.add(new ThreadGroupResponse(
                parent.getId(),
                parent.getCode(),
                parent.getName(),
                parent.getStatus(),
                parent.getParentId(),
                null));
        List<ThreadGroup> threadGroups = repo.findAllByParentIdAndStatus(parent.getId(), 1);
        threadGroups.forEach(threadGroup -> result.addAll(getGroupRecursiveFlat(threadGroup)));
        return result;
    }

    public List<UUID> getFlatGroupIDsRecursive(UUID parentId) {
        List<UUID> result = new ArrayList<>();
        result.add(parentId);
        List<ThreadGroup> threadGroups = repo.findAllByParentIdAndStatus(parentId, 1);

        threadGroups.forEach(threadGroup -> result.addAll(getFlatGroupIDsRecursive(threadGroup.getId())));
        return result;
    }

    @Override
    public void deleteGroupById(UUID id) {
        List<UUID> ids = getFlatGroupIDsRecursive(id);
        LocalDateTime updatedTime = LocalDateTime.now(DateTimeUtils.DEFAULT_ZONE);
        String user = SecurityUtils.getUsername();
        List<ThreadManagement> threadManagements = threadManagementRepository.findAllByGroupIdIn(ids);
        for(ThreadManagement threadManagement:threadManagements)
        {
            if (threadManagement.getGroupId() != null && ids.contains(threadManagement.getGroupId())) {
                threadManagement.setGroupId(null);
                threadManagement.setUpdatedTime(updatedTime);
                threadManagement.setUpdatedUser(user);
            }
        }

        threadManagementRepository.saveAll(threadManagements);
        repo.deleteAllById(ids);
    }

    public List<ThreadGroup> findAllByStatus(int status){
        return repo.findAllByStatus(status);
    }
}
