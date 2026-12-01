plugins {
    kotlin("jvm") version "2.2.0"
    id("io.spring.dependency-management")
}

group = "com.fis"
version = "1.0.0"
description = "FIS security module"

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(21)
    }
}

val encoding = "UTF-8"
val versions = mapOf(
    "bcprov" to "1.85"
)

repositories {
    mavenCentral()
}

dependencies {
    // --- BOM ------------------------------------------------------------------------------------
    api(enforcedPlatform(project(":library:deps-bom")))

    // --- API dependencies -----------------------------------------------------------------------
    api("org.springframework.boot:spring-boot-starter-security")
    api("org.springframework.boot:spring-boot-starter-oauth2-client")
    api("org.springframework.boot:spring-boot-starter-oauth2-resource-server")

    // --- Internal modules -----------------------------------------------------------------------
    implementation(project(":library:fis-core"))

    // --- Spring Boot ----------------------------------------------------------------------------
    implementation("org.springframework.boot:spring-boot-starter-web")

    // --- Implementation dependencies ------------------------------------------------------------
    implementation("org.bouncycastle:bcprov-jdk18on:${versions["bcprov"]}")

    // --- Annotation processors ------------------------------------------------------------------
    annotationProcessor(libs.lombok)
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
