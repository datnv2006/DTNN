plugins {
    id("java-platform")
}

group = "com.fis"
version = "1.0.0"
description = "FIS internal dependencies BOM"

val versions = mapOf(
    "apiguardian" to "1.1.2",
    "bcprov" to "1.85",
    "checkerframework" to "3.43.0",
    "commonsIO" to "2.21.0",
    "lz4Java" to "1.11.1",
    "errorprone" to "2.44.0",
    "snappyJava" to "1.1.10.7",
    "nimbusJoseJwt" to "9.37.4",
    "commonsLogging" to "1.3.5",
    "commonsCompress" to "1.27.1",
    "pdfboxFontbox" to "2.0.30",
    "xmlGraphicsCommons" to "2.10",
    "fop" to "2.10",
    "jsqlparser" to "5.1",
    "jsonPath" to "2.9.0"
)

dependencies {
    constraints {
        // --- Utilities -----------------------------------------------------------------------------------
        api("commons-io:commons-io:${versions["commonsIO"]}")
        api("commons-logging:commons-logging:${versions["commonsLogging"]}")
        api("org.apache.commons:commons-compress:${versions["commonsCompress"]}")

        // --- Security / JWT -------------------------------------------------------------------------------
        api("com.nimbusds:nimbus-jose-jwt:${versions["nimbusJoseJwt"]}")
        api("org.bouncycastle:bcprov-jdk18on:${versions["bcprov"]}")

        // --- PDF & XML graphics stack -------------------------------------------
        api("org.apache.pdfbox:fontbox:${versions["pdfboxFontbox"]}")
        api("org.apache.xmlgraphics:xmlgraphics-commons:${versions["xmlGraphicsCommons"]}")
        // Align Apache FOP with xmlgraphics-commons 2.9 / batik 1.17 (docx4j-export-fo pulls
        // fop 2.7 by default, which is binary-incompatible with the bumped xmlgraphics-commons 2.9
        // -> ExceptionInInitializerError in org.apache.fop.util.text.AdvancedMessageFormat).
        api("org.apache.xmlgraphics:fop:${versions["fop"]}")
        api("org.apache.xmlgraphics:fop-core:${versions["fop"]}")
        api("org.apache.xmlgraphics:fop-util:${versions["fop"]}")
        api("org.apache.xmlgraphics:fop-events:${versions["fop"]}")

        // --- SQL parsing (row-level data permission enforcement) -----------------------------------------
        api("com.github.jsqlparser:jsqlparser:${versions["jsqlparser"]}")

        // --- JSON path (dynamic response extraction — fis-integration) -----------------------------------
        api("com.jayway.jsonpath:json-path:${versions["jsonPath"]}")

        // --- Others / Misc -------------------------------------------------------------------------------
        api("org.xerial.snappy:snappy-java:${versions["snappyJava"]}")
        // kafka-clients 3.9.2 kéo thẳng at.yawk.lz4 1.10.1 (CVE-2026-59949) — substitute org.lz4 ở các service không chạm tới
        api("at.yawk.lz4:lz4-java:${versions["lz4Java"]}")
        api("org.apiguardian:apiguardian-api:${versions["apiguardian"]}")
        api("com.google.errorprone:error_prone_annotations:${versions["errorprone"]}")
        api("org.checkerframework:checker-qual:${versions["checkerframework"]}")
    }
}