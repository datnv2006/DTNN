package com.fis.notify.config;

import com.fis.data.repository.impl.BaseRepositoryImpl;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.data.mongodb.repository.config.EnableMongoRepositories;

/**
 * Khai persistence cho notify-service — service DUY NHẤT trong repo dùng CẢ Oracle và Mongo cho
 * dữ liệu nghiệp vụ của chính nó.
 *
 * <p><b>Vì sao tách {@code repository/jpa} và {@code repository/mongo} thành hai package rời:</b>
 * nếu để chung một package thì cả hai scanner cùng thấy mọi interface, và cơ chế phân giải
 * "multiple Spring Data modules" phải TỰ ĐOÁN interface nào thuộc module nào (theo kiểu của
 * domain class). Đoán sai thì bean được tạo nhưng gọi runtime mới nổ. Tách package là cách
 * {@code fis-audit} đang làm ({@code repository/jpa} + {@code repository/mongo}) — theo luôn.</p>
 *
 * <p><b>Vì sao phải khai {@code @EnableMongoRepositories} tường minh:</b>
 * {@code com.fis.logging.processor.config.LoggingPersistenceConfig} và
 * {@code com.fis.audit.config.AuditConsumerConfig} đã khai {@code @EnableMongoRepositories} với
 * {@code basePackages} tường minh, và cả hai được component-scan vào mọi service qua
 * {@code ComponentScanConfig}. Khai tường minh như vậy <b>thay thế</b> phần scan tự động của
 * Spring Boot — nên repo Mongo của {@code com.fis.notify} sẽ KHÔNG được đăng ký nếu thiếu dòng
 * dưới đây. Nhiều {@code @EnableMongoRepositories} trên các lớp {@code @Configuration} khác nhau
 * thì cộng dồn, không đè nhau.</p>
 *
 * <p>Không khai {@code @MapperScan} (MyBatis): notify-service không dùng MyBatis.</p>
 */
@Configuration
@EnableJpaRepositories(
        basePackages = {"com.fis.notify.repository.jpa"},
        repositoryBaseClass = BaseRepositoryImpl.class)
@EnableMongoRepositories(basePackages = {"com.fis.notify.repository.mongo"})
@EntityScan(basePackages = {"com.fis.notify.entity"})
public class PersistenceConfig {

}
