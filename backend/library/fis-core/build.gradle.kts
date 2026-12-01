plugins {
    java
    kotlin("jvm") version "2.2.0"
    id("io.spring.dependency-management")
}

group = "com.fis"
version = "1.0.0"
description = "FIS core module"

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(21)
    }
}

val encoding = "UTF-8"
val versions = mapOf(
    "commonsText" to "1.14.0",
    "jasypt" to "3.0.5",
    "dotenv" to "3.2.0",
    "javaJwt" to "4.5.0",
    "httpclient" to "5.6.3"
)

repositories {
    mavenCentral()
}

dependencies {
    // --- API internal modules -------------------------------------------------------------------
    api(enforcedPlatform(project(":library:deps-bom")))
    api(project(":library:fis-common"))

    // --- API dependencies -----------------------------------------------------------------------
    api(libs.openapi)
    api(libs.mapstruct)
    api("org.apache.commons:commons-text:${versions["commonsText"]}")
    api("com.auth0:java-jwt:${versions["javaJwt"]}")
    api("org.springframework.boot:spring-boot-starter-validation")
    api("org.apache.httpcomponents.client5:httpclient5:${versions["httpclient"]}")

    // --- Implementation dependencies ------------------------------------------------------------
    implementation(libs.mapstruct.binding)
    implementation("org.springframework.boot:spring-boot-starter-web")
    implementation("io.github.cdimascio:dotenv-java:${versions["dotenv"]}")
    implementation("com.github.ulisesbocchio:jasypt-spring-boot-starter:${versions["jasypt"]}")

    // --- Annotation processors ------------------------------------------------------------------
    annotationProcessor(libs.lombok)
    annotationProcessor(libs.spring.boot.configuration.processor)
    annotationProcessor(libs.mapstruct.processor)

    // --- Test dependencies ----------------------------------------------------------------------
    testImplementation("org.springframework.boot:spring-boot-starter-test")
    // TransactionSystemException cho DbErrorHandlingTest — main KHÔNG phụ thuộc spring-tx (dò theo tên lớp)
    testImplementation("org.springframework:spring-tx")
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
}

tasks.withType<Javadoc> {
    options.encoding = encoding
}
