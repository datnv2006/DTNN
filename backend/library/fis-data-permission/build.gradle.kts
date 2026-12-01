plugins {
    java
    kotlin("jvm") version "2.2.0"
    id("io.spring.dependency-management")
}

group = "com.fis"
version = "1.0.0"
description = "FIS data permission module (row-level rule catalog, cache, enforcement)"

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
    // BOM nội bộ pin version (JSqlParser...)
    api(enforcedPlatform(project(":library:deps-bom")))

    // --- Internal modules ---
    implementation(project(":library:fis-core"))
    implementation(project(":library:fis-cache"))

    // --- Spring ---
    api("org.springframework.boot:spring-boot-starter-data-jpa")
    api("org.springframework.boot:spring-boot-starter-aop")
    api("com.fasterxml.jackson.core:jackson-databind")

    // --- SQL parsing để chèn WHERE row-level (Lớp 3 enforcement) ---
    implementation("com.github.jsqlparser:jsqlparser")

    // --- Annotation processors ---
    annotationProcessor(libs.lombok)

    // --- Test ---
    testImplementation("org.springframework.boot:spring-boot-starter-test")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
    testCompileOnly(libs.lombok)
    testAnnotationProcessor(libs.lombok)
}

val compileOnly by configurations
val annotationProcessor by configurations
compileOnly.extendsFrom(annotationProcessor)

dependencyManagement {
    imports {
        mavenBom(org.springframework.boot.gradle.plugin.SpringBootPlugin.BOM_COORDINATES)
    }
}

tasks.withType<Test> { useJUnitPlatform() }
tasks.withType<JavaCompile> { options.encoding = encoding }
tasks.withType<Javadoc> { options.encoding = encoding }
