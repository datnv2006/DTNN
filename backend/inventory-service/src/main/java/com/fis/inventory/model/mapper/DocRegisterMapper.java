package com.fis.inventory.model.mapper;

import com.fis.common.config.MapstructConfig;
import com.fis.inventory.dto.DocRegisterDto;
import com.fis.inventory.entity.DocRegister;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import java.util.List;

/**
 * Map chứng thư (entity) → DTO. Chỉ có CHIỀU RA: chiều vào do service chép TỪNG TRƯỜNG được phép (Chi cục, Ngày ký hợp
 * đồng, Trạng thái, audit không nhận từ FE nên không map đè cả DTO vào entity).
 *
 * <p>Khóa chính đổi tên: entity dùng {@code docRegisterId} theo quy ước {@code <TABLE>_ID}, DTO dùng {@code id} cho khớp
 * cách FE xử lý mọi bảng danh sách. Các trường tên/nhãn/số tệp trong DTO do service bơm.</p>
 */
@Mapper(config = MapstructConfig.class)
public interface DocRegisterMapper {

    @Mapping(target = "id", source = "docRegisterId")
    DocRegisterDto toDto(DocRegister entity);

    List<DocRegisterDto> toDtos(List<DocRegister> entities);
}
