package com.fis.bpm.read.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;

/**
 * Định nghĩa một LUỒNG nghiệp vụ (cây bước), dựng từ BPMN đã deploy.
 *
 * <p>Trả bởi {@code GET /bpm/read/flow-definition/{flowId}}. Thay cho {@code FLOW_REGISTRY}
 * khai cứng ở FE.
 *
 * <p>5 field mô tả luồng đọc từ {@code <flowable:properties>} đặt trên chính thẻ
 * {@code <process>}:
 * <pre>
 * &lt;process id="lt-dau-thau" name="Nhập lương thực - Đấu thầu"&gt;
 *   &lt;extensionElements&gt;
 *     &lt;flowable:properties&gt;
 *       &lt;flowable:property name="direction"  value="IMPORT"/&gt;
 *       &lt;flowable:property name="goodsType"  value="luong-thuc"/&gt;
 *       &lt;flowable:property name="method"     value="dau-thau"/&gt;
 *       &lt;flowable:property name="runnerMode" value="dual"/&gt;
 *     &lt;/flowable:properties&gt;
 *   &lt;/extensionElements&gt;
 * &lt;/process&gt;
 * </pre>
 *
 * @author system
 * @since 2026-08-21
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class WfDefinition {

    /** = {@code process.id} trong BPMN, cũng là process definition key. */
    private String flowId;

    /** = {@code process.name}; rỗng thì trả về {@link #flowId}. */
    private String flowName;

    /** {@code IMPORT} / {@code EXPORT}. */
    private String direction;

    /** {@code luong-thuc} / {@code vat-tu}. */
    private String goodsType;

    /** {@code dau-thau} / {@code truc-tiep} / {@code khac} / … */
    private String method;

    /** {@code dual} (tra cứu + tiến trình) hoặc {@code stepper}. */
    private String runnerMode;

    /**
     * Version của process definition trong engine — TĂNG mỗi lần deploy lại cùng {@code flowId}.
     * FE dùng làm khoá cache: đổi version thì nạp lại cây.
     */
    private int version;

    /** Id definition trong engine ({@code ACT_RE_PROCDEF.ID_}) — để đọc lại đúng bản này về sau. */
    private String processDefinitionId;

    @Builder.Default
    private List<WfNode> rootNodes = new ArrayList<>();
}
