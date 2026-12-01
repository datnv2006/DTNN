package com.business.common.model.response;

import com.business.common.dto.SyncUserDto;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

/**
 * Response trả về cho FE khi đọc {@code SYNC_USER}.
 *
 * @author system
 */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class SyncUserResponse implements Serializable {

    private static final long serialVersionUID = 1L;

    /** Toàn bộ cột bảng {@code SYNC_USER}. */
    private SyncUserDto user;

    /** Chức vụ — {@code null} nếu user chưa gán hoặc FK đã xoá. */
    private RelatedRef position;

    /** Đơn vị công tác — {@code null} nếu user chưa gán hoặc FK đã xoá. */
    private RelatedRef orgUnit;

    /** Kho chính phụ trách — {@code null} nếu user chưa gán hoặc FK đã xoá. */
    private RelatedRef warehouse;

    /**
     * Tham chiếu gọn cho FE: id + code + name.
     *
     */
    @Data
    @Builder
    @AllArgsConstructor
    @NoArgsConstructor
    public static class RelatedRef implements Serializable {
        private static final long serialVersionUID = 1L;

        private Long id;
        private String code;
        private String name;
    }
}