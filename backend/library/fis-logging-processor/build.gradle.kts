plugins {
    kotlin("jvm") version "2.2.0"
    id("io.spring.dependency-management")
}

group = "com.fis"
version = "1.0.0"
description = "FIS logging processor module"

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(21)
    }
}

val encoding = "UTF-8"

repositories {
    mavenCentral()
}

dependencies {
    // --- BOM ------------------------------------------------------------------------------------
    api(enforcedPlatform(project(":library:deps-bom")))

    // --- Internal modules -----------------------------------------------------------------------
    implementation(project(":library:fis-common"))   // SearchRequest, Pagination, PageableResponse cho API tra log
    implementation(project(":library:fis-core"))
    implementation(project(":library:fis-data"))
    implementation(project(":library:fis-logging"))
    // Consumer audit log: cần spring-kafka (@KafkaListener) + KafkaBeanNames của fis-messaging
    implementation(project(":library:fis-messaging"))

    // --- Implementation dependencies ------------------------------------------------------------
    implementation(libs.caffeine)
    implementation("org.springframework.boot:spring-boot-starter-web")
    // HTTP exchange logs (access_log) và audit log (audit_log/table_log/column_log) lưu MongoDB
    implementation("org.springframework.boot:spring-boot-starter-data-mongodb")

    // --- Annotation processors ------------------------------------------------------------------
    annotationProcessor(libs.lombok)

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
}

tasks.withType<JavaCompile> {
    options.encoding = encoding
}

tasks.withType<Javadoc> {
    options.encoding = encoding
}
