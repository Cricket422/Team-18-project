# Builds and runs the backend, so it can be started with Docker alone (no Java, Maven or IDE needed).
# Used by docker-compose.yml ("docker compose up -d --build" in this folder) and by GitHub, which publishes
# the image as ghcr.io/cricket422/hardware-api on every push to main.

# ---- 1. Build the app with Maven (Java 17) ----
# The jar is the same on every kind of computer, so it's always built natively ($BUILDPLATFORM), even when
# GitHub builds the image for Apple silicon Macs as well as Intel/Windows PCs (.github/workflows/ci.yml).
FROM --platform=$BUILDPLATFORM maven:3.9-eclipse-temurin-26 AS build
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
