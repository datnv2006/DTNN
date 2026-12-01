package com.fis.gateway;

import com.fis.core.config.ComponentScanConfig;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration;
import org.springframework.boot.autoconfigure.orm.jpa.HibernateJpaAutoConfiguration;
import org.springframework.context.annotation.Import;

/**
 * Cổng vào duy nhất của hệ thống — CHỈ định tuyến, không xác thực, không validate, không DB.
 * <p>
 * Tầng authorization dựa trên bảng {@code SEC_*} đã được gỡ (2026-08-06). Hệ quả cần nhớ:
 * <ul>
 *   <li>Gateway khởi động được mà không cần Oracle — vì vậy chặn cứng autoconfig DataSource/JPA,
 *       phòng khi một thư viện nền tảng kéo {@code spring-boot-starter-data-jpa} vào classpath
 *       theo đường gián tiếp.</li>
 *   <li>Header {@code Authorization} được forward NGUYÊN VẸN xuống service đích. Các service
 *       nghiệp vụ tự parse JWT để lấy {@code SecurityUtils.getSubject()} phục vụ phân quyền dữ
 *       liệu row-level và audit {@code CREATED_BY} — đừng thêm filter xoá header này.</li>
 * </ul>
 *
 * @author Phuc Vu Minh
 * @since 02/08/2025
 */
@SpringBootApplication(exclude = {DataSourceAutoConfiguration.class, HibernateJpaAutoConfiguration.class})
@Import(ComponentScanConfig.class)
public class ApiGatewayApplication {

    public static void main(String[] args) {
        SpringApplication.run(ApiGatewayApplication.class, args);
    }
}
