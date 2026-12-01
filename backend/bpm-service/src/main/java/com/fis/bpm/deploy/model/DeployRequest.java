package com.fis.bpm.deploy.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Request payload for {@code POST /bpm/deploy}. XML source is resolved by the caller
 * ({@code business-service}, from MinIO {@code BPMN_OBJECT_KEY}) — this facade never
 * reads WF_DRAFT itself (engine-focused only, no domain knowledge).
 *
 * @author system
 * @since 2026-07-06
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DeployRequest {

    /**
     * Process definition key ({@code bpmn:process id}); also used as the deployment resource name.
     */
    private String key;

    /**
     * Deployment display name (defaults to {@code key} if blank).
     */
    private String name;

    /**
     * Raw BPMN 2.0 XML content.
     */
    private String bpmnXml;

    /**
     * Khoá quy trình <b>trước khi sửa</b> — cho biết người dùng đang tạo mới hay sửa bản đã có.
     * <ul>
     *   <li>{@code null}/rỗng — <b>tạo mới</b>. {@code key} mà đã tồn tại thì bị từ chối.</li>
     *   <li>bằng {@code key} — <b>sửa</b> quy trình đó. Cho qua; engine lên phiên bản mới.</li>
     *   <li>khác {@code key} — <b>đổi khoá</b>. Chỉ cho qua khi {@code key} mới chưa ai dùng.</li>
     * </ul>
     *
     * <p>Không có trường này thì engine không phân biệt được "tôi đang cập nhật quy trình X"
     * với "tôi vô tình dùng lại khoá của X" — hai việc gửi lên y hệt nhau, và việc thứ hai
     * âm thầm đẩy quy trình của người khác lên phiên bản mới với nội dung hoàn toàn khác.
     * Prototype có 34 luồng nhưng chỉ 25 khoá phân biệt, nên đây là chuyện sẽ xảy ra chứ
     * không phải giả định: {@code lt-dau-thau} tồn tại ở cả nhập, xuất lẫn quản lý chất lượng.
     */
    private String originalKey;
}
