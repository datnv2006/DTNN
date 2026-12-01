package com.fis.report.bench;

import com.fis.report.ReportServiceApplication;
import com.fis.report.dto.ReportQualityUnitDto;
import com.fis.report.repository.ReportQualityRepository;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;

import java.util.List;

/**
 * Chạy tay với cấu hình Oracle thật của report-service: in đơn vị, cây con và chuỗi đơn vị cha của ba đơn
 * vị thử nghiệm, để xác nhận các native query của {@link ReportQualityRepository} chạy đúng trên Oracle.
 */
public final class ReportQualityRepositoryCheck {

private static final long[] TEST_UNIT_IDS = {11L, 30L, 1L};

    public static void main(String[] args) {
        try (ConfigurableApplicationContext context = new SpringApplicationBuilder(ReportServiceApplication.class)
                .web(WebApplicationType.NONE)
                .run(args)) {
            ReportQualityRepository repository = context.getBean(ReportQualityRepository.class);
            for (long id : TEST_UNIT_IDS) {
                System.out.println("UNIT " + id + " = " + toUnits(repository.findUnitById(id)));
                System.out.println("SUBTREE " + id + " = " + toUnits(repository.findUnitSubtree(id)));
                System.out.println("ANCESTORS " + id + " = " + toUnits(repository.findUnitAncestors(id)));
                System.out.println("CHILDREN " + id + " = " + toUnits(repository.findUnitChildren(id)));
            }
        }
    }

    private static List<ReportQualityUnitDto> toUnits(List<Object[]> rows) {
        return rows.stream().map(ReportQualityUnitDto::fromRow).toList();
    }

    private ReportQualityRepositoryCheck() {
    }
}
