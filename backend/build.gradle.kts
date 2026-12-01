plugins {
	id("org.springframework.boot") version "3.5.16"
	id("io.spring.dependency-management") version "1.1.7"
	id("org.sonarqube") version "6.3.1.5724"
}

group = "com.fis"
version = "1.0.0"
description = "Spring Boot 3 MVC project"

subprojects {
	// Giữ lại tên tham số method sau khi biên dịch để Spring MVC resolve @RequestParam/@PathVariable
	// mà không cần khai báo name tường minh. Plugin Spring Boot cho Gradle KHÔNG tự thêm cờ này
	// (khác với spring-boot-starter-parent của Maven) -> phải cấu hình thủ công cho mọi module.
	tasks.withType<JavaCompile>().configureEach {
		options.compilerArgs.add("-parameters")
	}
}