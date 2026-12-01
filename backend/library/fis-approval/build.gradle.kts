plugins {
    java
    kotlin("jvm") version "2.2.0"
    id("io.spring.dependency-management")
}

group = "com.fis"
version = "1.0.0"
description = "Luồng ký duyệt dùng chung (báo cáo, chứng từ nhập/xuất) — thư viện opt-in, không phải app"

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
}

dependencies {
    // --- API internal modules -------------------------------------------------------------------
    // Service dùng fis-approval gọi thẳng TaskViewDto / WorkflowStartService ⇒ lộ ra ngoài.
    api(project(":bpm-client"))

    // --- Internal modules -----------------------------------------------------------------------
    implementation(project(":library:fis-core"))
    implementation(project(":library:fis-messaging"))
    // API ký số = 1 dòng ITG_ENDPOINT (mã approval.sign.endpoint-code), gọi qua IntegrationService.
    implementation(project(":library:fis-integration"))
    // Ký số SIM: đọc/ghi file PDF qua kho file của từng service (SimSignFiles).
    implementation(project(":library:fis-file"))
    // Dò chữ mốc + xoay trang để đề xuất khung chữ ký (SimSignPdf). 2.0.30 = bản fontbox deps-bom đang ghim (3.x vỡ).
    implementation(libs.pdfbox)

    // --- Spring Boot ----------------------------------------------------------------------------
    implementation("org.springframework.boot:spring-boot-starter-web")
    // Đọc/ghi WF_APPROVER_ASSIGNMENT, DOC_SIGNATURE bằng JDBC — KHÔNG khai entity: config-engine,
    // inventory, report đều có entity DocSignature riêng, thêm 1 bản nữa là trùng tên entity.
    implementation("org.springframework.boot:spring-boot-starter-jdbc")

    // --- Annotation processors ------------------------------------------------------------------
    annotationProcessor(libs.lombok)
    annotationProcessor(libs.spring.boot.configuration.processor)

    // --- Test -----------------------------------------------------------------------------------
    testImplementation("org.springframework.boot:spring-boot-starter-test")
    testAnnotationProcessor(libs.lombok)
    testCompileOnly(libs.lombok)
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
}

tasks.withType<JavaCompile> {
    options.encoding = encoding
    options.compilerArgs.add("-parameters")
}

tasks.withType<Javadoc> {
    options.encoding = encoding
}
