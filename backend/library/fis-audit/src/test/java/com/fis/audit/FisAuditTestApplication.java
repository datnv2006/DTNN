package com.fis.audit;

import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Gốc {@code @SpringBootConfiguration} cho các test lát cắt của library (theo khuôn
 * {@code FisDataTestApplication} của fis-data). {@code @DataJpaTest} bắt buộc phải tìm thấy một
 * class như thế này khi đi ngược lên cây package, nếu không sẽ lỗi
 * {@code Unable to find a @SpringBootConfiguration}.
 *
 * <p>CHỈ có trong source test — library không mang theo class khởi động vào runtime của service.</p>
 *
 * @since 11/08/2026
 */
@SpringBootApplication
public class FisAuditTestApplication {

}
