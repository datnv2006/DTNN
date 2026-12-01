plugins {
    java
    kotlin("jvm") version "2.2.0"
    id("org.springframework.boot")
    id("io.spring.dependency-management")
}

springBoot {
    mainClass.set("com.fis.configengine.ConfigEngineServiceApplication")
}

group = "com.fis"
version = "1.0.0"
description = "Config engine service — chung tu dong nhap/xuat (doi ten tu inout-service 2026-09-29; inout gop import-service + export-service 2026-09-22)"

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(21)
    }
}

val encoding = "UTF-8"

repositories {
    mavenCentral()
    // jasperreports-pdf 7.0.7 cần openpdf bản vá riêng của Jaspersoft (1.3.43.jaspersoft.1), không có trên Central.
    // Khoá content: repo này CHỈ phục vụ openpdf + openpdf-parent đúng bản đó, mọi thứ khác vẫn lấy từ Central.
    maven("https://jaspersoft.jfrog.io/artifactory/third-party-ce-artifacts/") {
        content { includeVersionByRegex("com[.]github[.]librepdf", "openpdf(-parent)?", "1[.]3[.]43[.]jaspersoft[.]1") }
    }
}
configurations.all {
    // Ký số SIM (fis-approval) dùng PDFBox 2.0.30 — mang sẵn gói org.apache.pdfbox.io. pdfbox-io 3.0.7 (docx4j kéo cho
    // fontbox 3) trùng gói đó, mà deps-bom ghim fontbox 2.0.30 (không cần pdfbox-io) nên bản 3 vô dụng: loại để không
    // trùng class (IOUtils, RandomAccessRead, ScratchFile…) giữa 2 jar.
    exclude(group = "org.apache.pdfbox", module = "pdfbox-io")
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
    implementation(project(":library:fis-approval"))
    implementation(project(":common"))
    implementation(project(":bpm-client"))

    implementation("io.netty:netty-codec-http")
    implementation(libs.commons.lang3)
    implementation(libs.fop.core)
    // Lọc HTML vùng soạn thảo (DOC_CONTENT) trước khi lưu — chặn script/on*-handler.
    implementation(libs.jsoup)
    // Shared configurable data-permission SQL rewriting (also used by the Oracle source integration test).
    implementation("com.github.jsqlparser:jsqlparser")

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
    implementation(libs.bundles.jasperreports)

    // --- Annotation processors ------------------------------------------------------------------
    annotationProcessor(libs.lombok)
    annotationProcessor(libs.spring.boot.configuration.processor)
    annotationProcessor(libs.mapstruct.processor)
    annotationProcessor(libs.hibernate.jpamodelgen)

    // --- Test dependencies ----------------------------------------------------------------------
    testCompileOnly(libs.lombok)
    testAnnotationProcessor(libs.lombok)
    testImplementation("org.springframework.boot:spring-boot-starter-test")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
    // CSDL nhúng cho test chạy Hibernate thật (xoá-rồi-chèn cùng khoá) — giống category-service
    testRuntimeOnly("com.h2database:h2")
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
