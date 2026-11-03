# Builds and runs the backend, so it can be started with Docker alone (no Java, Maven or IDE needed).
# Used by docker-compose.yml: "docker compose up -d --build" in this folder.

# ---- 1. Build the app with Maven (Java 17) ----
FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /src
COPY pom.xml .
COPY src ./src
# The cache keeps downloaded libraries between builds, so rebuilding after a pull is quick.
RUN --mount=type=cache,target=/root/.m2 mvn -B -q package -DskipTests

# ---- 2. Run it on a small Java 17 runtime ----
FROM eclipse-temurin:17-jre
WORKDIR /app
COPY --from=build /src/target/hardware-api-*.jar app.jar
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
