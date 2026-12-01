plugins {
    java
    kotlin("jvm") version "2.2.0"
    id("org.springframework.boot")
    id("io.spring.dependency-management")
}

springBoot {
    mainClass.set("com.fis.report.ReportServiceApplication")
}

group = "com.fis"
version = "1.0.0"
description = "Report service — báo cáo động (Jasper): nhóm, định nghĩa, tham số, nguồn dữ liệu, xuất online/offline"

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
    implementation(project(":common"))
    // Luồng duyệt + ký số báo cáo chạy trên Flowable (bpm-service, schema riêng dtnn_bpm).
    // Trước 2026-08-24 module này cố ý KHÔNG phụ thuộc bpm-client; đổi khi phân hệ báo cáo có chuỗi
    // ký nhiều bước — xem plans/260824-1330-duyet-ky-so-bao-cao/.
    implementation(project(":bpm-client"))
    // Gửi duyệt / ký / từ chối dùng chung với chứng từ nhập/xuất (2026-10-08).
    implementation(project(":library:fis-approval"))
    // fis-approval gọi API ký qua ITG_ENDPOINT; IntegrationConfig dùng thẳng lớp SPI của fis-integration.
    implementation(project(":library:fis-integration"))

    // --- Spring Boot ----------------------------------------------------------------------------
    implementation("org.springframework.boot:spring-boot-starter-web")
    implementation("org.springframework.boot:spring-boot-starter-actuator")
    implementation("io.micrometer:micrometer-registry-prometheus")

    implementation("io.netty:netty-codec-http")
    implementation(libs.commons.lang3)

    // --- JasperReports --------------------------------------------------------------------------
    // Loại itext bản cũ (AGPL + CVE); jasperreports-pdf đã kéo bản OpenPDF thay thế.
    implementation(libs.bundles.jasperreports) {
        exclude(group = "com.lowagie", module = "itext")
    }

    // --- Xuất Excel (Apache POI, dùng SXSSF để không giữ cả workbook trong RAM) -------------------
    implementation(libs.bundles.apache.poi) {
        exclude(group = "commons-io", module = "commons-io")
    }
    implementation(libs.commons.io)

    // --- Script biểu thức (SCRIPT_VALIDATE / SCRIPT_APPLY / SCRIPT_ON_CHANGE) + JSON --------------
    implementation(libs.mvel2)
    implementation(libs.gson)
    implementation(libs.org.json)

    // --- Driver JDBC cho CSDL nguồn ĐỘNG khai trong REPORT_CONNECTION ----------------------------
    runtimeOnly(libs.bundles.report.jdbc.drivers)

    // --- Annotation processors ------------------------------------------------------------------
    annotationProcessor(libs.lombok)
    annotationProcessor(libs.spring.boot.configuration.processor)
    annotationProcessor(libs.mapstruct.processor)
    annotationProcessor(libs.hibernate.jpamodelgen)

    // --- Test dependencies ----------------------------------------------------------------------
    testCompileOnly(libs.lombok)
    testAnnotationProcessor(libs.lombok)
    testImplementation("org.springframework.boot:spring-boot-starter-test")
    testImplementation("org.springframework.security:spring-security-test")
    // H2 chỉ dùng cho test/benchmark cục bộ, không đóng vào ảnh chạy thật.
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

// Kiểm tra nhanh kết nối JDBC Oracle: ./gradlew :report-service:jdbcCheck -Pargs="<url> <user> <pass>"
tasks.register<JavaExec>("jdbcCheck") {
    group = "verification"
    description = "Kiem nhanh ket noi JDBC Oracle: -Pargs=\"<url> <user> <pass>\"."
    dependsOn("testClasses")
    mainClass.set("com.fis.report.bench.JdbcCheck")
    classpath = sourceSets["test"].runtimeClasspath
    args = ((project.findProperty("args") as String?) ?: "").split(" ").filter { it.isNotBlank() }
    setIgnoreExitValue(true)
}

// Giai ma 1 chuoi ENC(...) trong file cau hinh bang dung bo ma hoa cua ung dung:
//   ./gradlew :report-service:decryptProp -Pargs="<chuoi-ben-trong-ENC>"
// Dung khi chay script van hanh ngoai Spring (vd Document/database/_sync_db.py).
// IN RA MAT KHAU DANG RO - chi chay tai may phat trien.
tasks.register<JavaExec>("validateJrxml") {
    group = "verification"
    description = "Kiem 1 file .jrxml va in tung loi schema kem dong/cot (JasperCompileManager nuot mat)."
    dependsOn("testClasses")
    mainClass.set("com.fis.report.bench.ValidateJrxml")
    classpath = sourceSets["test"].runtimeClasspath
    args = ((project.findProperty("args") as String?) ?: "").split(" ").filter { it.isNotBlank() }
    setIgnoreExitValue(true)
}

// Compile + fill 1 file .jrxml vào CSDL thật rồi xuất PDF (kiểm template plsql mà không cần deploy):
//   ./gradlew :report-service:fillJrxml -Pargs="<jrxml> <out.pdf> <url> <user> <pass> [ten=gia_tri ...]"
tasks.register<JavaExec>("fillJrxml") {
    group = "verification"
    description = "Compile + fill 1 file .jrxml vao CSDL that roi xuat PDF."
    dependsOn("testClasses")
    mainClass.set("com.fis.report.bench.FillJrxmlCheck")
    classpath = sourceSets["test"].runtimeClasspath
    args = ((project.findProperty("args") as String?) ?: "").split(" ").filter { it.isNotBlank() }
    systemProperty("java.awt.headless", "true")
    setIgnoreExitValue(true)
}

tasks.register<JavaExec>("decryptProp") {
    group = "verification"
    description = "Giai ma 1 chuoi ENC(...) trong file cau hinh (IN RA MAT KHAU DANG RO - chi chay tai may phat trien)."
    dependsOn("testClasses")
    mainClass.set("com.fis.report.bench.DecryptDbPassword")
    classpath = sourceSets["test"].runtimeClasspath
    args = ((project.findProperty("args") as String?) ?: "").split(" ").filter { it.isNotBlank() }
    setIgnoreExitValue(true)
}

// E2E pool CSDL động vào Oracle thật: ./gradlew :report-service:dynamicPoolE2E -Pargs="<url> <user> <pass>"
tasks.register<JavaExec>("dynamicPoolE2E") {
    group = "verification"
    description = "E2E pool CSDL dong vao Oracle that: -Pargs=\"<url> <user> <pass>\"."
    dependsOn("testClasses")
    mainClass.set("com.fis.report.bench.DynamicPoolE2E")
    classpath = sourceSets["test"].runtimeClasspath
    args = ((project.findProperty("args") as String?) ?: "").split(" ").filter { it.isNotBlank() }
    setIgnoreExitValue(true)
}

// Benchmark đo peak heap khi fill + export báo cáo (đánh giá tối ưu RAM).
// Chạy: ./gradlew :report-service:benchExport -Pargs="XLSX 100000 off heap" -Pxmx=512m
tasks.register<JavaExec>("benchExport") {
    group = "benchmark"
    description = "Đo peak heap khi fill + export báo cáo Jasper"
    dependsOn("testClasses")
    mainClass.set("com.fis.report.bench.ExportBenchmark")
    classpath = sourceSets["test"].runtimeClasspath
    args = ((project.findProperty("args") as String?) ?: "PDF 10000 off heap").split(" ")
    (project.findProperty("xmx") as String?)?.let { jvmArgs("-Xmx$it") }
    systemProperty("java.awt.headless", "true")
    // Không để Gradle nuốt exit-code OOM thành lỗi build cứng — vẫn muốn thấy dòng kết quả.
    setIgnoreExitValue(true)
}
