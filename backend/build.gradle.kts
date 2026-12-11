plugins {
    java
    alias(libs.plugins.spring.boot)
    alias(libs.plugins.spring.dependency.management)
}

group = "com.taskboard"
version = "0.0.1-SNAPSHOT"

dependencies {
    implementation(libs.spring.boot.starter.web)
    implementation(libs.spring.boot.starter.data.jpa)
    implementation(libs.spring.boot.starter.validation)
    implementation(libs.spring.boot.starter.security)
    // Spring Boot 4 moved Flyway auto-configuration into this dedicated module
    implementation(libs.spring.boot.flyway)
    // Sessions are stored in PostgreSQL so a backend restart does not log users out
    implementation(libs.spring.boot.starter.session.jdbc)
    runtimeOnly(libs.flyway.database.postgresql)
    runtimeOnly(libs.postgresql)

    testImplementation(libs.spring.boot.starter.test)
    // specs/technical.md: no in-memory DB — tests run against a real PostgreSQL via Testcontainers
    testImplementation(libs.testcontainers.junit.jupiter)
    testImplementation(libs.testcontainers.postgresql)
}

tasks.test {
    // The default framework is JUnit 4; the project uses JUnit Jupiter (pulled in by spring-boot-starter-test)
    useJUnitPlatform()
}