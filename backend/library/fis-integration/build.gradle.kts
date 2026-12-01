plugins {
    java
    kotlin("jvm") version "2.2.0"
    id("io.spring.dependency-management")
}

group = "com.fis"
version = "1.0.0"
description = "FIS integration module (dynamic 3rd-party API config, mapping, reliability, signing)"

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
    implementation(project(":library:fis-core"))       // RestClientHelper, EncryptionUtils, ResponseBuilder, CoreUtils
    implementation(project(":library:fis-common"))      // FreeMarkerRenderer, ApiResponse, MapstructConfig, ValidationUtils
    implementation(project(":library:fis-data"))        // BaseRepository/BaseServiceImpl (+ spring-boot-starter-data-jpa)
    implementation(project(":library:fis-cache"))       // RedisHelper (idempotency + cache)
    implementation(project(":library:fis-messaging"))   // MessagePublisher (dead-letter/async)
    implementation(project(":library:fis-security"))

    // --- Spring ---------------------------------------------------------------------------------
    implementation("org.springframework.boot:spring-boot-starter-web")

    // --- Dynamic response extraction ------------------------------------------------------------
    implementation("com.jayway.jsonpath:json-path")

    // --- Mapping / Annotation processors --------------------------------------------------------
    implementation(libs.mapstruct)
    annotationProcessor(libs.lombok)
    annotationProcessor(libs.mapstruct.processor)
    annotationProcessor(libs.mapstruct.binding)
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
