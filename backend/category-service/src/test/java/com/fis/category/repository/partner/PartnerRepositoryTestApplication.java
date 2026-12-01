package com.fis.category.repository.partner;

import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Gốc {@code @SpringBootConfiguration} cho test lát cắt JPA của các truy vấn API Liên danh — đặt ngay trong package để
 * {@code @DataJpaTest} không leo lên {@code CategoryServiceApplication} thật (kéo Kafka, Feign, scheduler...).
 *
 * @since 22/10/2026
 */
@SpringBootApplication
public class PartnerRepositoryTestApplication {
}
