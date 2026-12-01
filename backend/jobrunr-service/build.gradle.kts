plugins {
    java
    id("org.springframework.boot")
    id("io.spring.dependency-management")
}

springBoot {
    mainClass.set("com.fis.jobrunr.JobrunApplication")
}

group = "com.fis"
version = "1.0.0"

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(21)
    }
}

repositories {
    mavenCentral()
}

dependencies {
    implementation(project(":library:fis-common"))
    implementation(project(":library:fis-core"))
    implementation(project(":library:fis-data"))
    implementation(project(":library:fis-security"))
    implementation(project(":library:fis-cache"))
    implementation(project(":library:fis-file"))
    // Gọi API đồng bộ qua ITG_ENDPOINT (ApiTableSyncThread). Kéo theo cần config/IntegrationConfig.java.
    implementation(project(":library:fis-integration"))
    // Nạp lần đầu feed sang Kho dữ liệu dùng chung (FeedBackfillThread)
    implementation(project(":library:fis-feed"))

    implementation("org.springframework.boot:spring-boot-starter-web")
    implementation("org.springframework.boot:spring-boot-starter-data-jpa")
    implementation("org.springframework.boot:spring-boot-starter-validation")
    implementation("org.springframework.boot:spring-boot-starter-actuator")
    implementation(libs.jobrunr.starter)
    implementation(libs.mvel2)
    implementation(libs.shedlock.spring)
    implementation(libs.shedlock.provider.jdbc.template)

    runtimeOnly("com.oracle.database.jdbc:ojdbc11")
    annotationProcessor(libs.mapstruct.processor)
    annotationProcessor(libs.lombok)
    compileOnly(libs.lombok)
    testImplementation("org.springframework.boot:spring-boot-starter-test")
    testRuntimeOnly("com.h2database:h2")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

val compileOnly by configurations
val annotationProcessor by configurations
compileOnly.extendsFrom(annotationProcessor)

dependencyManagement {
    imports {
        mavenBom(org.springframework.boot.gradle.plugin.SpringBootPlugin.BOM_COORDINATES)
    }
}

tasks.withType<Test> {
    useJUnitPlatform()
}

tasks.withType<JavaCompile> {
    options.encoding = "UTF-8"
    options.compilerArgs.add("-parameters")
}
