plugins {
    kotlin("jvm") version "2.2.0"
    id("io.spring.dependency-management")
}

group = "com.fis"
version = "1.0.0"
description = "FIS file module"

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(21)
    }
}

val encoding = "UTF-8"
val versions = mapOf(
    "minio" to "8.6.0",
    "tika" to "3.2.3",
    "awssdk" to "2.38.2"
)

repositories {
    mavenCentral()
}

dependencies {
    // --- BOM ------------------------------------------------------------------------------------
    implementation(platform("software.amazon.awssdk:bom:${versions["awssdk"]}"))

    // --- Internal modules -----------------------------------------------------------------------
    implementation(project(":library:fis-core"))

    // --- Spring Boot ----------------------------------------------------------------------------
    implementation("org.springframework.boot:spring-boot-starter-web")
    implementation("org.springframework.boot:spring-boot-starter-aop")
    implementation("org.springframework.boot:spring-boot-starter-validation")

    // --- Storage clients ------------------------------------------------------------------------
    implementation("io.minio:minio:${versions["minio"]}")
    implementation("software.amazon.awssdk:s3")
    implementation("software.amazon.awssdk:sts")
    implementation("software.amazon.awssdk:url-connection-client")

    // --- Content-Type detection / parsing -------------------------------------------------------
    implementation("org.apache.tika:tika-core:${versions["tika"]}")
    implementation("org.apache.tika:tika-parsers:${versions["tika"]}")

    // --- Docx templating + PDF export (docx4j + Apache FOP) -------------------------------------
    implementation(libs.bundles.docx4j)

    // --- Utilities ------------------------------------------------------------------------------
    implementation("commons-io:commons-io")

    // Needed only by the optional LibreOffice-over-HTTP PDF converter (SecurityUtils token).
    // compileOnly to avoid forcing security auto-config on every fis-file consumer.
    compileOnly(project(":library:fis-security"))

    // --- Annotation processors ------------------------------------------------------------------
    annotationProcessor(libs.lombok)

    // --- Test dependencies ----------------------------------------------------------------------
    // Bộ test tương thích ở src/test/java/com/fis/file/compat CHỈ chạy khi có biến môi trường
    // COMPAT_ENDPOINT (xem CompatSupport) — `gradlew build` không cần MinIO/Ceph nào đang chạy.
    // AWS SDK + MinIO SDK đã có sẵn trên test classpath vì testImplementation kế thừa implementation.
    testImplementation("org.springframework.boot:spring-boot-starter-test")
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

    // Bộ test tương thích (com.fis.file.compat) đọc cấu hình từ BIẾN MÔI TRƯỜNG. Gradle KHÔNG tự
    // truyền env của shell vào JVM test — và với daemon đang sống thì env còn có thể là của lần
    // khởi động trước. Nên nhận qua -P rồi chuyển tay vào env của JVM test:
    //
    //   ./gradlew :library:fis-file:test -PCOMPAT_PROVIDER=ceph \
    //       -PCOMPAT_ENDPOINT=http://10.15.24.200:7480 \
    //       -PCOMPAT_ACCESS_KEY=... -PCOMPAT_SECRET_KEY=... -PCOMPAT_BUCKET=ims
    //
    // Không truyền gì thì các test compat tự bỏ qua (@EnabledIfEnvironmentVariable).
    listOf(
        "COMPAT_PROVIDER", "COMPAT_ENDPOINT", "COMPAT_ACCESS_KEY",
        "COMPAT_SECRET_KEY", "COMPAT_BUCKET", "COMPAT_REGION", "COMPAT_PATH_STYLE"
    ).forEach { key ->
        (findProperty(key) as String?)?.let { environment(key, it) }
    }
}

tasks.withType<JavaCompile> {
    options.encoding = encoding
}

tasks.withType<Javadoc> {
    options.encoding = encoding
}
