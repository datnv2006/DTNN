plugins {
    java
    kotlin("jvm") version "2.2.0"
    id("org.springframework.boot")
    id("io.spring.dependency-management")
}

springBoot {
    mainClass.set("com.fis.inventory.InventoryServiceApplication")
}

group = "com.fis"
version = "1.0.0"
description = "Inventory service — luu kho (the kho, the kiem ke, so theo doi bao quan, bao hanh bao duong) + chi tieu chat luong. Doi ten tu control-quality 2026-09-29"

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
    // Sổ theo dõi bảo quản ký 4 chân như nhập/xuất (2026-10-17) — luồng ký duyệt chung + facade Flowable.
    implementation(project(":library:fis-approval"))
    implementation(project(":bpm-client"))
    implementation(project(":common"))

    implementation("io.netty:netty-codec-http")
    implementation(libs.commons.lang3)
    implementation(libs.fop.core)
    // Mã QR trên Thẻ lô hàng (Mẫu 08-KTBQ) — sinh ảnh PNG phía server
    implementation(libs.zxing.core)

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
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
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
