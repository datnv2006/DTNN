plugins {
    java
    kotlin("jvm") version "2.2.0"
    id("io.spring.dependency-management")
}

group = "com.fis"
version = "1.0.0"
description = "FIS data module"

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
    // --- Persistence / Data Access --------------------------------------------------------------
    api(libs.mybatis.spring.boot)
    api("org.springframework.boot:spring-boot-starter-data-jdbc")
    api("org.springframework.boot:spring-boot-starter-data-jpa")

    // --- Internal modules -----------------------------------------------------------------------
    implementation(project(":library:fis-common"))

    // --- Implementation dependencies ------------------------------------------------------------
    implementation("org.hibernate.orm:hibernate-community-dialects")

    // --- Database drivers -----------------------------------------------------------------------
    runtimeOnly("com.oracle.database.jdbc:ojdbc11")

    // --- Annotation processors ------------------------------------------------------------------
    annotationProcessor(libs.lombok)

    // --- Test dependencies ----------------------------------------------------------------------
    testImplementation("org.springframework.boot:spring-boot-starter-test")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
    testRuntimeOnly("com.h2database:h2")
    testCompileOnly(libs.lombok)
    testAnnotationProcessor(libs.lombok)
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
    jvmArgs("-Xshare:off")
}

tasks.withType<JavaCompile> {
    options.encoding = encoding
}

tasks.withType<Javadoc> {
    options.encoding = encoding
}
