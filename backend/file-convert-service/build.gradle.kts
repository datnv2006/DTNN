plugins {
    java
    kotlin("jvm") version "2.2.0"
    id("org.springframework.boot")
    id("io.spring.dependency-management")
}

group = "com.fis"
version = "1.0.0"
description = "File convert service"

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(21)
    }
}

val encoding = "UTF-8"
val versions = mapOf(
    "jodconverter" to "4.4.11"
)

repositories {
    mavenCentral()
}
configurations.all {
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
    implementation(project(":library:fis-core"))
    implementation(project(":library:fis-file")) {
        exclude("com.squareup.okhttp3", "okhttp")
        exclude("org.apache.httpcomponents", "httpclient")
    }
    implementation(project(":library:fis-logging"))
    implementation(project(":library:fis-security"))

    implementation("io.netty:netty-codec-http")
    implementation(libs.commons.lang3)

    // --- Spring Boot ----------------------------------------------------------------------------
    implementation("org.springframework.boot:spring-boot-starter-web")
    implementation("org.springframework.boot:spring-boot-starter-actuator")

    // --- JODConverter ----------------------------------------------------------------------------
    implementation("org.jodconverter:jodconverter-spring-boot-starter:${versions["jodconverter"]}")
    implementation("org.jodconverter:jodconverter-local:${versions["jodconverter"]}")

    // --- Utilities ------------------------------------------------------------------------------
    implementation("commons-io:commons-io")

    // --- Annotation processors ------------------------------------------------------------------
    annotationProcessor(libs.lombok)
    annotationProcessor(libs.mapstruct.processor)
    annotationProcessor(libs.spring.boot.configuration.processor)

    // --- Test (chi test binding cau hinh log che credential) ---------------------------------------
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
