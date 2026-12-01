package com.fis.inventory.model.response;

import com.fis.common.model.response.FieldErrorDetail;
import jakarta.validation.ValidationException;

import java.io.Serial;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Lỗi kiểm tra dữ liệu Nhập/Xuất Bộ/Ngành có chỉ rõ trường lỗi. {@code detail} là mọi thông báo nối bằng "; " (FE hiện
 * toast như cũ); {@code errors[]} (Rule backend §6b.3) cho FE đánh dấu đúng ô.
 */
public class MinistryValidationException extends ValidationException {

    @Serial
    private static final long serialVersionUID = 1L;

    private final transient List<FieldErrorDetail> errors;

    public MinistryValidationException(List<FieldErrorDetail> errors) {
        super(errors.stream().map(FieldErrorDetail::getMessage).collect(Collectors.joining("; ")));
        this.errors = List.copyOf(errors);
    }

    public List<FieldErrorDetail> getErrors() {
        return errors;
    }
}
