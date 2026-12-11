FROM eclipse-temurin:21-jdk AS build
WORKDIR /workspace
COPY gradle gradle
COPY gradlew build.gradle.kts settings.gradle.kts ./
COPY frontend/build.gradle.kts frontend/
COPY frontend frontend
# settings.gradle.kts declares both modules; Gradle requires all project dirs to exist
RUN mkdir -p backend
RUN ./gradlew :frontend:bootJar --no-daemon

FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /workspace/frontend/build/libs/*.jar app.jar
EXPOSE 8081
ENTRYPOINT ["java", "-jar", "/app/app.jar"]