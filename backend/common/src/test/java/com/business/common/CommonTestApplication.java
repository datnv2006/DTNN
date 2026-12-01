package com.business.common;

import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Gốc {@code @SpringBootConfiguration} cho các test lát cắt của module {@code common} (theo khuôn
 * {@code FisAuditTestApplication} của library/fis-audit). {@code @DataJpaTest} bắt buộc phải tìm
 * thấy một class như thế này khi đi ngược lên cây package, nếu không sẽ lỗi
 * {@code Unable to find a @SpringBootConfiguration}.
 *
 * <p>CHỈ có trong source test — module không mang theo class khởi động vào runtime của service.</p>
 *
 * @since 23/09/2026
 */
@SpringBootApplication
public class CommonTestApplication {

}
