plugins {
    java
    alias(libs.plugins.spring.boot)
    alias(libs.plugins.spring.dependency.management)
}

group = "com.taskboard"
version = "0.0.1-SNAPSHOT"

dependencies {
    implementation("org.springframework.boot:spring-boot-starter-web")
    implementation("org.springframework.boot:spring-boot-starter-data-jpa")
    implementation("org.springframework.boot:spring-boot-starter-validation")
    implementation("org.springframework.boot:spring-boot-starter-security")
    // Spring Boot 4 moved Flyway auto-configuration into this dedicated module
    implementation("org.springframework.boot:spring-boot-flyway")
    // Sessions are stored in PostgreSQL so a backend restart does not log users out
    implementation("org.springframework.boot:spring-boot-starter-session-jdbc")
    runtimeOnly("org.flywaydb:flyway-database-postgresql")
    runtimeOnly("org.postgresql:postgresql")

    testImplementation("org.springframework.boot:spring-boot-starter-test")
    // specs/technical.md: no in-memory DB — tests run against a real PostgreSQL via Testcontainers
    testImplementation(libs.testcontainers.junit.jupiter)
    testImplementation(libs.testcontainers.postgresql)
}

tasks.test {
    // The default framework is JUnit 4; the project uses JUnit Jupiter (pulled in by spring-boot-starter-test)
    useJUnitPlatform()
}