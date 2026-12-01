package com.fis.configengine.model.request;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.util.List;

/**
 * Body của {@code PUT /business-minutes/{id}/submit} (Phase 3).
 *
 * <p>{@code extApprovalNo}/{@code extApprovalDate}/{@code documentIds} chỉ bắt buộc khi
 * {@code signSubmitMode=EXTERNAL} — ký ngoài hệ thống, ghi nhận thủ công, duyệt thẳng không qua
 * Flowable. Khi {@code signSubmitMode=INTERNAL} cả 3 field này bị bỏ qua, chứng từ đi qua
 * {@code bpm-client} theo {@code DocHeader.processKey}.</p>
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class DocSubmitRequestDto {

    /** {@code INTERNAL} | {@code EXTERNAL} — xem {@code AppConstants.SignSubmitMode}. */
    private String signSubmitMode;

    /**
     * Hình thức ký số khi {@code signSubmitMode=INTERNAL}: {@code SIM} | {@code USB} | {@code REMOTE}. Bắt buộc khi
     * chứng từ cho &gt;1 hình thức (GET {@code /business-minutes/approval-methods}); 1 hình thức ⇒ bỏ trống tự lấy.
     */
    private String signMethod;

    /** Số văn bản phê duyệt bên ngoài — bắt buộc khi EXTERNAL. */
    private String extApprovalNo;

    /** Ngày phê duyệt bên ngoài — bắt buộc khi EXTERNAL. */
    private LocalDate extApprovalDate;

    /** ID các {@code Document} đã upload sẵn (qua {@code POST /file/upload}) — bắt buộc khi EXTERNAL. */
    private List<Long> documentIds;
}
