plugins {
    java
    kotlin("jvm") version "2.2.0"
    id("org.springframework.boot")
    id("io.spring.dependency-management")
}

springBoot {
    mainClass.set("com.fis.log.LogServiceApplication")
}

group = "com.fis"
version = "1.0.0"
description = "Log service — nhận log từ Kafka ghi MongoDB + API tra cứu audit log / http exchange log"

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(21)
    }
}

val encoding = "UTF-8"

repositories {
    mavenCentral()
}
configurations.all {
    resolutionStrategy {
        dependencySubstitution {
            substitute(module("org.lz4:lz4-java"))
                .using(module("at.yawk.lz4:lz4-java:1.11.1"))
                .because("Thay thế bản cũ chứa lỗi CVE-2025-12183 bằng bản fork mới nhất")
        }
    }
}
dependencies {
    // --- Internal modules -----------------------------------------------------------------------
    // fis-audit      : consumer dtnn.audit.entity-change + API /audit-log, /audit-config
    // fis-logging-processor : consumer dtnn.log.http-exchange + API /http-exchange-log
    // fis-logging    : bên sinh log HTTP của chính service này (publish lên topic)
    implementation(project(":library:fis-audit"))
    implementation(project(":library:fis-cache"))
    implementation(project(":library:fis-core"))
    implementation(project(":library:fis-data"))
    implementation(project(":library:fis-logging"))
    implementation(project(":library:fis-logging-processor"))
    implementation(project(":library:fis-messaging"))
    implementation(project(":library:fis-security"))
    implementation(project(":library:fis-common"))
    implementation(project(":common"))
    // KHÔNG khai :bpm-client — log-service không gọi bpm-service. Khai vào là bắt buộc phải có
    // khối `bpm.client` trong backend.yml, thiếu là sập lúc khởi động.
    // KHÔNG khai fis-file / fis-integration / fis-data-permission — không dùng.

    implementation("io.netty:netty-codec-http")
    implementation(libs.commons.lang3)

    // --- Spring Boot ----------------------------------------------------------------------------
    implementation("org.springframework.boot:spring-boot-starter-web")
    implementation("org.springframework.boot:spring-boot-starter-actuator")
    implementation("io.micrometer:micrometer-registry-prometheus")
    // fis-audit và fis-logging-processor khai starter này ở scope `implementation` (không `api`),
    // nên nó chỉ có ở RUNTIME classpath của service. Khai lại ở đây để có COMPILE classpath
    // (cần khi viết @Document / MongoTemplate trong package com.fis.log).
    implementation("org.springframework.boot:spring-boot-starter-data-mongodb")

    // --- Annotation processors ------------------------------------------------------------------
    annotationProcessor(libs.lombok)
    annotationProcessor(libs.spring.boot.configuration.processor)
    annotationProcessor(libs.mapstruct.processor)
    annotationProcessor(libs.hibernate.jpamodelgen)

    // --- Test dependencies ----------------------------------------------------------------------
    testCompileOnly(libs.lombok)
    testAnnotationProcessor(libs.lombok)
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
    testImplementation("org.springframework.boot:spring-boot-starter-test")
}

val compileOnly by configurations
val annotationProcessor by configurations

compileOnly.extendsFrom(annotationProcessor)

/**
 * Import Spring Boot's BOM to manage consistent dependency versions
 */
dependencyManagement {
    imports {
        mavenBom(org.springframework.boot.gradle.plugin.SpringBootPlugin.BOM_COORDINATES)
    }
}

tasks.withType<Test> {
    useJUnitPlatform()
    jvmArgs("-Xshare:off")
}

tasks.withType<JavaCompile> {
    options.encoding = encoding
    // Giữ tên tham số method trong bytecode để Spring MVC suy được tên @PathVariable/@RequestParam
    // (không có cờ này -> lỗi 400 "parameter name information not available via reflection").
    options.compilerArgs.add("-parameters")
}

tasks.withType<Javadoc> {
    options.encoding = encoding
}
