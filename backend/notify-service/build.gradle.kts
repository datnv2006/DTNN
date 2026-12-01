plugins {
    java
    kotlin("jvm") version "2.2.0"
    id("org.springframework.boot")
    id("io.spring.dependency-management")
}

springBoot {
    mainClass.set("com.fis.notify.NotifyServiceApplication")
}

group = "com.fis"
version = "1.0.0"
description = "Notify service — cấu hình template thông báo theo đơn vị/module/kênh + gửi email/SMS/web/mobile + log gửi"

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(21)
    }
}

val encoding = "UTF-8"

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
    // fis-integration : gọi API bên thứ 3 cấu hình động (ITG_ENDPOINT) -> dùng cho SMS FPT/Viettel.
    //                   KÉO THEO yêu cầu phải có config/IntegrationConfig.java, thiếu là KHÔNG BOOT.
    // fis-notification: EmailService (SMTP + Microsoft Graph) — đến qua :common (khai api()).
    implementation(project(":library:fis-audit"))
    implementation(project(":library:fis-cache"))
    implementation(project(":library:fis-core"))
    implementation(project(":library:fis-data"))
    implementation(project(":library:fis-integration"))
    implementation(project(":library:fis-logging"))
    implementation(project(":library:fis-logging-processor"))
    implementation(project(":library:fis-messaging"))
    implementation(project(":library:fis-security"))
    implementation(project(":library:fis-common"))
    implementation(project(":common"))
    // KHÔNG khai :bpm-client — notify-service không gọi bpm-service (khai vào là bắt buộc phải có
    // khối `bpm.client` trong backend.yml, thiếu là sập lúc khởi động).
    // KHÔNG khai fis-file / fis-data-permission — không dùng.

    implementation("io.netty:netty-codec-http")
    implementation(libs.commons.lang3)
    // Kenh MOBILE: ky JWT service account -> access token FCM HTTP v1 (tu refresh truoc khi het han).
    implementation(libs.google.auth.oauth2)

    // --- Spring Boot ----------------------------------------------------------------------------
    implementation("org.springframework.boot:spring-boot-starter-web")
    implementation("org.springframework.boot:spring-boot-starter-actuator")
    implementation("io.micrometer:micrometer-registry-prometheus")
    // Log gửi thông báo + device token + hộp thư đều ở Mongo. fis-audit/fis-logging-processor khai
    // starter này ở scope `implementation` (không `api`) nên chỉ có ở RUNTIME classpath của service
    // -> khai lại ở đây để có COMPILE classpath cho @Document / MongoTemplate của com.fis.notify.
    implementation("org.springframework.boot:spring-boot-starter-data-mongodb")
    // Consumer RabbitMQ queue `outbound-notify-event` (phase 3). fis-messaging đã kéo spring-amqp,
    // khai tường minh để rõ ý và có compile classpath cho @RabbitListener.
    implementation("org.springframework.boot:spring-boot-starter-amqp")
    // FreeMarker: render NTF_TEMPLATE.TITLE_TEMPLATE/BODY_TEMPLATE (endpoint /preview) và siết
    // SAFER_RESOLVER ở FreeMarkerSecurityConfig.
    // fis-integration khai freemarker ở scope `implementation` (không `api`) nên nó CHỈ có ở
    // RUNTIME classpath của service — khai lại ở đây để có COMPILE classpath cho
    // freemarker.template.Configuration / freemarker.core.TemplateClassResolver.
    // Cùng lớp bẫy với spring-boot-starter-data-mongodb ở trên.
    implementation("org.springframework.boot:spring-boot-starter-freemarker")

    // --- Annotation processors ------------------------------------------------------------------
    annotationProcessor(libs.lombok)
    annotationProcessor(libs.spring.boot.configuration.processor)
    annotationProcessor(libs.mapstruct.processor)
    annotationProcessor(libs.hibernate.jpamodelgen)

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
    jvmArgs("-Xshare:off")
}

tasks.withType<JavaCompile> {
    options.encoding = encoding
    // Giữ tên tham số method trong bytecode để Spring MVC suy được tên @PathVariable/@RequestParam
    // (không có cờ này -> lỗi 400 "parameter name information not available via reflection").
    options.compilerArgs.add("-parameters")
}

tasks.withType<Javadoc> {
    options.encoding = encoding
}
