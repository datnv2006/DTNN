package com.fis.jobrunr.service;


import com.fis.data.service.BaseService;
import com.fis.jobrunr.model.response.ThreadGroupResponse;
import com.fis.jobrunr.model.request.ThreadGroupRequest;
import com.fis.jobrunr.model.response.ThreadGroupSaveResponse;
import com.fis.jobrunr.entity.ThreadGroup;
import java.util.List;
import java.util.UUID;

/**
 * @author Tùng Huynh - sondt@fpt.com
 * @date 10/31/2023 1:46 PM
 */
public interface ThreadGroupService extends BaseService<ThreadGroup, UUID> {
    ThreadGroupSaveResponse saveFromRequest(ThreadGroupRequest request);
    List<ThreadGroupResponse> getGroupRecursive(UUID parentId);
    List<ThreadGroupResponse> getGroupRecursiveFlat(ThreadGroup parent);
    List<ThreadGroup> findAllByStatus(int status);
    List<UUID> getFlatGroupIDsRecursive(UUID parentId);
    void deleteGroupById(UUID id);
}
