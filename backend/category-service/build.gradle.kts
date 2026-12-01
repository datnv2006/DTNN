plugins {
    java
    kotlin("jvm") version "2.2.0"
    id("org.springframework.boot")
    id("io.spring.dependency-management")
}

springBoot {
    mainClass.set("com.fis.category.CategoryServiceApplication")
}

group = "com.fis"
version = "1.0.0"
description = "Category service — danh mục dùng chung (kho, hàng hóa, chứng từ, hồ sơ, AP_DOMAIN)"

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
    implementation(project(":library:fis-audit"))
    // Feed sang Kho dữ liệu dùng chung (Kafka) — mặc định tắt, bật bằng FEED_ENABLED=true
    implementation(project(":library:fis-feed"))
    implementation(project(":library:fis-cache"))
    implementation(project(":library:fis-core"))
    implementation(project(":library:fis-data"))
    implementation(project(":library:fis-data-permission"))
    implementation(project(":library:fis-file"))
    implementation(project(":library:fis-logging"))
    implementation(project(":library:fis-logging-processor"))
    implementation(project(":library:fis-messaging"))
    implementation(project(":library:fis-security"))
    implementation(project(":library:fis-common"))
    implementation(project(":library:fis-integration"))
    implementation(project(":common"))
    // Goi bpm-service (deploy BPMN, doc cay buoc). Bat buoc kem @Import(BpmClientScanConfig)
    // + khoi `bpm.client` trong backend.yml — thieu la sap luc khoi dong.
    implementation(project(":bpm-client"))

    implementation("io.netty:netty-codec-http")
    implementation(libs.commons.lang3)
    implementation("com.github.jsqlparser:jsqlparser")
    implementation(libs.fop.core)

    // --- Spring Boot ----------------------------------------------------------------------------
	implementation("org.springframework.boot:spring-boot-starter-web")
    implementation("org.springframework.boot:spring-boot-starter-actuator")
    implementation("io.micrometer:micrometer-registry-prometheus")

    // --- Implementation dependencies ------------------------------------------------------------
    implementation(libs.bundles.apache.poi) {
        exclude(group = "commons-io", module = "commons-io")
    }
    implementation(libs.bundles.docx4j) {
        exclude(group = "com.google.errorprone", module = "error_prone_annotations")
        exclude(group = "org.apache.commons", module = "commons-compress")
    }
    implementation(libs.bundles.jaxb)

    // --- Annotation processors ------------------------------------------------------------------
    annotationProcessor(libs.lombok)
    annotationProcessor(libs.spring.boot.configuration.processor)
    annotationProcessor(libs.mapstruct.processor)
    annotationProcessor(libs.hibernate.jpamodelgen)

    // --- Test dependencies ----------------------------------------------------------------------
    testCompileOnly(libs.lombok)
    testAnnotationProcessor(libs.lombok)
    testImplementation("org.springframework.boot:spring-boot-starter-test")
    // CSDL nhúng cho @DataJpaTest: chạy thật truy vấn tìm kiếm bỏ dấu của các màn danh mục —
    // sai tên field trong root.get("...") thì biên dịch vẫn qua, chỉ chết lúc chạy.
    testRuntimeOnly("com.h2database:h2")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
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
