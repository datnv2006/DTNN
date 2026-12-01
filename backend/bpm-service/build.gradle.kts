plugins {
    java
    kotlin("jvm") version "2.2.0"
    id("org.springframework.boot")
    id("io.spring.dependency-management")
}

springBoot {
    mainClass.set("com.fis.bpm.BpmServiceApplication")
}

group = "com.fis"
version = "1.0.0"
description = "BPM service — engine Flowable 7.2 cho luồng nghiệp vụ nhập/xuất (schema riêng dtnn_bpm)"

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
    // fis-data: KHÔNG có entity/repository nào ở đây, nhưng nó mang `ojdbc11` (runtimeOnly) —
    // Flowable cần DataSource Oracle. Bỏ nó ra là engine không khởi tạo được schema.
    implementation(project(":library:fis-core"))
    implementation(project(":library:fis-data"))
    implementation(project(":library:fis-logging"))
    implementation(project(":library:fis-security"))
    implementation(project(":library:fis-common"))
    implementation(project(":common"))

    implementation("io.netty:netty-codec-http")
    implementation(libs.commons.lang3)

    // --- Spring Boot ----------------------------------------------------------------------------
    implementation("org.springframework.boot:spring-boot-starter-web")
    implementation("org.springframework.boot:spring-boot-starter-actuator")
    implementation("io.micrometer:micrometer-registry-prometheus")

    // --- Flowable -------------------------------------------------------------------------------
    implementation(libs.flowable.spring.boot.starter.process)

    // --- Annotation processors ------------------------------------------------------------------
    annotationProcessor(libs.lombok)
    annotationProcessor(libs.spring.boot.configuration.processor)

    // --- Test dependencies ----------------------------------------------------------------------
    testCompileOnly(libs.lombok)
    testAnnotationProcessor(libs.lombok)
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
    testImplementation("org.springframework.boot:spring-boot-starter-test")
}

configurations.configureEach {
    exclude(group = "com.sun.xml.bind", module = "jaxb-core")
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
// Tên jar để mặc định `bpm-service-<version>.jar` — Dockerfile COPY đúng tên đó, khớp quy ước
// 6 service còn lại. Đổi `version` ở trên thì phải sửa Dockerfile theo.
