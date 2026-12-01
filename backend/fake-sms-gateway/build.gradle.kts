plugins {
    java
    id("org.springframework.boot")
    id("io.spring.dependency-management")
}

group = "com.fis"
version = "1.0.0"
description = "Gateway SMS GIA cho DEV — nhan tin, ghi ra file JSONL, khong gui that"

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(21)
    }
}

repositories {
    mavenCentral()
}

// CO Y khong dung library/ + common/: gateway gia dung DOC LAP voi he thong, khong doc DB/Kafka,
// khong can token — giong nha cung cap SMS that o ben ngoai.
dependencies {
    implementation("org.springframework.boot:spring-boot-starter-web")
    implementation("org.springframework.boot:spring-boot-starter-actuator")

    testImplementation("org.springframework.boot:spring-boot-starter-test")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.withType<Test> {
    useJUnitPlatform()
}

tasks.withType<JavaCompile> {
    options.encoding = "UTF-8"
}

tasks.named<Jar>("jar") {
    enabled = false
}
