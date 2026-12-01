package com.fis.bpm.deploy.service.impl;

import com.fis.bpm.deploy.model.ProcessDefinitionView;
import com.fis.bpm.deploy.service.WorkflowDeployService;
import com.fis.core.exception.BadRequestException;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.flowable.common.engine.api.FlowableException;
import org.flowable.engine.RepositoryService;
import org.flowable.engine.repository.Deployment;
import org.flowable.engine.repository.ProcessDefinition;
import org.springframework.lang.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.function.Supplier;

/**
 * {@link WorkflowDeployService} implementation backed directly by Flowable's embedded
 * {@link RepositoryService} — no REST hop. Mirrors
 * {@code com.fis.bpm.read.service.impl.WorkflowReadFacadeServiceImpl}.
 *
 * @author system
 * @since 2026-07-06
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class WorkflowDeployServiceImpl implements WorkflowDeployService {

    private final RepositoryService repositoryService;

    @NonNull
    @Override
    public ProcessDefinitionView deploy(@NonNull String key, @Nullable String name, @NonNull String bpmnXml,
                                        @Nullable String originalKey) {
        if (!StringUtils.hasText(key)) {
            throw new BadRequestException("Process definition key must not be empty");
        }
        if (!StringUtils.hasText(bpmnXml)) {
            throw new BadRequestException("BPMN XML content must not be empty");
        }
        rejectKeyTakenByAnotherProcess(key, originalKey, () -> findLatest(key));

        String deploymentName = StringUtils.hasText(name) ? name : key;
        byte[] xmlBytes = bpmnXml.getBytes(StandardCharsets.UTF_8);

        Deployment deployment;
        try {
            deployment = repositoryService.createDeployment()
                    .name(deploymentName)
                    .addBytes(key + ".bpmn20.xml", xmlBytes)
                    .enableDuplicateFiltering()
                    .deploy();
        } catch (FlowableException ex) {
            log.warn("Deploy failed for key='{}': {}", key, ex.getMessage());
            throw new BadRequestException("BPMN XML không hợp lệ, engine từ chối deploy: " + ex.getMessage(), ex);
        }

        ProcessDefinition definition = repositoryService.createProcessDefinitionQuery()
                .deploymentId(deployment.getId())
                .processDefinitionKey(key)
                .singleResult();

        if (definition == null) {
            // Duplicate-filtering skipped creating a new deployment/definition for identical XML —
            // fall back to the latest existing definition for this key.
            definition = repositoryService.createProcessDefinitionQuery()
                    .processDefinitionKey(key)
                    .latestVersion()
                    .singleResult();
        }

        if (definition == null) {
            throw new BadRequestException("Deploy thành công nhưng không tìm thấy process definition cho key: " + key);
        }

        log.info("Deployed processKey='{}' -> defId='{}' version={}", key, definition.getId(), definition.getVersion());
        return toView(definition);
    }

    @NonNull
    @Override
    public List<ProcessDefinitionView> listLatestDefinitions() {
        List<ProcessDefinition> definitions = repositoryService.createProcessDefinitionQuery()
                .latestVersion()
                .orderByProcessDefinitionKey()
                .asc()
                .list();
        return definitions.stream()
                .map(this::toView)
                .toList();
    }

    @Override
    public int suspendByKey(@NonNull String key) {
        if (!StringUtils.hasText(key)) {
            throw new BadRequestException("Process definition key must not be empty");
        }
        // Dừng từng phiên bản ĐANG chạy được: suspendProcessDefinitionByKey ném lỗi khi gặp bản đã
        // dừng sẵn, nên gọi thẳng theo khoá là xoá lần 2 (hoặc đã dừng tay) sẽ hỏng.
        List<ProcessDefinition> active = repositoryService.createProcessDefinitionQuery()
                .processDefinitionKey(key)
                .active()
                .list();
        for (ProcessDefinition def : active) {
            repositoryService.suspendProcessDefinitionById(def.getId());
        }
        log.info("Suspended processKey='{}': {} definition(s)", key, active.size());
        return active.size();
    }

    /** Bản mới nhất đang giữ {@code key}, {@code null} nếu khoá còn trống. */
    @Nullable
    private ProcessDefinitionView findLatest(String key) {
        ProcessDefinition def = repositoryService.createProcessDefinitionQuery()
                .processDefinitionKey(key)
                .latestVersion()
                .singleResult();
        return def != null ? toView(def) : null;
    }

    /**
     * Từ chối khi {@code key} đã thuộc một quy trình <b>khác</b>.
     *
     * <p>Không thể suy ý định từ mình {@code key}: deploy lại cùng khoá vừa là cách hợp lệ để
     * lên phiên bản, vừa là cách vô tình ghi đè quy trình của người khác. {@code originalKey}
     * là thứ duy nhất phân biệt được.
     *
     * <table>
     *   <tr><th>originalKey</th><th>khoá mới đã tồn tại?</th><th>xử lý</th></tr>
     *   <tr><td>rỗng (tạo mới)</td><td>có</td><td><b>chặn</b></td></tr>
     *   <tr><td>rỗng (tạo mới)</td><td>chưa</td><td>cho qua</td></tr>
     *   <tr><td>= key (sửa)</td><td>—</td><td>cho qua, lên phiên bản</td></tr>
     *   <tr><td>≠ key (đổi khoá)</td><td>có</td><td><b>chặn</b></td></tr>
     *   <tr><td>≠ key (đổi khoá)</td><td>chưa</td><td>cho qua, tạo quy trình mới</td></tr>
     * </table>
     *
     * <p>Kiểm ở đây chứ không chỉ ở FE: {@code POST /bpm/deploy} là endpoint thật, chặn trên
     * giao diện thì gọi thẳng API vẫn lọt.
     *
     * <p><b>Vì sao nhận {@link Supplier} thay vì tự truy vấn:</b> luật trên là logic thuần, còn
     * {@code RepositoryService} là interface lớn của Flowable. Tách phép tra ra ngoài để
     * {@code WorkflowDeployKeyGuardTest} kiểm đủ 5 nhánh bằng lambda — không cần engine, không cần
     * mock framework. (Mockito inline cần JVM tự attach agent, và điều đó không phải lúc nào cũng
     * chạy được — xem ghi chú trong test.) Supplier cũng cho phép test khẳng định nhánh "sửa đúng
     * quy trình của mình" <i>không hề chạm tới CSDL</i>.
     */
    static void rejectKeyTakenByAnotherProcess(String key, @Nullable String originalKey,
                                               Supplier<ProcessDefinitionView> existingLookup) {
        if (StringUtils.hasText(originalKey) && key.equals(originalKey)) {
            return;                                     // sửa đúng quy trình của mình — chính là lên phiên bản
        }
        ProcessDefinitionView existing = existingLookup.get();
        if (existing == null) {
            return;                                     // khoá còn trống
        }
        String owner = StringUtils.hasText(existing.getName()) ? existing.getName() : key;
        throw new BadRequestException(
                "Khoá quy trình '" + key + "' đang thuộc quy trình \"" + owner + "\" (phiên bản "
                        + existing.getVersion() + "). Tiếp tục sẽ ghi đè lên quy trình đó chứ không tạo "
                        + "quy trình mới. Hãy đặt khoá khác — gợi ý thêm tiền tố phạm vi, ví dụ "
                        + "'nhap.', 'xuat.', 'qlcl.'.");
    }

    private ProcessDefinitionView toView(ProcessDefinition def) {
        return ProcessDefinitionView.builder()
                .id(def.getId())
                .key(def.getKey())
                .name(def.getName())
                .version(def.getVersion())
                .build();
    }
}
