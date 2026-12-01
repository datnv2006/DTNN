plugins {
    kotlin("jvm") version "2.2.0"
    id("io.spring.dependency-management")
}

group = "com.fis"
version = "1.0.0"
description = "FIS audit module — ghi vết thay đổi entity (Hibernate -> Kafka -> MongoDB)"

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
    implementation(project(":library:fis-cache"))      // RedisHelper: cache SET audit:enabled
    implementation(project(":library:fis-common"))     // AuditEventMessage (contract), SearchRequest, PageableResponse
    implementation(project(":library:fis-core"))       // ResponseBuilder, MessageHelper, exception
    implementation(project(":library:fis-data"))       // BaseRepository/BaseRepositoryImpl, JpaOrderUtils
    implementation(project(":library:fis-messaging"))  // MessagePublisher (producer) + spring-kafka (consumer)
    implementation(project(":library:fis-security"))   // SecurityUtils: ai thực hiện thay đổi

    // --- Implementation dependencies ------------------------------------------------------------
    implementation("org.springframework.boot:spring-boot-starter-web")
    // Oracle AUDIT_CONFIG (JPA) — bảng cấu hình bật/tắt theo entity
    implementation("org.springframework.boot:spring-boot-starter-data-jpa")
    // MongoDB audit_log / table_log / column_log — nơi consumer ghi xuống
    implementation("org.springframework.boot:spring-boot-starter-data-mongodb")

    // --- Annotation processors ------------------------------------------------------------------
    annotationProcessor(libs.lombok)
    annotationProcessor(libs.mapstruct.processor)
    annotationProcessor(libs.spring.boot.configuration.processor)

    // --- Test dependencies ----------------------------------------------------------------------
    testCompileOnly(libs.lombok)
    testAnnotationProcessor(libs.lombok)
    testImplementation("org.springframework.boot:spring-boot-starter-test")
    // H2 để chạy @DataJpaTest kiểm tra AuditPersistenceConfig wire được thật (theo fis-data)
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
}

tasks.withType<JavaCompile> {
    options.encoding = encoding
    // Giữ tên tham số method để Spring MVC suy được @PathVariable/@RequestParam của controller trong lib
    options.compilerArgs.add("-parameters")
}

tasks.withType<Javadoc> {
    options.encoding = encoding
}
