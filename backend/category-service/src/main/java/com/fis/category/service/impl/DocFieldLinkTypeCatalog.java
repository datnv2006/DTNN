package com.fis.category.service.impl;

import com.business.common.entity.ApDomain;
import com.business.common.repository.ApDomainRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;

/** Bổ sung danh mục chuẩn nếu thiếu; không ghi đè tên/trạng thái do quản trị đã cấu hình. */
@Component
@RequiredArgsConstructor
public class DocFieldLinkTypeCatalog implements ApplicationRunner {
    public static final String TYPE = "LINK_TYPE";
    static final List<String[]> ROLES = List.of(
            new String[]{"PLAN", "Kế hoạch"}, new String[]{"DECISION", "Quyết định"},
            new String[]{"ORDER", "Lệnh nhập/xuất"}, new String[]{"VOUCHER", "Phiếu nhập/xuất"},
            new String[]{"SHIPPING_MINUTES", "Biên bản gửi hàng"}, new String[]{"WH_PREP_MINUTES", "Biên bản chuẩn bị kho"},
            new String[]{"SAMPLING", "Biên bản lấy mẫu"}, new String[]{"TECH_DOSSIER", "Hồ sơ kỹ thuật"},
            new String[]{"CLOSING", "Biên bản kết thúc nhập"}, new String[]{"QUALITY_INSPECTION", "Phiếu kiểm tra chất lượng"},
            new String[]{"TALLY_SHEET", "Bảng kê cân"});
    private final ApDomainRepository domains;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        LocalDateTime now = LocalDateTime.now(ZoneId.systemDefault());
        for (String[] role : ROLES) {
            if (!domains.existsByTypeAndCode(TYPE, role[0])) {
                domains.save(ApDomain.builder().type(TYPE).code(role[0]).name(role[1]).value(role[0]).status(1)
                        .createdAt(now).updatedAt(now).createdBy("system").updatedBy("system").build());
            }
        }
    }
}
