plugins {
    kotlin("jvm") version "2.2.0"
    id("io.spring.dependency-management")
}

group = "com.fis"
version = "1.0.0"
description = "FIS logging module"

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(21)
    }
}

val encoding = "UTF-8"
val versions = mapOf(
    "logbook" to "3.12.3",
    // Encoder ghi log JSON theo chuẩn liên danh. Dòng 8.x là dòng khớp Logback 1.5.x mà Spring Boot
    // 3.5 kéo về; bản 7.4 (đang dùng ở module common) build cho Logback 1.3/1.4.
    "logstashEncoder" to "8.1"
)

repositories {
    mavenCentral()
}

dependencies {
    // --- BOM ------------------------------------------------------------------------------------
    api(enforcedPlatform(project(":library:deps-bom")))

    // --- API dependencies -----------------------------------------------------------------------
    api("org.zalando:logbook-spring-boot-starter:${versions["logbook"]}")

    // api (không phải implementation): 8 service đều khai logback-spring.xml dùng LogstashEncoder,
    // nên encoder phải có mặt trên runtime classpath của chúng.
    api("net.logstash.logback:logstash-logback-encoder:${versions["logstashEncoder"]}")

    // --- Internal modules -----------------------------------------------------------------------
    implementation(project(":library:fis-core"))

    // --- Implementation dependencies ------------------------------------------------------------
    implementation(libs.caffeine)
    implementation("org.springframework.boot:spring-boot-starter-web")

    // --- Annotation processors ------------------------------------------------------------------
    annotationProcessor(libs.lombok)

    // --- Test dependencies ----------------------------------------------------------------------
    testCompileOnly(libs.lombok)
    testAnnotationProcessor(libs.lombok)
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
