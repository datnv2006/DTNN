plugins {
    java
    kotlin("jvm") version "2.2.0"
    id("io.spring.dependency-management")
}

group = "com.fis"
version = "1.0.0"
description = "BPM client — SDK gọi facade /bpm/** của bpm-service (thư viện, không phải app)"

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
    // --- Internal modules -----------------------------------------------------------------------
    implementation(project(":library:fis-cache"))
    implementation(project(":library:fis-core"))
    implementation(project(":library:fis-logging"))
    implementation(project(":library:fis-security"))
    implementation(project(":library:fis-common"))

    // --- Spring Boot ----------------------------------------------------------------------------
    implementation("org.springframework.boot:spring-boot-starter-web")

    // --- Annotation processors ------------------------------------------------------------------
    annotationProcessor(libs.lombok)
    annotationProcessor(libs.spring.boot.configuration.processor)

    // --- Test -----------------------------------------------------------------------------------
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
}

tasks.withType<JavaCompile> {
    options.encoding = encoding
    options.compilerArgs.add("-parameters")
}

tasks.withType<Javadoc> {
    options.encoding = encoding
}
