package com.fis.report.bench;

import com.fis.report.ReportServiceApplication;
import com.business.common.entity.ApDomain;
import com.business.common.repository.ApDomainRepository;
import com.fis.report.entity.ReportInstance;
import com.fis.report.repository.ReportQualityRepository;
import com.fis.report.specification.ReportQualitySpecification;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.data.jpa.domain.Specification;

/**
 * Chạy tay với cấu hình Oracle thật của report-service (chỉ đọc): xác nhận điều kiện lọc Đợt nhập bằng
 * {@code JSON_VALUE} trên {@code PARAM_JSON} chạy được trên Oracle (task T068, plan-backend R17).
 *
 * <p>In số bản báo cáo của từng mã đợt đang hiệu lực trong IMP_BATCH_PARAM và của "Tất cả". Nếu Oracle báo lỗi vì đường dẫn JSON bị đẩy thành
 * tham số bind thì phải đổi {@code ReportQualitySpecification.hasBatch} sang hàm {@code sql(...)} của
 * Hibernate 6.</p>
 */
public final class ReportQualityBatchFilterCheck {

    public static void main(String[] args) {
        try (ConfigurableApplicationContext context = new SpringApplicationBuilder(ReportServiceApplication.class)
                .web(WebApplicationType.NONE)
                .run(args)) {
            ReportQualityRepository repository = context.getBean(ReportQualityRepository.class);
            ApDomainRepository apDomainRepository = context.getBean(ApDomainRepository.class);
            print(repository, "TAT CA", ReportQualitySpecification.hasBatch(null));
            for (ApDomain batch : apDomainRepository.findByTypeActive("IMP_BATCH_PARAM")) {
                print(repository, "DOT " + batch.getCode(), ReportQualitySpecification.hasBatch(batch.getCode()));
            }
        }
    }

    /** Chạy một điều kiện lọc và in số bản ghi khớp; lỗi SQL sẽ nổ ngay tại đây. */
    private static void print(ReportQualityRepository repository, String label, Specification<ReportInstance> spec) {
        System.out.println(label + " -> " + repository.count(spec) + " ban ghi");
    }

    private ReportQualityBatchFilterCheck() {
    }
}
