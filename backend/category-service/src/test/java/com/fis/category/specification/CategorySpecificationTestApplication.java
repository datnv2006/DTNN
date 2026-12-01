package com.fis.category.specification;

import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Gốc {@code @SpringBootConfiguration} cho các test lát cắt JPA của package
 * {@code com.fis.category.specification}.
 *
 * <p><b>Cố ý đặt trong chính package này</b>, không dùng {@code CategoryServiceApplication} thật:
 * {@code @DataJpaTest} đi <b>ngược lên</b> cây package để tìm {@code @SpringBootConfiguration} gần
 * nhất, nên class này được tìm thấy trước. Lấy app class thật sẽ kéo theo mọi {@code @EnableXxx}
 * của service (Kafka, Feign, scheduler...) vào một test chỉ cần EntityManager.</p>
 *
 * <p>CHỈ có trong source test.</p>
 *
 * @since 23/09/2026
 */
@SpringBootApplication
public class CategorySpecificationTestApplication {

}
