package com.fis.report.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * Một dòng nhật ký thay đổi định nghĩa báo cáo.
 *
 * <p>Cố ý KHÔNG có {@code templateObjectKey}: đó là đường dẫn nội bộ trên kho lưu trữ, không
 * được lộ ra ngoài (CLAUDE.md §3 — controller/service không trả entity trực tiếp).</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ReportConfigHistoryDto {

    private Long reportConfigHistoryId;
    private Long reportConfigId;
    private Long reportGroupId;
    private Long reportConnectionId;
    private String code;
    private String name;
    private String description;
    private Integer exportOnline;
    private Integer exportOffline;
    private Integer status;
    private LocalDateTime issueDatetime;
    private String userName;
    private String action;
}
