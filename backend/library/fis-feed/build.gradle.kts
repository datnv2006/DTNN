plugins {
    kotlin("jvm") version "2.2.0"
    id("io.spring.dependency-management")
}

group = "com.fis"
version = "1.0.0"
description = "FIS feed module — đẩy dữ liệu sang Kho dữ liệu dùng chung (Hibernate + điểm đẩy tường minh -> Kafka)"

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
    implementation(project(":library:fis-common"))     // SearchRequest, PageableResponse
    implementation(project(":library:fis-core"))       // ResponseBuilder, MessageHelper, CoreUtils, exception
    implementation(project(":library:fis-data"))       // BaseRepositoryImpl (repositoryBaseClass dùng chung), JpaOrderUtils
    implementation(project(":library:fis-messaging"))  // MessagePublisher (producer Kafka)

    // --- Implementation dependencies ------------------------------------------------------------
    // Oracle FEED_CONFIG / FEED_FIELD (JPA) + đọc nguồn bằng NamedParameterJdbcTemplate (spring-jdbc đi kèm)
    implementation("org.springframework.boot:spring-boot-starter-data-jpa")
    implementation("org.springframework.boot:spring-boot-starter-web")
    implementation("org.springframework.boot:spring-boot-starter-validation")
    implementation("com.fasterxml.jackson.core:jackson-databind")

    // --- Annotation processors ------------------------------------------------------------------
    annotationProcessor(libs.lombok)
    annotationProcessor(libs.spring.boot.configuration.processor)

    // --- Test dependencies ----------------------------------------------------------------------
    testCompileOnly(libs.lombok)
    testAnnotationProcessor(libs.lombok)
    testImplementation("org.springframework.boot:spring-boot-starter-test")
    // H2 để chạy @DataJpaTest kiểm tra FeedPersistenceConfig wire được thật (theo fis-data)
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
