plugins {
    java
    kotlin("jvm") version "2.2.0"
    id("io.spring.dependency-management")
}

group = "com.fis"
version = "1.0.0"
description = "BCA common module"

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
    // --- API internal modules -------------------------------------------------------------------
    api(project(":library:fis-notification"))

    // --- Internal modules -----------------------------------------------------------------------
    implementation(project(":library:fis-cache"))
    implementation(project(":library:fis-core"))
    implementation(project(":library:fis-data"))
    // ApDomainServiceImpl bọc check trùng mã bằng DataScopeContext.runUnscoped (CLAUDE.md §16b)
    implementation(project(":library:fis-data-permission"))
    implementation(project(":library:fis-file"))
    implementation(project(":library:fis-messaging"))
    implementation(project(":library:fis-security"))

    // --- Spring Boot ----------------------------------------------------------------------------
    implementation("org.springframework.boot:spring-boot-starter-web")
    // DocExecutionConfigHealth (@ConditionalOnClass): service nào có actuator mới đăng ký health; không kéo actuator vào service khác.
    compileOnly("org.springframework.boot:spring-boot-starter-actuator")
    testImplementation("org.springframework.boot:spring-boot-starter-actuator")
    // logstash-logback-encoder đã khai ở library:fis-logging (api, bản 8.1 khớp Logback 1.5).
    // Bỏ khai bản 7.4 ở đây để không có 2 version encoder trên classpath.
    // ApDomainController có endpoint /ap-domain/export xuất .xlsx
    implementation(libs.bundles.apache.poi) {
        exclude(group = "commons-io", module = "commons-io")
    }

    // --- Annotation processors ------------------------------------------------------------------
    annotationProcessor(libs.lombok)
    annotationProcessor(libs.mapstruct.processor)
    annotationProcessor(libs.hibernate.jpamodelgen)
    annotationProcessor(libs.spring.boot.configuration.processor)

    // --- Test dependencies ----------------------------------------------------------------------
    testCompileOnly(libs.lombok)
    testAnnotationProcessor(libs.lombok)
    testImplementation("org.springframework.boot:spring-boot-starter-test")
    // CSDL nhúng cho @DataJpaTest (khuôn của library/fis-audit, fis-data): chạy thật câu truy vấn
    // tìm nhanh bỏ dấu, thứ mà test mock Criteria không chạm tới được.
    testImplementation("org.springframework.boot:spring-boot-starter-data-jpa")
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
}

tasks.withType<Javadoc> {
    options.encoding = encoding
}
