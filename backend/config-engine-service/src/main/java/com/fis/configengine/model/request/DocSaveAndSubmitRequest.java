package com.fis.configengine.model.request;

import com.fis.configengine.dto.DocHeaderDto;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Body của {@code POST /business-minutes/save-and-submit} — nút "Lưu và gửi duyệt".
 *
 * <p>{@code minutes.docHeaderId} rỗng = chứng từ mới (tạo rồi gửi), có giá trị = chứng từ đã có
 * (sửa rồi gửi, vd sửa lại bản Từ chối). Lưu và gửi chạy trong cùng một transaction: gửi duyệt
 * không qua được thì phần vừa lưu cũng không được ghi.</p>
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class DocSaveAndSubmitRequest {

    /** Nội dung chứng từ — cùng cấu trúc body của {@code /create} và {@code /update}. */
    private DocHeaderDto minutes;

    /** Hình thức ký — cùng cấu trúc body của {@code PUT /{id}/submit}. */
    private DocSubmitRequestDto submit;
}
