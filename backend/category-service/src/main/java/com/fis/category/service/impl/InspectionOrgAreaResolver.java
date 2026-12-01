package com.fis.category.service.impl;

import com.business.common.entity.SyncArea;
import com.fis.category.dto.InspectionOrgDto;
import com.fis.category.dto.SyncAreaOptionDto;
import com.fis.core.helper.MessageHelper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * Tỉnh/Thành phố và Phường/Xã của Tổ chức đánh giá sự phù hợp lấy từ danh mục địa bàn {@code SYNC_AREA}
 * (đồng bộ Danh mục dùng chung, mã chính thức — hanx chốt 12/10 và 30/10; thay AP_DOMAIN VN_PROVINCE/VN_WARD).
 *
 * <p>Khoá là {@code PROVINCE_ID}/{@code WARD_ID}; tên chép lại để hiển thị/in. Client gửi ID (form) hoặc chỉ TÊN/MÃ
 * (import Excel, form cũ): tra theo {@link SyncAreaLookup#pick}.</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class InspectionOrgAreaResolver {

    private final SyncAreaLookup areaLookup;
    private final MessageHelper messageHelper;

    /** Danh sách chọn một cấp ({@code TINH} hoặc {@code XA}) đang hiệu lực — xem {@link SyncAreaLookup#listAreas}. */
    public List<SyncAreaOptionDto> listAreas(String level) {
        return areaLookup.listAreas(level);
    }

    /**
     * Gắn {@code provinceId}/{@code wardId} và chuẩn tên theo danh mục; trả MỌI lỗi (không ném) để import gom theo dòng.
     * Trống thì để kiểm "bắt buộc" xử lý. Danh mục tỉnh rỗng (chưa đồng bộ) ⇒ giữ nguyên tên, không chặn lưu.
     */
    public List<String> resolve(InspectionOrgDto d) {
        List<String> errors = new ArrayList<>();
        if (d.getProvinceId() == null && d.getProvince() == null) {
            d.setWardId(null);
            return errors;
        }
        List<SyncArea> provinces = areaLookup.activeProvinces();
        if (provinces.isEmpty()) {
            log.warn("SYNC_AREA chưa có tỉnh hiệu lực — giữ nguyên Tỉnh/Phường-Xã dạng chữ");
            return errors;
        }
        SyncArea province = SyncAreaLookup.pick(provinces, d.getProvinceId(), d.getProvince());
        if (province == null) {
            errors.add(messageHelper.getMessage("inspectionOrg.validation.province.unknown", display(d.getProvince(), d.getProvinceId())));
            d.setProvinceId(null);
            d.setWardId(null);
            return errors;
        }
        d.setProvinceId(province.getAreaId());
        d.setProvince(province.getName());
        if (d.getWardId() == null && d.getWard() == null) {
            return errors;
        }
        SyncArea ward = SyncAreaLookup.pick(areaLookup.activeWards(province.getAreaId()), d.getWardId(), d.getWard());
        if (ward == null) {
            errors.add(messageHelper.getMessage("inspectionOrg.validation.ward.unknown",
                    display(d.getWard(), d.getWardId()), province.getName()));
            d.setWardId(null);
            return errors;
        }
        d.setWardId(ward.getAreaId());
        d.setWard(ward.getName());
        return errors;
    }

    private static String display(String text, Long id) {
        return text != null ? text : String.valueOf(id);
    }
}
