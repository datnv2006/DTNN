plugins {
    java
    kotlin("jvm") version "2.2.0"
    id("io.spring.dependency-management")
}

group = "com.fis"
version = "1.0.0"
description = "FIS common module"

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
    // --- API dependencies -----------------------------------------------------------------------
    api("org.apache.commons:commons-lang3")
    api(libs.bundles.jackson)

    // --- Implementation dependencies ------------------------------------------------------------
    implementation(libs.mapstruct)
    implementation("org.slf4j:slf4j-api")
    implementation("org.springframework.boot:spring-boot")
    implementation("org.springframework:spring-webmvc")
    implementation("org.hibernate.orm:hibernate-core")
    implementation("org.springframework.boot:spring-boot-starter-validation")
    implementation("org.springframework.boot:spring-boot-starter-freemarker")

    // --- Runtime only ---------------------------------------------------------------------------
    runtimeOnly("ch.qos.logback:logback-classic")

    // --- Annotation processors ------------------------------------------------------------------
    annotationProcessor(libs.lombok)

    // --- Test -----------------------------------------------------------------------------------
    // Module nay truoc 2026-09-09 KHONG co test nao. Them de canh cap hanh vi
    // renderText (nuot loi) vs renderTextStrict (nem loi) cua FreeMarkerRenderer — khac biet do
    // khong nhin thay duoc o chu ky ham, ca hai deu String -> String.
    testImplementation("org.springframework.boot:spring-boot-starter-test")
    // BAT BUOC di kem, khong phai tuy chon: thieu no thi JUnit bao
    //   "OutputDirectoryProvider not available; probably due to unaligned versions of the
    //    junit-platform-engine and junit-platform-launcher jars"
    // va Gradle chi in "Could not complete execution for Gradle Test Executor" — thong bao
    // KHONG he nhac ten dependency nao. fis-audit va fis-logging da khai san dong nay.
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
